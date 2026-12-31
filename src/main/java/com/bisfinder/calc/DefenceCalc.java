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
		if (notes != null && t.base.um != null && t.base.um.length > 0)
		{
			notes.add("Not modelled: " + String.join(", ", t.base.um));
		}
		if (attacks == null || attacks.isEmpty())
		{
			return new Incoming(0, protect, false, notes == null ? Collections.emptyList() : notes, null);
		}
		Set<String> names = l.names();
		String mix = notes == null ? null : mixNote(l, t, attacks);
		attacks = picked(l, p, t, reachable(l, t, attacks));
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
			notes.add(0, hitting.isEmpty()
				? "Prayer blocks all of this monster's regular attacks"
				: "Defending against: " + String.join(", ", hitting) + " (" + used + ")");
		}
		if (notes != null)
		{
			if (mix != null)
			{
				notes.add(mix);
			}
			notes.add("Regular attacks only: special attacks, enrage phases, minions and dodgeable mechanics aren't included");
		}
		return new Incoming(dps, used, true, notes == null ? Collections.emptyList() : notes, warning);
	}

	/**
	 * For monsters that mix melee with ranged / magic attacks, how their attacks are counted: an even mix in melee range,
	 * or only the ranged / magic ones from a distance. Null for single-style monsters and ones with their own rules.
	 */
	private static String mixNote(Loadout l, Target t, List<Monster.Attack> all)
	{
		if (meleeWhenClose(t) && l.style != null && l.style.type.melee())
		{
			return "In melee range it only uses melee";
		}
		if (PICKS_BEST_STYLE.contains(t.name))
		{
			return null;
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
		boolean close = l.style != null && l.style.type.melee();
		if (close)
		{
			List<String> parts = new ArrayList<>();
			boolean known = MELEE_SHARE.containsKey(t.name);
			byStyle.forEach((style, n) -> parts.add(style + " "
				+ Math.round(100 * n * share(t, true, style, byStyle.get("melee"), all.size())) + "%"));
			return "In melee range it mixes its attacks" + (known ? " (" : ": assumed equally often (") + String.join(", ", parts) + ")";
		}
		List<String> far = new ArrayList<>(byStyle.keySet());
		far.remove("melee");
		return "Out of melee range: only its " + String.join(" and ", far) + " attack" + (far.size() > 1 ? "s" : "")
			+ " can reach you";
	}

	/** The overhead prayer that lets through the least damage (what Auto picks). */
	private static Protect bestPrayer(Loadout l, Set<String> names, PlayerSetup p, Target t, List<Monster.Attack> attacks)
	{
		Protect best = Protect.NONE;
		double least = Double.MAX_VALUE;
		for (Protect candidate : new Protect[]{Protect.SWITCH, Protect.MELEE, Protect.RANGED, Protect.MAGIC, Protect.NONE})
		{
			if (candidate == Protect.SWITCH && !PRAYER_SWITCH.contains(t.name))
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
		if (protect != Protect.MELEE && protect != Protect.RANGED && protect != Protect.MAGIC)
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
			if (candidate == Protect.SWITCH && !PRAYER_SWITCH.contains(t.name))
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
	 * Bosses whose attacks are telegraphed, so players switch protection prayers to block every regular attack.
	 * Auto assumes switching on these.
	 */
	private static final Set<String> PRAYER_SWITCH = new HashSet<>(Arrays.asList(
		"Yama", "Zulrah", "TzTok-Jad", "JalTok-Jad", "Corrupted Hunllef", "Crystalline Hunllef", "The Leviathan",
		"Phantom Muspah"));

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

	/**
	 * How often bosses that mix their attacks use melee on a player in melee range, where the OSRS Wiki gives it.
	 * The Kalphite Queen's (1/2) is left out until her magic and ranged max hits are right (see TODO.md).
	 */
	private static final Map<String, Double> MELEE_SHARE = new HashMap<>();

	static
	{
		MELEE_SHARE.put("General Graardor", 2.0 / 3);
		MELEE_SHARE.put("K'ril Tsutsaroth", 2.0 / 3);
		MELEE_SHARE.put("Corporeal Beast", 0.4);
	}

	/**
	 * How often the monster uses one of its attacks: from {@link #MELEE_SHARE} where that's known (attacks of the same
	 * kind share it), otherwise each equally often.
	 * @param melee how many of its {@code count} attacks are melee
	 */
	private static double share(Target t, boolean close, String style, int melee, int count)
	{
		Double known = MELEE_SHARE.get(t.name);
		if (known == null || !close || melee == 0 || melee == count)
		{
			return 1.0 / count;
		}
		return "melee".equals(style) ? known / melee : (1 - known) / (count - melee);
	}

	/** Bosses that pick the one style that hits you hardest instead of mixing their attacks. */
	private static final Set<String> PICKS_BEST_STYLE = new HashSet<>(Arrays.asList("Araxxor"));

	/**
	 * Share of damage that still gets through a protection prayer, for bosses where prayer only reduces it
	 * (OSRS Wiki). Missing entries: the prayer blocks the style completely.
	 */
	private static double prayedFraction(Target t, Monster.Attack a)
	{
		if (t.name.equals("Araxxor"))
		{
			switch (a.p)
			{
				case "melee":
					return 5.0 / Math.max(5, a.m); // prayed melee hits up to 5
				case "ranged":
					return 0.55;
				case "magic":
					return 0.5;
				default:
					break;
			}
		}
		if ("melee".equals(a.p))
		{
			switch (t.name)
			{
				case "Callisto":
				case "Artio":
					return 0.5; // Protect from Melee only halves their swipe
				case "Duke Sucellus":
					return 0.75; // his slam still hits up to 42 of 56
				default:
					break;
			}
		}
		return 0;
	}

	/**
	 * The attacks the monster can actually use on you: melee only reaches you when you fight in melee range,
	 * and some bosses only melee you up close.
	 */
	private static List<Monster.Attack> reachable(Loadout l, Target t, List<Monster.Attack> attacks)
	{
		boolean close = l.style != null && l.style.type.melee();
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
		boolean close = l.style != null && l.style.type.melee();
		int melee = (int) attacks.stream().filter(a -> "melee".equals(a.r)).count();
		for (Monster.Attack a : attacks)
		{
			double factor = protect.blocks(a.p) ? prayedFraction(t, a) : 1;
			if (factor > 0)
			{
				total += attackDps(l, names, p, t, a, notes) * factor * share(t, close, a.r, melee, attacks.size());
			}
		}
		return total;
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

	/** Damage per second from one of the monster's attacks if it used only that attack. */
	private static double attackDps(Loadout l, Set<String> names, PlayerSetup p, Target t, Monster.Attack a, List<String> notes)
	{
		int idx = defenceIndex(a.d);
		int bonus = defenceBonus(l, idx);
		long defRoll = defenceRoll(l, p, a);
		return damage(l, names, t, a, idx, bonus, defRoll, notes);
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
	 * The monster's average damage per second with this attack: its accuracy against the player's defence roll, its
	 * max hit, damage-reducing gear (Elysian, Justiciar, Rondache) and its attack speed.
	 */
	private static double damage(Loadout l, Set<String> names, Target t, Monster.Attack a, int idx, int bonus, long defRoll,
		List<String> notes)
	{
		Monster m = t.base;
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
		double acc = ALWAYS_ACCURATE_IDS.contains(m.id) ? 1 : DpsCalc.normalAccuracy(atkRoll, defRoll);
		int max = a.m;
		if (TROLL_THROWERS.contains(m.n) && names.contains("Neitiznot shield"))
		{
			max = Math.min(max, 2);
			note(notes, "Neitiznot shield: troll rocks hit at most 2");
		}

		HitDist dist = HitDist.linear(acc, 0, max);
		if (names.contains("Elysian spirit shield"))
		{
			dist = HitDist.mix(new double[]{0.3, 0.7}, dist, dist.map(d -> d - Math.max(1, d / 4), false));
			note(notes, "Elysian spirit shield: 70% chance to reduce damage by 25%");
		}
		if (names.contains("Justiciar faceguard") && names.contains("Justiciar chestguard") && names.contains("Justiciar legguards"))
		{
			final double reduction = 1 - bonus / 3000.0;
			dist = dist.map(d -> (int) (d * reduction), false);
			note(notes, "Justiciar set: damage reduced by defence bonus / 30 %");
		}
		if (names.contains("Rondache"))
		{
			dist = dist.map(d -> d - 2, true);
			note(notes, "Rondache: -2 damage per hit");
		}
		int speed = m.spd > 0 ? m.spd : 4;
		if (m.id == 13668 && t.phase("Enraged"))
		{
			speed = 4; // enraged Araxxor attacks every 4 ticks
		}
		return dist.expected() / (speed * SECONDS_PER_TICK);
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
