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
 * OSRS Wiki DPS calculator's NPC-vs-player formulas (Elysian, Justiciar, Rondache included), and its boss pages for how
 * often they use each attack. Where the wiki doesn't say, the result is a range. Attacks you can dodge, poison and most
 * special mechanics aren't counted.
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
		/** Expected damage taken per second: the most it can be, where the wiki doesn't say how often each attack is used. */
		public final double dps;
		/** The least it can be: the same as {@link #dps} when it's known. */
		public final double least;
		/** How many players share the kill: 1 but for bosses that are only fought in a team. */
		public final int team;
		/** The protection prayer this assumes (resolved when Auto). */
		public final Protect prayer;
		/** False if nothing is known about its attacks. */
		public final boolean modelled;
		public final List<String> notes;
		/** Set when the prayer you picked blocks nothing that reaches you, or another prayer takes clearly less damage. */
		public final String prayerWarning;

		Incoming(double[] taken, int team, Protect prayer, boolean modelled, List<String> notes, String prayerWarning)
		{
			this.least = taken[0];
			this.dps = taken[1];
			this.team = team;
			this.prayer = prayer;
			this.modelled = modelled;
			this.notes = notes;
			this.prayerWarning = prayerWarning;
		}

		/** The damage one player takes in a kill that takes this long alone. */
		public double perKill(double seconds)
		{
			return dps * seconds / team;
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
		if (notes != null && t.base.um != null && t.base.um.length > 0 && !BREATHS_COUNTED.contains(t.name))
		{
			notes.add("Not modelled: " + String.join(", ", t.base.um));
			if (Arrays.asList(t.base.um).contains("Dragonfire"))
			{
				notes.add("Bring an antifire potion or a dragonfire-blocking shield: dragonfire isn't counted");
			}
		}
		boolean close = l.style != null && l.style.type.melee();
		List<Monster.Minion> minions = minions(t, close);
		if ((attacks == null || attacks.isEmpty()) && minions.isEmpty() && t.base.av == null)
		{
			return new Incoming(NOTHING, 1, protect, false, notes == null ? Collections.emptyList() : notes, null);
		}
		Set<String> names = l.names();
		if (attacks == null)
		{
			attacks = Collections.emptyList();
		}
		if (MAGIC_IS_SPECIAL.contains(t.name))
		{
			attacks = attacks.stream().filter(a -> !"magic".equals(a.p)).collect(Collectors.toList());
		}
		List<Monster.Attack> every = attacks;
		attacks = picked(l, p, t, reachable(close, t, attacks));
		Protect used = protect;
		double[] taken;
		String warning = null;
		if (protect == Protect.AUTO)
		{
			used = bestPrayer(l, names, p, t, attacks);
			taken = taken(l, names, p, t, attacks, used, notes);
		}
		else
		{
			taken = taken(l, names, p, t, attacks, protect, notes);
			if (explain)
			{
				warning = prayerWarning(l, names, p, t, attacks, protect, taken[1]);
			}
		}
		if (notes != null)
		{
			List<String> hitting = new ArrayList<>();
			for (Monster.Attack a : attacks)
			{
				String label = a.d + (used.blocks(a.p) ? " (reduced by prayer)" : "none".equals(a.p) ? " (prayer does nothing)" : "");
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
			notes.add(0, !hitting.isEmpty() ? "Defending against: " + String.join(", ", hitting) + " (" + used + ")"
				: attacks.isEmpty() ? "Done right, its attacks don't hit you" : "Prayer blocks all of this monster's regular attacks");
			if (t.base.av != null)
			{
				notes.add("You can dodge these, so they aren't counted: " + String.join(", ", t.base.av));
			}
			String mix = mixNote(l, t, every, used, taken[0] < taken[1] - 1e-9);
			if (mix != null)
			{
				notes.add(mix);
			}
			if (ALSO.containsKey(t.name))
			{
				notes.add(ALSO.get(t.name));
			}
			if (taken[0] < taken[1] - 1e-9 && notes.stream().noneMatch(n -> n.contains("this is a range")))
			{
				notes.add(UNKNOWN_THROUGH.contains(t.name) ? "The wiki doesn't say how much of its damage prayer stops, so this is a range" : often(t));
			}
			if (t.base.vs && taken[1] > 0)
			{
				notes.add("The wiki gives no fixed attack speed for it, so this counts one attack every 4 ticks");
			}
			if (t.toaDamagePct != 100)
			{
				notes.add("Raid level " + t.toaInvocation + ": hits do " + (t.toaDamagePct - 100) + "% more");
			}
			if (minions.isEmpty())
			{
				notes.add("Regular attacks only: special attacks, enrage phases, minions and dodgeable mechanics aren't included");
			}
			else
			{
				notes.add("Includes " + t.base.minionNote);
				notes.add("Regular attacks only: special attacks, enrage phases and dodgeable mechanics aren't included");
			}
		}
		return new Incoming(taken, t.name.equals("Nex") ? NEX_TEAM : 1, used, true, notes == null ? Collections.emptyList() : notes, warning);
	}

	private static final double[] NOTHING = {0, 0};
	/** The team size of the OSRS Wiki's guide to killing Nex. She isn't realistic to fight alone. */
	private static final int NEX_TEAM = 5;
	/** Bosses whose dragonfire is counted. */
	private static final Set<String> BREATHS_COUNTED = new HashSet<>(Arrays.asList("King Black Dragon", "Vorkath"));

	/** Things these bosses also do to you that gear can't change or the wiki gives no numbers for. */
	private static final Map<String, String> ALSO = new HashMap<>();

	static
	{
		ALSO.put("Abyssal Sire", "The wiki doesn't say how often he uses each of his three swings, so this is a range");
		ALSO.put("Cerberus", "Her three souls cost you 30 prayer points each when you pray against them, which isn't counted");
		ALSO.put("K'ril Tsutsaroth", "While you pray against melee, 1 in 9 of his melee hits is a smash that does 35-49 and drains half your prayer");
		ALSO.put("King Black Dragon", "Counts his three special breaths, and a super antifire potion for the normal one");
		ALSO.put("Nex", "In a team of " + NEX_TEAM + ". The wiki doesn't say how often she picks you, so this is a range. Ranged is only for her shadow phase");
		ALSO.put("Scorpia", "Her offspring hit up to 2 each with ranged, which isn't counted");
		ALSO.put("Vet'ion", "Protect from Melee is for the hellhounds he summons");
		ALSO.put("Calvar'ion", "Protect from Melee is for the hellhounds he summons");
		ALSO.put("Vorkath", "Counts a super antifire potion for his dragonfire");
		ALSO.put("Yama", "His poison, fire glyphs and the shaking cavern aren't counted");
		ALSO.put("Zulrah", "Her venom and snakelings aren't counted. A ring of recoil or suffering kills the snakelings");
	}

	/** The monsters that attack you along with this boss. Zilyana's melee bodyguard can't catch a player who keeps moving. */
	private static List<Monster.Minion> minions(Target t, boolean close)
	{
		if (t.base.minions == null)
		{
			return Collections.emptyList();
		}
		if (!close && t.name.equals("Commander Zilyana"))
		{
			return t.base.minions.stream().filter(m -> !"melee".equals(m.monster.ak.get(0).p)).collect(Collectors.toList());
		}
		return t.base.minions;
	}

	/**
	 * For monsters that mix melee with ranged / magic attacks, how their attacks are counted: an even mix in melee range,
	 * or only the ranged / magic ones from a distance. Null for single-style monsters and ones with their own rules.
	 */
	private static String mixNote(Loadout l, Target t, List<Monster.Attack> all, Protect protect, boolean range)
	{
		if (meleeWhenClose(t) && l.style != null && l.style.type.melee())
		{
			return "In melee range it only uses melee";
		}
		if (PICKS_BEST_STYLE.contains(t.name))
		{
			return null;
		}
		if (adapts(t))
		{
			return "It uses the attack you're weakest against, and changes when your prayer or gear does";
		}
		if (t.name.startsWith("Karamel"))
		{
			return "She uses ranged on players next to her, and magic on those further away";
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
			return parts.size() < 2 ? null : (close ? "In melee range" : "Out of melee range") + " it mixes its attacks (" + String.join(", ", parts) + ")";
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
		if (byStyle.size() < 2 || t.name.equals("Nex"))
		{
			return null;
		}
		String odds = range ? ". " + often(t) : "";
		if (!byStyle.containsKey("melee"))
		{
			return switches(t, all) ? null : "It mixes its attacks (" + String.join(", ", byStyle.keySet()) + ")" + odds;
		}
		if (close)
		{
			return "In melee range it mixes its attacks (" + String.join(", ", byStyle.keySet()) + ")" + odds;
		}
		List<String> far = new ArrayList<>(byStyle.keySet());
		far.remove("melee");
		return "Out of melee range: only its " + String.join(" and ", far) + " attack" + (far.size() > 1 ? "s" : "")
			+ " can reach you" + (far.size() > 1 && !switches(t, all) ? odds : "");
	}

	/** Why the damage is a range: the wiki gives no odds for its attacks, or only which one it uses most. */
	private static String often(Target t)
	{
		String most = MOSTLY.get(t.name);
		return most == null ? "The wiki doesn't say how often it uses each, so this is a range"
			: "It mostly uses " + most + ", but the wiki doesn't say how often, so this is a range";
	}

	/** The overhead prayer the OSRS Wiki advises for reasons the damage here doesn't show, or null. */
	private static Protect advised(Target t, Set<String> names, boolean close)
	{
		switch (t.name)
		{
			case "Corporeal Beast": // its magic hits harder and more often
			case "Kalphite Queen": // you step away when her melee lands a lot
			case "Ice Troll King": // Protect from Melee makes him throw you into the wall
			case "Kephri":
			case "Cerberus":
				return Protect.MAGIC;
			case "Tekton": // for the hits you don't dodge
				return Protect.MELEE;
			case "Zulrah": // her tanzanite form picks at random, magic far more often
				return randomZulrah(t) ? Protect.MAGIC : null;
			case "Pestilent Bloat":
				return Protect.RANGED;
			case "Vet'ion":
			case "Calvar'ion":
				return Protect.MELEE; // for the hellhounds
			case "Verzik Vitur":
				return t.base.v != null && t.base.v.endsWith("Phase 1") ? Protect.MAGIC : null;
			case "Scorpia":
				return close ? null : Protect.RANGED; // for her offspring: frozen, she can't reach you
			case "Vorkath":
				return !close && dragonShield(names) ? Protect.RANGED : Protect.MAGIC;
			default:
				return null;
		}
	}

	/** The overhead prayer that lets through the least damage (what Auto picks), or the one the wiki advises. */
	private static Protect bestPrayer(Loadout l, Set<String> names, PlayerSetup p, Target t, List<Monster.Attack> attacks)
	{
		Protect advised = advised(t, names, l.style != null && l.style.type.melee());
		if (advised != null)
		{
			return advised;
		}
		Protect best = Protect.NONE;
		double[] least = {1e9, 1e9};
		for (Protect candidate : new Protect[]{Protect.NONE, Protect.SWITCH, Protect.MELEE, Protect.RANGED, Protect.MAGIC})
		{
			if (candidate == Protect.SWITCH && !switches(t, attacks))
			{
				continue;
			}
			// where the odds aren't known, halfway between the least and the most it can do; then the one that can do least at worst
			double[] d = taken(l, names, p, t, attacks, candidate, null);
			double better = d[0] + d[1] - least[0] - least[1];
			if (better < -1e-9 || (better < 1e-9 && d[1] < least[1] - 1e-9))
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
			|| attacks.isEmpty() || protect == advised(t, names, l.style != null && l.style.type.melee()))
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
			double d = taken(l, names, p, t, attacks, candidate, null)[1];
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
		"Akkha", "Zebak", "Elidinis' Warden", "Tumeken's Warden", "Demonic gorilla", "Tortured gorilla", "Tormented Demon", "Great Olm",
		"Nylocas Vasilias", "Sotetseg", "Verzik Vitur", "Maggot King", "Moia", "Dagon'hai Elder", "The Whisperer", "Venenatis", "Spindel",
		"Hydra", "Colossal Hydra", "Parasite", "Parasite (Phosani's Nightmare)", "Scurrius", "Dusk"));

	/** Whether players switch prayers here: only where the attacks that reach them come in more than one style. */
	private static boolean switches(Target t, List<Monster.Attack> attacks)
	{
		return PRAYER_SWITCH.contains(t.name) && !randomZulrah(t) && attacks.stream().map(a -> a.p).distinct().count() > 1;
	}

	/** Zulrah's tanzanite form attacks with ranged and magic at random, so there's no switching prayers in time. */
	private static boolean randomZulrah(Target t)
	{
		return t.name.equals("Zulrah") && "Tanzanite".equals(t.base.v);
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
		"Spindel", "Callisto", "Artio", "Duke Sucellus", "Dark beast", "Night beast", "Lava Strykewyrm", "Nezikchened", "Tarn",
		"Muttadile", "Ocellus", "Barrelchest", "Giant Sea Snake", "Venator", "Venator (The Blood Moon Rises)", "Abyssal guardian",
		"Killerwatt", "Experiment No.2", "Hopeless creature"));

	/** Bosses that can't touch a player who stays out of melee range: one who keeps moving, or binds them (OSRS Wiki). */
	private static final Set<String> CLOSE_ONLY = new HashSet<>(Arrays.asList("Commander Zilyana", "Scorpia", "Dreadnoth the Jellied"));

	/** Monsters that come up to you to use their melee, so it reaches you from a distance as well (OSRS Wiki). */
	private static final Set<String> COMES_TO_YOU = new HashSet<>(Arrays.asList("Akkha", "Dusk"));

	/** Monsters that only use their magic in melee range, and come up to you otherwise (OSRS Wiki). */
	private static final Set<String> MAGIC_WHEN_CLOSE = new HashSet<>(Arrays.asList("Flambeed", "Flambeed (Nightmare Zone)",
		"Moss Giant (Iorwerth Dungeon)", "Suqah"));

	/** The style bosses use most, where the wiki says so without giving the odds: at least half of their attacks. */
	private static final Map<String, String> MOSTLY = new HashMap<>();

	static
	{
		MOSTLY.put("Kree'arra", "ranged");
		MOSTLY.put("Chaos Elemental", "magic");
		MOSTLY.put("Skotizo", "melee"); // while you're in melee range
		MOSTLY.put("Zulrah", "magic"); // in her tanzanite form
		MOSTLY.put("Sea Troll Queen", "magic");
		MOSTLY.put("Shellbane gryphon", "melee");
		MOSTLY.put("Crazy archaeologist", "ranged");
		MOSTLY.put("Deranged archaeologist", "ranged");
		MOSTLY.put("Treus Dayth", "ranged");
		MOSTLY.put("Essyllt", "melee");
		MOSTLY.put("Zygomite", "melee");
	}

	/** Whether this monster only uses melee on a player in melee range. */
	private static boolean meleeWhenClose(Target t)
	{
		return MELEE_WHEN_CLOSE.contains(t.name);
	}

	private static final String[] STYLES = {"melee", "ranged", "magic"};

	/**
	 * How often bosses that mix their attacks use each style (melee, ranged, magic, by the prayer that blocks it) on a
	 * player in melee range, where the OSRS Wiki gives it.
	 */
	private static final Map<String, double[]> SHARES = new HashMap<>();
	/** The same for a player further away. */
	private static final Map<String, double[]> SHARES_FAR = new HashMap<>();

	static
	{
		// swap after a set number of attacks, or with the same chance from either style: as often one as the other
		for (String name : new String[]{"Alchemical Hydra", "Hydra", "Colossal Hydra", "Great Olm", "Crystalline Hunllef", "Corrupted Hunllef",
			"Parasite", "Parasite (Phosani's Nightmare)"})
		{
			SHARES.put(name, new double[]{0, 0.5, 0.5});
			SHARES_FAR.put(name, new double[]{0, 0.5, 0.5});
		}
		for (String name : new String[]{"Venenatis", "Spindel", "Yama", "Kalphite Queen"})
		{
			SHARES_FAR.put(name, new double[]{0, 0.5, 0.5});
		}
		// six attacks of each in turn
		SHARES.put("Akkha", new double[]{1.0 / 3, 1.0 / 3, 1.0 / 3});
		SHARES_FAR.put("Akkha", new double[]{1.0 / 3, 1.0 / 3, 1.0 / 3});
		SHARES.put("Typhor", new double[]{0.5, 0, 0.5});
		SHARES.put("Tok-Xil (Construction)", new double[]{0.5, 0.5, 0});
		SHARES_FAR.put("Corporeal Beast", new double[]{0, 0, 1}); // each of the three as often
		SHARES_FAR.put("Mithril dragon", new double[]{0, 0.6, 0.4});
		SHARES.put("General Graardor", new double[]{2.0 / 3, 1.0 / 3, 0});
		SHARES.put("K'ril Tsutsaroth", new double[]{2.0 / 3, 0, 1.0 / 3});
		SHARES.put("Corporeal Beast", new double[]{0.4, 0, 0.6});
		SHARES.put("Kalphite Queen", new double[]{0.5, 0.25, 0.25});
		SHARES.put("Mithril dragon", new double[]{0.6, 0, 0.4});
	}

	/** {@link #SHARES} for this player, or null when the wiki doesn't say. Obor's depend on the prayer you use. */
	private static double[] shares(Target t, boolean close, Protect protect)
	{
		if (t.name.equals("Dusk") && "Second form".equals(t.base.v))
		{
			// he swaps style for a sixth of his attacks, or a third when you're praying against it: half and half if you keep up with him
			return protect == Protect.MELEE ? new double[]{1.0 / 3, 2.0 / 3, 0} : protect == Protect.RANGED ? new double[]{2.0 / 3, 1.0 / 3, 0}
				: new double[]{0.5, 0.5, 0};
		}
		if (t.name.equals("Obor") && close)
		{
			return protect == Protect.RANGED ? new double[]{2.0 / 3, 1.0 / 3, 0} : new double[]{0.5, 0.5, 0};
		}
		if (t.name.equals("King Black Dragon"))
		{
			return new double[]{close ? 1.0 / 3 : 0, 0, 0}; // the rest are breaths
		}
		return (close ? SHARES : SHARES_FAR).get(t.name);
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

	/** Monsters that go for a style you aren't praying against, and change it when your prayer does (OSRS Wiki). */
	private static final Set<String> ADAPTS = new HashSet<>(Arrays.asList("Kroy", "Dagannoth mother", "Dagannoth mother (Nightmare Zone)",
		"Saradomin wizard", "Skeletal Mystic", "Skeleton (mage)"));

	/** Whether this monster uses the style that hurts you most. Every revenant does, whatever you wear. */
	private static boolean adapts(Target t)
	{
		return ADAPTS.contains(t.name) || (t.name.startsWith("Revenant ") && !t.name.equals("Revenant maledictus"));
	}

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
		THROUGH_PRAYER.put("Archive Guardian", new double[]{0, 0.2, 0});
		THROUGH_PRAYER.put("Artio", new double[]{0.5, 0, 0});
		THROUGH_PRAYER.put("Bork", new double[]{8.0 / 30, 0, 0});
		THROUGH_PRAYER.put("Callisto", new double[]{0.5, 0, 0});
		THROUGH_PRAYER.put("Corporeal Beast", new double[]{0, 0, 2.0 / 3});
		THROUGH_PRAYER.put("Corrupted Hunllef", new double[]{0, 0.24, 0.24}); // 12 of 50 (Crystalline) without crystal armour
		THROUGH_PRAYER.put("Crystalline Hunllef", new double[]{0, 0.24, 0.24});
		THROUGH_PRAYER.put("Demonic Brutus", new double[]{4.0 / 43, 0, 0});
		THROUGH_PRAYER.put("Doom of Mokhaiotl", new double[]{0.5, 0, 0});
		THROUGH_PRAYER.put("Dreadnoth the Jellied", new double[]{30.0 / 45, 0, 0});
		THROUGH_PRAYER.put("Duke Sucellus", new double[]{5.0 / 11, 0, 0}); // the icicles
		THROUGH_PRAYER.put("Dusk", new double[]{0.2, 7.0 / 15, 0});
		THROUGH_PRAYER.put("Fragment of Seren", new double[]{0, 0.25, 0});
		THROUGH_PRAYER.put("Giant rat (Scurrius)", new double[]{0.25, 0, 0});
		THROUGH_PRAYER.put("Great Olm", new double[]{0, 0.25, 0.25});
		THROUGH_PRAYER.put("Hespori", new double[]{0, 0.25, 3.0 / 14});
		THROUGH_PRAYER.put("Imp (The Dagon'hai)", new double[]{0.1, 0, 0});
		THROUGH_PRAYER.put("Kephri", new double[]{0, 0, 1.0 / 3});
		THROUGH_PRAYER.put("Kob", new double[]{27.0 / 57, 0, 0});
		THROUGH_PRAYER.put("Mad Angel", new double[]{5.0 / 31, 0, 0});
		THROUGH_PRAYER.put("Maggot King", new double[]{35.0 / 55, 0, 0});
		THROUGH_PRAYER.put("Muttadile", new double[]{0, 0.5, 0.5});
		THROUGH_PRAYER.put("Nex", new double[]{0.2, 0.5, 0.5});
		THROUGH_PRAYER.put("Nylocas Vasilias", new double[]{0, 17.0 / 70, 17.0 / 70});
		THROUGH_PRAYER.put("Obor", new double[]{0, 0.5, 0});
		THROUGH_PRAYER.put("Ocellus", new double[]{5.0 / 33, 0, 0});
		THROUGH_PRAYER.put("Pestilent Bloat", new double[]{0, 0.75, 0});
		THROUGH_PRAYER.put("Revenant maledictus", new double[]{0.5, 0.5, 0.5});
		THROUGH_PRAYER.put("Skeletal Mystic", new double[]{0.5, 0, 0.5});
		THROUGH_PRAYER.put("Sotetseg", new double[]{22.0 / 45, 0, 0});
		THROUGH_PRAYER.put("The Hueycoatl", new double[]{2.0 / 14, 2.0 / 14, 2.0 / 14});
		THROUGH_PRAYER.put("The Maiden of Sugadinti", new double[]{0, 0, 0.5});
		THROUGH_PRAYER.put("The Nightmare", new double[]{0.2, 0.2, 0.2});
		THROUGH_PRAYER.put("Treus Dayth", new double[]{0, 10.0 / 15, 0});
		THROUGH_PRAYER.put("Vanguard", new double[]{0.5, 0.5, 0.5});
		THROUGH_PRAYER.put("Vardorvis", new double[]{0.25, 0, 0});
		THROUGH_PRAYER.put("Vasa Nistirio", new double[]{0, 0.5, 0.5});
		THROUGH_PRAYER.put("Zebak", new double[]{1.0 / 3, 0, 0});
	}

	/** Monsters that still do some damage through the right prayer, where the wiki doesn't say how much: counted as a range. */
	private static final Set<String> UNKNOWN_THROUGH = new HashSet<>(Arrays.asList("Xarth", "Xamphur", "Ezekiel", "Arrg", "Elidinis' Warden",
		"Tumeken's Warden", "Spawn", "Scion", "Venator", "Venator (The Blood Moon Rises)", "Deathly mage", "Deathly ranger", "Keef",
		"Menaphite Akh", "Ranis Drakan", "Robert the Strong", "Justiciar Zachariah", "The Jormungand", "Vampyre Snail", "Warped Terrorbird",
		"Nylocas Hagios", "Nylocas Toxobolos", "Don't Know What", "Mother", "Wyrd"));

	/** Share of this attack's damage that still gets through the right protection prayer (see {@link #THROUGH_PRAYER}). */
	private static double prayedFraction(Target t, Monster.Attack a)
	{
		boolean melee = "melee".equals(a.p);
		boolean ranged = "ranged".equals(a.p);
		switch (t.name)
		{
			case "Araxxor":
				return melee ? 5.0 / Math.max(5, a.m) : ranged ? 18.0 / 34 : 0.5; // prayed melee hits up to 5
			case "Yama":
				boolean last = t.base.v != null && t.base.v.endsWith("Phase 3");
				return melee ? (last ? 22.0 : 6.0) / 46 : last ? 3.0 / 46 : 0;
			case "Verzik Vitur":
				// her second form's slam ignores prayer and its blood spells are blocked completely; the rest is halved
				boolean second = t.base.v != null && t.base.v.endsWith("Phase 2");
				return !second || ranged ? 0.5 : melee ? 1 : 0;
			default:
				if (UNKNOWN_THROUGH.contains(t.name))
				{
					return 1;
				}
				double[] through = THROUGH_PRAYER.get(t.name);
				return through == null ? 0 : through[melee ? 0 : ranged ? 1 : 2];
		}
	}

	/** Attacks that always hit, whatever your defence (OSRS Wiki): the monster's name and the attack's style. */
	private static final Set<String> ALWAYS_HIT = new HashSet<>(Arrays.asList("Kalphite Queen ranged", "Kalphite Queen magic",
		"The Maiden of Sugadinti magic", "Sotetseg magic"));

	private static boolean alwaysHits(Monster m, Monster.Attack a)
	{
		return a.s == 1 || ALWAYS_ACCURATE_IDS.contains(m.id) || ALWAYS_HIT.contains(m.n + " " + a.p);
	}

	/**
	 * The attacks the monster can actually use on you: melee only reaches you when you fight in melee range,
	 * and some bosses only melee you up close.
	 */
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
		if (t.name.startsWith("Karamel") && other.size() == 2)
		{
			// her magic is for players further away, her ranged for close by
			return other.stream().filter(a -> close == "ranged".equals(a.p)).collect(Collectors.toList());
		}
		if (COMES_TO_YOU.contains(t.name))
		{
			return attacks;
		}
		if (!close && !melee.isEmpty() && MAGIC_WHEN_CLOSE.contains(t.name))
		{
			return melee;
		}
		if (!close && CLOSE_ONLY.contains(t.name))
		{
			return Collections.emptyList();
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
	 * The least and most damage per second from the attacks the monster uses and its minions'. They're the same where the
	 * wiki says how often it uses each attack (see {@link #shares}) and what your prayer lets through.
	 */
	private static double[] taken(Loadout l, Set<String> names, PlayerSetup p, Target t, List<Monster.Attack> attacks,
		Protect protect, List<String> notes)
	{
		boolean close = l.style != null && l.style.type.melee();
		int n = attacks.size();
		double[] low = new double[n];
		double[] high = new double[n];
		for (int i = 0; i < n; i++)
		{
			Monster.Attack a = attacks.get(i);
			boolean blocked = protect.blocks(a.p);
			double through = blocked ? prayedFraction(t, a) : 1;
			if (blocked && protect == Protect.SWITCH && t.name.equals("Dusk") && n > 1)
			{
				// you can only pray against the style he used last, and a third of the time he swaps
				through = (2 * through + 1) / 3;
			}
			if (t.name.equals("The Nightmare") && protect != Protect.NONE && !blocked)
			{
				through = 1.2; // she punishes the wrong prayer
			}
			if (through > 0)
			{
				high[i] = attackDps(l, names, p, t.base, t, a, alwaysHits(t.base, a), through, notes) * boots(names, t, a, notes);
			}
			if (t.name.equals("Verac the Defiled"))
			{
				// a quarter of his attacks ignore your defence, and do up to 15 instead of 23 through prayer
				high[i] = high[i] * 0.75 + attackDps(l, names, p, t.base, t, a, true, blocked ? 15.0 / 23 : 1, notes) * 0.25;
			}
			low[i] = blocked && UNKNOWN_THROUGH.contains(t.name) ? 0 : high[i];
			if (t.name.equals("Abyssal Sire"))
			{
				low[i] = blocked ? high[i] * 6 / 26 : 0; // two of his three swings do 6 through prayer, not 26
			}
		}
		double[] total = mixed(t, attacks, low, high, shares(t, close, protect), protect, close, names);
		double more = 0;
		double seconds = Math.max(1, t.base.spd) * SECONDS_PER_TICK;
		if (t.name.equals("K'ril Tsutsaroth") && close && protect == Protect.MELEE)
		{
			more += 2.0 / 27 * 42 / seconds; // his smash: 35 to 49, whatever you wear
		}
		if (t.name.equals("King Black Dragon"))
		{
			more += (close ? 1.0 / 3 : 0.5) * breath(names, protect, 10, 12, 15, 50) / 2 / seconds;
		}
		for (Monster.Minion minion : minions(t, close))
		{
			for (Monster.Attack a : minion.monster.ak)
			{
				if (!protect.blocks(a.p))
				{
					more += attackDps(l, names, p, minion.monster, t, a, alwaysHits(minion.monster, a), 1, notes)
						* minion.present / minion.monster.ak.size();
				}
			}
		}
		total[0] += more;
		total[1] += more;
		return total;
	}

	/** The least and most its own attacks can do together, given what each does alone ({@code low} to {@code high}). */
	private static double[] mixed(Target t, List<Monster.Attack> attacks, double[] low, double[] high, double[] known, Protect protect,
		boolean close, Set<String> names)
	{
		int n = attacks.size();
		if (known != null)
		{
			double[] sum = new double[2];
			for (int i = 0; i < n; i++)
			{
				double share = share(known, attacks.get(i), attacks);
				sum[0] += low[i] * share;
				sum[1] += high[i] * share;
			}
			return sum;
		}
		if (t.name.equals("Nex"))
		{
			return nex(attacks, high, protect);
		}
		double least = n == 0 ? 0 : Arrays.stream(low).min().getAsDouble();
		double most = n == 0 ? 0 : Arrays.stream(high).max().getAsDouble();
		if (adapts(t))
		{
			return new double[]{most, most};
		}
		if (t.name.equals("Vorkath"))
		{
			// with a super antifire potion
			double fire = breath(names, protect, 0, 5, 10, 60) / 2 / (t.base.spd * SECONDS_PER_TICK);
			if (!close)
			{
				// out of melee range he uses 3 magic attacks for every 4 ranged ones, next to an unknown number of breaths
				double other = 0;
				for (int i = 0; i < n; i++)
				{
					other += high[i] * ("magic".equals(attacks.get(i).p) ? 3 : 4) / 7;
				}
				return new double[]{Math.min(other, fire), Math.max(other, fire)};
			}
			least = Math.min(least, fire);
			most = Math.max(most, fire);
		}
		String mostly = MOSTLY.get(t.name);
		for (int i = 0; mostly != null && i < n; i++)
		{
			if (mostly.equals(attacks.get(i).p))
			{
				return new double[]{Math.min(low[i], (low[i] + least) / 2), Math.max(high[i], (high[i] + most) / 2)};
			}
		}
		return new double[]{least, most};
	}

	/**
	 * Nex: melee and magic in four of her five phases of 20% HP, melee and ranged in the shadow phase, where you pray against
	 * ranged. The most is when she always attacks you, the least when she never does.
	 */
	private static double[] nex(List<Monster.Attack> attacks, double[] high, Protect protect)
	{
		double usual = 0;
		double shadow = 0;
		for (int i = 0; i < high.length; i++)
		{
			String style = attacks.get(i).p;
			boolean ranged = "ranged".equals(style);
			if (!ranged)
			{
				usual = Math.max(usual, high[i]);
			}
			if (!"magic".equals(style))
			{
				shadow = Math.max(shadow, ranged && protect != Protect.NONE && !protect.blocks(style) ? high[i] / 2 : high[i]);
			}
		}
		return new double[]{0, 0.8 * usual + 0.2 * shadow};
	}

	/** Whether a worn shield stops dragonfire best: the anti-dragon shield and what it's made into. */
	private static boolean dragonShield(Set<String> names)
	{
		return names.contains("Anti-dragon shield") || names.contains("Dragonfire shield") || names.contains("Dragonfire ward")
			|| names.contains("Anti-dragon shield (nz)");
	}

	/** The max hit of a dragon boss's breath with this protection: with a dragonfire shield, a wyvern shield, only prayer, or nothing. */
	private static int breath(Set<String> names, Protect protect, int shield, int wyvern, int prayer, int open)
	{
		return dragonShield(names) ? shield : names.contains("Ancient wyvern shield") ? wyvern : protect.blocks("magic") ? prayer : open;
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
	static double attackDps(Loadout l, Set<String> names, PlayerSetup p, Monster m, Target t, Monster.Attack a,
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
	static long defenceRoll(Loadout l, PlayerSetup p, Monster.Attack a)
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
	 * always hits), its max hit or hits, the raid level and its attack speed.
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
		if (m == t.base && t.toaInvocation > 0)
		{
			atkRoll = atkRoll * (250 + t.toaInvocation) / 250;
		}
		double acc = defRoll < 0 ? 1 : DpsCalc.normalAccuracy(atkRoll, defRoll);
		int speed = m.spd > 0 ? m.spd : 4;
		if (m.id == 13668 && t.phase("Enraged"))
		{
			speed = 4; // enraged Araxxor attacks every 4 ticks
		}
		if (m.n.equals("Basilisk Knight") && !l.style.type.melee())
		{
			// from a distance it attacks as often as you do, but never faster than this
			speed = Math.max(speed, l.weapon().stats.sp - (l.style.stance == CombatStyle.Stance.RAPID ? 1 : 0));
		}
		double total = 0;
		if (a.c != null)
		{
			double landed = 1;
			for (int max : a.c)
			{
				landed *= acc; // each hit of a combo needs the ones before it to land
				total += hit(l, names, m, t, a, landed, 0, max, through, notes);
			}
		}
		else
		{
			int pct = m == t.base ? t.toaDamagePct : 100;
			total = Math.max(1, a.x) * hit(l, names, m, t, a, acc, a.n * pct / 100, a.m * pct / 100, through, notes);
			if (m.n.equals("Dusk") && "ranged".equals(a.p))
			{
				// his first orb always does 60% of his max hit when it lands, and the second rolls its damage twice over
				total = hit(l, names, m, t, a, acc, a.m * 3 / 5, a.m * 3 / 5, through, notes) + hit(l, names, m, t, a, acc, 0, a.m, through, notes) / 2;
			}
		}
		return total / (speed * SECONDS_PER_TICK);
	}

	/** The average damage of one hit, after damage-reducing gear (Elysian, Justiciar, Rondache) and prayer. */
	private static double hit(Loadout l, Set<String> names, Monster m, Target t, Monster.Attack a, double acc, int least, int max,
		double through, List<String> notes)
	{
		if (TROLL_THROWERS.contains(m.n) && names.contains("Neitiznot shield"))
		{
			max = Math.min(max, 2);
			note(notes, "Neitiznot shield: troll rocks hit at most 2");
		}

		HitDist dist = HitDist.linear(acc, Math.min(least, max), max);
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
		return taken * dist.expected();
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
