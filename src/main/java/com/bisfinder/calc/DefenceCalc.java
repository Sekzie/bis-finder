package com.bisfinder.calc;

import com.bisfinder.data.Monster;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Monster-vs-player damage: how much a loadout takes from the monster's regular attacks, following the
 * OSRS Wiki DPS calculator's NPC-vs-player formulas (Elysian, Justiciar, Rondache included).
 * Typeless damage, dragonfire, poison and special mechanics aren't modelled.
 */
public final class DefenceCalc
{
	private static final double SECONDS_PER_TICK = 0.6;

	/** The overhead prayer to assume. */
	public enum Protect
	{
		AUTO("Auto (best prayer)"),
		NONE("None (no prayer)"),
		MELEE("Protect from Melee"),
		RANGED("Protect from Missiles"),
		MAGIC("Protect from Magic"),
		SWITCH("Switch prayers (every attack)");

		private final String label;

		Protect(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}

		/** Whether this prayer protects against an attack the game classes as this style (melee / ranged / magic). */
		boolean blocks(String style)
		{
			return (this == MELEE && "melee".equals(style)) || (this == RANGED && "ranged".equals(style))
				|| (this == MAGIC && "magic".equals(style))
				|| (this == SWITCH && ("melee".equals(style) || "ranged".equals(style) || "magic".equals(style)));
		}
	}

	/** Damage taken per second from the monster's regular attacks, and how it was worked out. */
	public static final class Incoming
	{
		/** Expected damage taken per second from regular attacks. */
		public final double dps;
		/** The protection prayer this assumes (resolved when Auto). */
		public final Protect prayer;
		/** False if the monster has no attacks we can model. */
		public final boolean modelled;
		public final List<String> notes;
		/** Set when the prayer you picked blocks nothing that reaches you, or another prayer takes clearly less damage. */
		public final String prayerWarning;

		Incoming(double dps, Protect prayer, boolean modelled, List<String> notes, String prayerWarning)
		{
			this.dps = dps;
			this.prayer = prayer;
			this.modelled = modelled;
			this.notes = notes;
			this.prayerWarning = prayerWarning;
		}
	}

	private DefenceCalc()
	{
	}

	/**
	 * Damage per second the monster's regular attacks deal to the player in this loadout.
	 * @param protect the overhead prayer used (AUTO picks the one that blocks the most)
	 * @param explain collect notes on how the number was reached
	 */
	public static Incoming evaluate(Loadout l, PlayerSetup p, Target t, Protect protect, boolean explain)
	{
		List<String> notes = explain ? new ArrayList<>() : null;
		List<Monster.Attack> attacks = t.base.ak;
		if (t.noPrayers)
		{
			protect = Protect.NONE;
			note(notes, "No prayers work in this fight");
		}
		if (notes != null && t.base.um != null && t.base.um.length > 0)
		{
			notes.add("Not modelled: " + String.join(", ", t.base.um));
			if (Arrays.asList(t.base.um).contains("Dragonfire"))
			{
				notes.add("Bring an antifire potion or a dragonfire-blocking shield: dragonfire isn't counted");
			}
		}
		if (attacks == null || attacks.isEmpty())
		{
			return new Incoming(0, protect, false, notes == null ? Collections.emptyList() : notes, null);
		}
		Set<String> names = l.names();
		if (MAGIC_IS_SPECIAL.contains(t.name))
		{
			attacks = attacks.stream().filter(a -> !"magic".equals(a.p)).collect(Collectors.toList());
		}
		List<Monster.Attack> every = attacks;
		attacks = picked(l, p, t, reachable(l, t, attacks));
		List<Monster.Minion> minions = t.base.minions == null ? Collections.emptyList() : t.base.minions;
		Protect used = protect;
		double dps;
		String warning = null;
		if (protect == Protect.AUTO)
		{
			used = bestPrayer(l, names, p, t, attacks);
			dps = average(l, names, p, t, attacks, used, notes);
		}
		else
		{
			dps = average(l, names, p, t, attacks, protect, notes);
			if (explain)
			{
				warning = prayerWarning(l, names, p, t, attacks, protect, dps);
			}
		}
		if (notes != null)
		{
			List<String> hitting = new ArrayList<>();
			for (Monster.Attack a : attacks)
			{
				String label = a.d + (used.blocks(a.p) ? " (reduced by prayer)" : "");
				if ((!used.blocks(a.p) || prayedFraction(t, a) > 0) && !hitting.contains(label))
				{
					hitting.add(label);
				}
			}
			for (Monster.Minion minion : minions)
			{
				for (Monster.Attack a : minion.monster.ak)
				{
					if (!used.blocks(a.p))
					{
						hitting.add(a.d + " (" + minion.monster.n + ")");
					}
				}
			}
			notes.add(0, hitting.isEmpty()
				? "Prayer blocks all of this monster's regular attacks"
				: "Defending against: " + String.join(", ", hitting) + " (" + used + ")");
		}
		if (notes != null)
		{
			String mix = mixNote(l, t, every, used);
			if (mix != null)
			{
				notes.add(mix);
			}
			if (minions.isEmpty())
			{
				notes.add("Regular attacks only: special attacks, enrage phases, minions and dodgeable mechanics aren't included");
			}
			else
			{
				notes.add("Includes her spawns, left alive: a melee and a magic one from 66% HP, and again from 33%");
				notes.add("Regular attacks only: special attacks, enrage phases and dodgeable mechanics aren't included");
			}
		}
		return new Incoming(dps, used, true, notes == null ? Collections.emptyList() : notes, warning);
	}

	/**
	 * For monsters that mix melee with ranged / magic attacks, how their attacks are counted: an even mix in melee range,
	 * or only the ranged / magic ones from a distance. Null for single-style monsters and ones with their own rules.
	 */
	private static String mixNote(Loadout l, Target t, List<Monster.Attack> all, Protect protect)
	{
		if (meleeWhenClose(t) && l.style != null && l.style.type.melee())
		{
			return "In melee range it only uses melee";
		}
		if (PICKS_BEST_STYLE.contains(t.name))
		{
			return null;
		}
		boolean close = l.style != null && l.style.type.melee();
		double[] known = shares(t, close, protect);
		if (known != null)
		{
			List<String> parts = new ArrayList<>();
			for (int i = 0; i < known.length; i++)
			{
				if (known[i] > 0)
				{
					parts.add(STYLES[i] + " " + Math.round(100 * known[i]) + "%");
				}
			}
			return (close ? "In melee range" : "Out of melee range") + " it mixes its attacks (" + String.join(", ", parts) + ")";
		}
		Map<String, Integer> byStyle = new LinkedHashMap<>();
		for (String style : new String[]{"melee", "ranged", "magic"})
		{
			for (Monster.Attack a : all)
			{
				if (style.equals(a.r))
				{
					byStyle.merge(style, 1, Integer::sum);
				}
			}
		}
		if (!byStyle.containsKey("melee") || byStyle.size() < 2)
		{
			return null;
		}
		if (close)
		{
			List<String> parts = new ArrayList<>();
			byStyle.forEach((style, n) -> parts.add(style + " " + Math.round(100.0 * n / all.size()) + "%"));
			return "In melee range it mixes its attacks: assumed equally often (" + String.join(", ", parts) + ")";
		}
		List<String> far = new ArrayList<>(byStyle.keySet());
		far.remove("melee");
		return "Out of melee range: only its " + String.join(" and ", far) + " attack" + (far.size() > 1 ? "s" : "")
			+ " can reach you";
	}

	/**
	 * Bosses where the OSRS Wiki advises Protect from Magic whatever your gear: the Corporeal Beast (its magic hits harder
	 * and more often) and the Kalphite Queen (you step away when her melee lands a lot).
	 */
	private static final Set<String> ADVISED_MAGIC = new HashSet<>(Arrays.asList("Corporeal Beast", "Kalphite Queen"));

	/** The overhead prayer that lets through the least damage (what Auto picks), or the one the wiki advises. */
	private static Protect bestPrayer(Loadout l, Set<String> names, PlayerSetup p, Target t, List<Monster.Attack> attacks)
	{
		if (ADVISED_MAGIC.contains(t.name))
		{
			return Protect.MAGIC;
		}
		Protect best = Protect.NONE;
		double least = Double.MAX_VALUE;
		for (Protect candidate : new Protect[]{Protect.SWITCH, Protect.MELEE, Protect.RANGED, Protect.MAGIC, Protect.NONE})
		{
			if (candidate == Protect.SWITCH && !switches(t, attacks))
			{
				continue;
			}
			double d = average(l, names, p, t, attacks, candidate, null);
			if (d < least - 1e-9)
			{
				least = d;
				best = candidate;
			}
		}
		return best;
	}

	/**
	 * A warning for a protection prayer picked by hand: it blocks none of the attacks that reach you, or another
	 * prayer would let through at least 10% less damage. Uses the prayer that really blocks each attack, so
	 * Protect from Melee on a banshee is fine. Null when the prayer is a sensible choice.
	 */
	private static String prayerWarning(Loadout l, Set<String> names, PlayerSetup p, Target t, List<Monster.Attack> attacks,
		Protect protect, double dps)
	{
		if ((protect != Protect.MELEE && protect != Protect.RANGED && protect != Protect.MAGIC)
			|| (protect == Protect.MAGIC && ADVISED_MAGIC.contains(t.name)))
		{
			return null;
		}
		boolean blocksAny = false;
		for (Monster.Attack a : attacks)
		{
			blocksAny |= protect.blocks(a.p);
		}
		// suggest a single prayer when it does as well as switching (e.g. Protect from Missiles vs Serpentine Zulrah)
		Protect best = protect;
		double bestDps = dps;
		for (Protect candidate : new Protect[]{Protect.MELEE, Protect.RANGED, Protect.MAGIC, Protect.SWITCH})
		{
			if (candidate == Protect.SWITCH && !switches(t, attacks))
			{
				continue;
			}
			double d = average(l, names, p, t, attacks, candidate, null);
			if (d < bestDps - 1e-9)
			{
				bestDps = d;
				best = candidate;
			}
		}
		boolean better = best != protect && bestDps < dps * 0.9;
		if (blocksAny && !better)
		{
			return null;
		}
		String text = blocksAny ? protect + " only blocks some of the attacks that reach you."
			: protect + " doesn't block any of this monster's attacks that reach you.";
		if (better)
		{
			text += String.format(" %s would let through %.3f/s.", best, bestDps);
		}
		return text;
	}

	/**
	 * Bosses whose attacks are telegraphed (or stay with one style for a while), so players switch protection prayers to
	 * block every regular attack. Auto assumes switching on these.
	 */
	private static final Set<String> PRAYER_SWITCH = new HashSet<>(Arrays.asList(
		"Yama", "Zulrah", "TzTok-Jad", "JalTok-Jad", "Corrupted Hunllef", "Crystalline Hunllef", "The Leviathan",
		"Phantom Muspah", "Alchemical Hydra", "The Hueycoatl", "The Nightmare", "Phosani's Nightmare", "Doom of Mokhaiotl",
		"Akkha", "Zebak", "Elidinis' Warden", "Tumeken's Warden", "Demonic gorilla", "Tormented Demon", "Great Olm",
		"Nylocas Vasilias", "Verzik Vitur"));

	/** Whether players switch prayers here: only where the attacks that reach them come in more than one style. */
	private static boolean switches(Target t, List<Monster.Attack> attacks)
	{
		return PRAYER_SWITCH.contains(t.name) && attacks.stream().map(a -> a.p).distinct().count() > 1;
	}

	/** Bosses whose only magic is a special attack you dodge, flick or pray against for one hit, not part of their usual mix. */
	private static final Set<String> MAGIC_IS_SPECIAL = new HashSet<>(Arrays.asList("Mad Angel", "Callisto", "Artio"));

	/** Monsters whose attacks always hit, whatever your defence (wiki DPS calculator list). */
	private static final Set<Integer> ALWAYS_ACCURATE_IDS = new HashSet<>(Arrays.asList(931, 4135, 7691, 12335));
	/** Troll throwers, whose rocks a Neitiznot shield caps at 2 damage. */
	private static final Set<String> TROLL_THROWERS = new HashSet<>(Arrays.asList("Ice troll female", "Thrower Troll",
		"Thrower troll (Trollheim)"));

	/**
	 * Monsters that only melee you while you're in melee range (ranged / magic only from a distance), as described on
	 * their OSRS Wiki pages. Monsters that mix their attacks up close (Vorkath, Kalphite Queen, ...) don't belong here.
	 */
	private static final Set<String> MELEE_WHEN_CLOSE = new HashSet<>(Arrays.asList("Araxxor", "Sarachnis", "Venenatis",
		"Spindel", "Callisto", "Artio", "Duke Sucellus", "Dark beast", "Night beast", "Lava Strykewyrm", "Nezikchened", "Tarn"));

	/** Whether this monster only uses melee on a player in melee range (of the two Muttadiles, just the small one). */
	private static boolean meleeWhenClose(Target t)
	{
		return MELEE_WHEN_CLOSE.contains(t.name) || (t.name.equals("Muttadile") && "Small".equals(t.base.v));
	}

	private static final String[] STYLES = {"melee", "ranged", "magic"};

	/**
	 * How often bosses that mix their attacks use each style (melee, ranged, magic, by the prayer that blocks it) on a
	 * player in melee range, where the OSRS Wiki gives it.
	 */
	private static final Map<String, double[]> SHARES = new HashMap<>();

	static
	{
		SHARES.put("General Graardor", new double[]{2.0 / 3, 1.0 / 3, 0});
		SHARES.put("K'ril Tsutsaroth", new double[]{2.0 / 3, 0, 1.0 / 3});
		SHARES.put("Corporeal Beast", new double[]{0.4, 0, 0.6});
		SHARES.put("Kalphite Queen", new double[]{0.5, 0.25, 0.25});
		SHARES.put("Mithril dragon", new double[]{0.6, 0, 0.4});
	}

	/** {@link #SHARES} for this player, or null when the wiki doesn't say. Obor's depend on the prayer you use. */
	private static double[] shares(Target t, boolean close, Protect protect)
	{
		if (t.name.equals("Mithril dragon") && !close)
		{
			return new double[]{0, 0.6, 0.4};
		}
		if (t.name.equals("Obor") && close)
		{
			return protect == Protect.RANGED ? new double[]{2.0 / 3, 1.0 / 3, 0} : new double[]{0.5, 0.5, 0};
		}
		return close ? SHARES.get(t.name) : null;
	}

	/** How often the monster uses one of these attacks: from {@link #shares} when known, otherwise each equally often. */
	private static double share(double[] known, Monster.Attack a, List<Monster.Attack> attacks)
	{
		if (known == null)
		{
			return 1.0 / attacks.size();
		}
		long same = attacks.stream().filter(x -> x.p.equals(a.p)).count();
		return known[Arrays.asList(STYLES).indexOf(a.p)] / same;
	}

	/** Bosses that pick the one style that hits you hardest instead of mixing their attacks. */
	private static final Set<String> PICKS_BEST_STYLE = new HashSet<>(Arrays.asList("Araxxor"));

	/** Whether this monster attacks where your defence is weakest, so that raising one defence can make another one count. */
	static boolean picksWeakestDefence(Target t)
	{
		return PICKS_BEST_STYLE.contains(t.name);
	}

	/**
	 * Share of damage that still gets through the right protection prayer, for bosses where it only blocks part of it
	 * (OSRS Wiki): melee, ranged, magic. Everyone else's attacks are blocked completely, except those in {@link #prayedFraction}.
	 */
	private static final Map<String, double[]> THROUGH_PRAYER = new HashMap<>();

	static
	{
		THROUGH_PRAYER.put("Abyssal Sire", new double[]{26.0 / 66, 0, 0});
		THROUGH_PRAYER.put("Akkha", new double[]{0.25, 0.15, 0.15});
		THROUGH_PRAYER.put("Archive Guardian", new double[]{1, 0, 0}); // the rubble around it is typeless
		THROUGH_PRAYER.put("Artio", new double[]{0.5, 0, 0});
		THROUGH_PRAYER.put("Bork", new double[]{8.0 / 30, 0, 0});
		THROUGH_PRAYER.put("Callisto", new double[]{0.5, 0, 0});
		THROUGH_PRAYER.put("Corporeal Beast", new double[]{0, 0, 2.0 / 3});
		THROUGH_PRAYER.put("Corrupted Hunllef", new double[]{0, 0.24, 0.24}); // 12 of 50 (Crystalline) without crystal armour
		THROUGH_PRAYER.put("Crystalline Hunllef", new double[]{0, 0.24, 0.24});
		THROUGH_PRAYER.put("Demonic Brutus", new double[]{4.0 / 43, 0, 0});
		THROUGH_PRAYER.put("Doom of Mokhaiotl", new double[]{0.5, 0, 0});
		THROUGH_PRAYER.put("Duke Sucellus", new double[]{0.75, 0, 0.75}); // slam 42 of 56; his magic only "slightly less"
		THROUGH_PRAYER.put("Dusk", new double[]{0.2, 0.5, 0});
		THROUGH_PRAYER.put("Great Olm", new double[]{0, 0.25, 0.25});
		THROUGH_PRAYER.put("Hespori", new double[]{0, 0.25, 3.0 / 14});
		THROUGH_PRAYER.put("Kephri", new double[]{0, 0, 1.0 / 3});
		THROUGH_PRAYER.put("Mad Angel", new double[]{5.0 / 31, 0, 0});
		THROUGH_PRAYER.put("Maggot King", new double[]{35.0 / 55, 0, 0});
		THROUGH_PRAYER.put("Muttadile", new double[]{0, 0.5, 0.5});
		THROUGH_PRAYER.put("Nex", new double[]{0.2, 0.5, 0.5});
		THROUGH_PRAYER.put("Nylocas Vasilias", new double[]{0, 17.0 / 70, 17.0 / 70});
		THROUGH_PRAYER.put("Obor", new double[]{0, 0.5, 0});
		THROUGH_PRAYER.put("Ocellus", new double[]{5.0 / 33, 0, 0});
		THROUGH_PRAYER.put("Pestilent Bloat", new double[]{0, 0.75, 0});
		THROUGH_PRAYER.put("Revenant maledictus", new double[]{0.5, 0.5, 0.5});
		THROUGH_PRAYER.put("Skeletal Mystic", new double[]{0, 0, 0.5});
		THROUGH_PRAYER.put("Sotetseg", new double[]{22.0 / 45, 0, 0});
		THROUGH_PRAYER.put("The Hueycoatl", new double[]{2.0 / 14, 2.0 / 14, 2.0 / 14});
		THROUGH_PRAYER.put("The Maiden of Sugadinti", new double[]{0, 0, 0.5});
		THROUGH_PRAYER.put("The Nightmare", new double[]{0.2, 0.2, 0.2});
		THROUGH_PRAYER.put("Vardorvis", new double[]{0.25, 0, 0});
		// the wiki gives no figures for these, only that part of it gets through: about what others in the same raid do
		THROUGH_PRAYER.put("Vanguard", new double[]{0.5, 0.5, 0.5});
		THROUGH_PRAYER.put("Vasa Nistirio", new double[]{0, 0.5, 0});
		THROUGH_PRAYER.put("Zebak", new double[]{1.0 / 3, 0, 0});
	}

	/** Share of this attack's damage that still gets through the right protection prayer (see {@link #THROUGH_PRAYER}). */
	private static double prayedFraction(Target t, Monster.Attack a)
	{
		boolean melee = "melee".equals(a.p);
		boolean ranged = "ranged".equals(a.p);
		switch (t.name)
		{
			case "Araxxor":
				return melee ? 5.0 / Math.max(5, a.m) : ranged ? 0.55 : 0.5; // prayed melee hits up to 5
			case "Yama":
				boolean last = t.base.v != null && t.base.v.endsWith("Phase 3");
				return melee ? (last ? 22.0 : 6.0) / 46 : last ? 3.0 / 46 : 0;
			case "Verzik Vitur":
				// her second form's slam ignores prayer and its blood spells are blocked completely; the rest is halved
				boolean second = t.base.v != null && t.base.v.endsWith("Phase 2");
				return !second || ranged ? 0.5 : melee ? 1 : 0;
			default:
				double[] through = THROUGH_PRAYER.get(t.name);
				return through == null ? 0 : through[melee ? 0 : ranged ? 1 : 2];
		}
	}

	/** Attacks that always hit, whatever your defence (OSRS Wiki): the monster's name and the attack's style. */
	private static final Set<String> ALWAYS_HIT = new HashSet<>(Arrays.asList("Kalphite Queen ranged", "Kalphite Queen magic",
		"The Nightmare melee", "Phosani's Nightmare melee", "Duke Sucellus melee", "The Maiden of Sugadinti magic", "Sotetseg magic"));

	private static boolean alwaysHits(Monster m, Monster.Attack a)
	{
		return ALWAYS_ACCURATE_IDS.contains(m.id) || ALWAYS_HIT.contains(m.n + " " + a.p)
			|| (m.n.equals("Verzik Vitur") && m.v != null && m.v.endsWith("Phase 2") && "ranged".equals(a.p));
	}

	/**
	 * The attacks the monster can actually use on you: melee only reaches you when you fight in melee range,
	 * and some bosses only melee you up close.
	 */
	private static List<Monster.Attack> reachable(Loadout l, Target t, List<Monster.Attack> attacks)
	{
		return reachable(l.style != null && l.style.type.melee(), t, attacks);
	}

	private static List<Monster.Attack> reachable(boolean close, Target t, List<Monster.Attack> attacks)
	{
		List<Monster.Attack> melee = new ArrayList<>();
		List<Monster.Attack> other = new ArrayList<>();
		for (Monster.Attack a : attacks)
		{
			("melee".equals(a.r) ? melee : other).add(a);
		}
		if (close && !melee.isEmpty() && meleeWhenClose(t))
		{
			return melee;
		}
		if (!close && !other.isEmpty())
		{
			return other;
		}
		if (close && t.name.equals("Mithril dragon"))
		{
			return attacks.stream().filter(a -> !"ranged".equals(a.p)).collect(Collectors.toList());
		}
		return attacks;
	}

	/** Bosses that pick one style go for your weakest defence (lowest defence roll), whatever you're praying. */
	private static List<Monster.Attack> picked(Loadout l, PlayerSetup p, Target t, List<Monster.Attack> attacks)
	{
		if (!PICKS_BEST_STYLE.contains(t.name) || attacks.size() < 2)
		{
			return attacks;
		}
		Monster.Attack weakest = attacks.get(0);
		for (Monster.Attack a : attacks)
		{
			if (defenceRoll(l, p, a) < defenceRoll(l, p, weakest))
			{
				weakest = a;
			}
		}
		return Collections.singletonList(weakest);
	}

	/**
	 * Damage per second from the attacks the monster uses, by how often it uses each (see {@link #share}).
	 * A prayed-against style does no damage, or reduced damage for bosses whose attacks partly pierce prayer.
	 */
	private static double average(Loadout l, Set<String> names, PlayerSetup p, Target t, List<Monster.Attack> attacks,
		Protect protect, List<String> notes)
	{
		double total = 0;
		double[] known = shares(t, l.style != null && l.style.type.melee(), protect);
		for (Monster.Attack a : attacks)
		{
			double factor = protect.blocks(a.p) ? prayedFraction(t, a) : 1;
			if (t.name.equals("The Nightmare") && "melee".equals(a.p) && protect != Protect.NONE && !protect.blocks(a.p))
			{
				factor = 1.2; // she punishes the wrong prayer
			}
			boolean sure = alwaysHits(t.base, a);
			double share = share(known, a, attacks) * boots(names, t, a, notes);
			if (t.name.equals("Verac the Defiled"))
			{
				// a quarter of his attacks ignore your defence and your prayer
				total += attackDps(l, names, p, t.base, t, a, true, 1, notes) * 0.25 * share;
				share *= 0.75;
			}
			if (factor > 0)
			{
				total += attackDps(l, names, p, t.base, t, a, sure, factor, notes) * share;
			}
		}
		if (t.base.minions != null)
		{
			for (Monster.Minion minion : t.base.minions)
			{
				for (Monster.Attack a : minion.monster.ak)
				{
					if (!protect.blocks(a.p))
					{
						total += attackDps(l, names, p, minion.monster, t, a, alwaysHits(minion.monster, a), 1, notes)
							* minion.present / minion.monster.ak.size();
					}
				}
			}
		}
		return total;
	}

	/** Aranea boots stop every other ranged attack from Araxxor (once every 8 ticks). */
	private static double boots(Set<String> names, Target t, Monster.Attack a, List<String> notes)
	{
		if (!t.name.equals("Araxxor") || !"ranged".equals(a.p) || !names.contains("Aranea boots"))
		{
			return 1;
		}
		note(notes, "Aranea boots: stop every other ranged attack");
		return 0.5;
	}

	/** The player's defence bonuses (by index) that this monster and its minions roll against, in or out of melee range. */
	static int[] defencesHit(Target t, boolean close)
	{
		List<Monster.Attack> all = new ArrayList<>();
		if (t.base.ak != null)
		{
			all.addAll(reachable(close, t, t.base.ak));
		}
		if (t.base.minions != null)
		{
			t.base.minions.forEach(m -> all.addAll(m.monster.ak));
		}
		return all.stream().mapToInt(a -> defenceIndex(a.d)).distinct().toArray();
	}

	/** Index of the player's defence bonus used against this attack style: stab, slash, crush, magic, ranged. */
	private static int defenceIndex(String style)
	{
		switch (style)
		{
			case "stab":
				return 0;
			case "slash":
				return 1;
			case "crush":
				return 2;
			case "magic":
				return 3;
			default:
				return 4;
		}
	}

	/**
	 * Damage per second from one of the monster's attacks if it used only that attack.
	 *
	 * @param sure whether it always hits
	 * @param through the share of its damage that your prayer lets through
	 */
	private static double attackDps(Loadout l, Set<String> names, PlayerSetup p, Monster m, Target t, Monster.Attack a,
		boolean sure, double through, List<String> notes)
	{
		return damage(l, names, m, t, a, sure ? -1 : defenceRoll(l, p, a), through, notes);
	}

	/** The player's total defence bonus of one type. */
	private static int defenceBonus(Loadout l, int idx)
	{
		int bonus = 0;
		for (int slot = 0; slot < Slots.COUNT; slot++)
		{
			Gear g = l.get(slot);
			if (g != null)
			{
				bonus += g.stats.defence(idx);
			}
		}
		return bonus;
	}

	/** The player's defence roll against this attack. */
	private static long defenceRoll(Loadout l, PlayerSetup p, Monster.Attack a)
	{
		int idx = defenceIndex(a.d);
		int bonus = defenceBonus(l, idx);
		CombatStyle.Type type = l.style == null ? CombatStyle.Type.CRUSH : l.style.type;
		int defPct = type.melee() ? p.meleeDefencePct : type == CombatStyle.Type.RANGED ? p.rangedDefencePct : p.magicDefencePct;
		int eff = p.defence * defPct / 100;
		if (idx == 3)
		{
			int magicPct = type == CombatStyle.Type.MAGIC ? p.magicMagicDefencePct : 100;
			int effMagic = p.magic * magicPct / 100;
			eff = effMagic * 7 / 10 + eff * 3 / 10;
		}
		if (l.style != null)
		{
			switch (l.style.stance)
			{
				case CONTROLLED:
					eff += 1;
					break;
				case DEFENSIVE:
				case LONGRANGE:
					eff += 3;
					break;
				default:
					break;
			}
		}
		return (long) (8 + eff) * (bonus + 64);
	}

	/**
	 * The monster's average damage per second with this attack: its accuracy against the player's defence roll (negative: it
	 * always hits), its max hit, damage-reducing gear (Elysian, Justiciar, Rondache), prayer and its attack speed.
	 */
	private static double damage(Loadout l, Set<String> names, Monster m, Target t, Monster.Attack a, long defRoll,
		double through, List<String> notes)
	{
		int skill;
		int offBonus;
		switch (a.r)
		{
			case "ranged":
				skill = m.rng;
				offBonus = m.ob == null ? 0 : m.ob[1];
				break;
			case "magic":
				skill = m.mag;
				offBonus = m.ob == null ? 0 : m.ob[2];
				break;
			default:
				skill = m.atk;
				offBonus = m.ob == null ? 0 : m.ob[0];
				break;
		}
		long atkRoll = (long) (9 + skill) * (offBonus + 64);
		double acc = defRoll < 0 ? 1 : DpsCalc.normalAccuracy(atkRoll, defRoll);
		int max = a.m;
		if (TROLL_THROWERS.contains(m.n) && names.contains("Neitiznot shield"))
		{
			max = Math.min(max, 2);
			note(notes, "Neitiznot shield: troll rocks hit at most 2");
		}

		HitDist dist = HitDist.linear(acc, Math.min(a.n, max), max);
		if (names.contains("Elysian spirit shield"))
		{
			dist = HitDist.mix(new double[]{0.3, 0.7}, dist, dist.map(d -> d - Math.max(1, d / 4), false));
			note(notes, "Elysian spirit shield: 70% chance to reduce damage by 25%");
		}
		if (names.contains("Justiciar faceguard") && names.contains("Justiciar chestguard") && names.contains("Justiciar legguards"))
		{
			final double reduction = 1 - defenceBonus(l, defenceIndex(a.d)) / 3000.0;
			dist = dist.map(d -> (int) (d * reduction), false);
			note(notes, "Justiciar set: damage reduced by defence bonus / 30 %");
		}
		double taken = through;
		if (names.contains("Rondache"))
		{
			// comes last, after what a prayer lets through
			dist = dist.map(d -> (int) (d * through) - 2, true);
			taken = 1;
			note(notes, "Rondache: -2 damage per hit");
		}
		if (m.n.startsWith("Revenant") && names.contains("Bracelet of ethereum") && "Charged".equals(l.get(Slots.HANDS).stats.version()))
		{
			taken *= 0.25;
			note(notes, "Bracelet of ethereum: -75% damage from revenants");
		}
		int speed = m.spd > 0 ? m.spd : 4;
		if (m.id == 13668 && t.phase("Enraged"))
		{
			speed = 4; // enraged Araxxor attacks every 4 ticks
		}
		return taken * dist.expected() / (speed * SECONDS_PER_TICK);
	}

	/** Adds a line to the notes once (when they're being collected). */
	private static void note(List<String> notes, String s)
	{
		if (notes != null && !notes.contains(s))
		{
			notes.add(s);
		}
	}
}
