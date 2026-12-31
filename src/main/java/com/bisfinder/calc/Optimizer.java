package com.bisfinder.calc;

import com.bisfinder.calc.CombatStyle.Type;
import com.bisfinder.data.Equip;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Searches the player's gear for the best loadout in one combat style, under the chosen {@link Goal}.
 *
 * <p>Every weapon gets a quick greedy setup; the most promising ones are then refined: starting from the greedy
 * pick (and from every gear set the player owns in full, since set effects need several pieces at once), it swaps
 * one slot at a time, and pairs of slots for effect items, while the score improves.
 *
 * <p>With the spec planner on, each result also gets a {@link SpecPlanner} recommendation. For Max DPS the setup
 * and spec plan are picked together: the setups that are best once the likely specs have landed are tried too, and
 * the one with the fastest average kill (misses included) is kept.
 */
public final class Optimizer
{
	/** A combat style family: one result tab each. */
	public enum Group
	{
		MELEE("Melee"), RANGED("Ranged"), MAGIC("Magic");

		public final String label;

		Group(String label)
		{
			this.label = label;
		}

		/** Whether an attack style of this type belongs to this group. */
		boolean matches(Type t)
		{
			switch (this)
			{
				case MELEE:
					return t.melee();
				case RANGED:
					return t == Type.RANGED;
				default:
					return t == Type.MAGIC;
			}
		}
	}

	/** What "best" means. */
	public enum Goal
	{
		MAX_DPS("Max DPS (fastest kill)"),
		BALANCED("Balanced (least damage per kill)"),
		MAX_DEFENCE("Max defence (least damage per second)");

		private final String label;

		Goal(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	/** A special attack weapon the player owns, swapped into the main setup (its armour stays on). */
	public static final class SpecOption
	{
		public final Gear weapon;
		public final int cost;
		public final DpsCalc.Eval eval;
		/** The main loadout with this weapon swapped in, in its best attack style for the spec. */
		final Loadout loadout;

		/** The attack style to spec with. */
		public CombatStyle style()
		{
			return loadout.style;
		}

		/** The ammo the spec fires (from the ammo slot), or null when it fires none. */
		public Gear ammo()
		{
			return firesAmmo(weapon) ? loadout.get(Slots.AMMO) : null;
		}

		/** The darts loaded in it when it's a blowpipe, or null. */
		public Gear dart()
		{
			return loadout.loadedDart();
		}

		SpecOption(Gear weapon, int cost, DpsCalc.Eval eval, Loadout loadout)
		{
			this.weapon = weapon;
			this.cost = cost;
			this.eval = eval;
			this.loadout = loadout;
		}

		/** Expected damage from the specs that fit in a full (100%) special attack bar. */
		public double perFullBar()
		{
			return eval.expected * (100 / cost);
		}
	}

	/** What other gear with the same weapon would change: per kill, compared with the setup shown. */
	public static final class Trade
	{
		/** Seconds the kill takes longer (negative: faster). */
		public final double seconds;
		/** Damage taken more (negative: less). */
		public final double damage;

		Trade(double seconds, double damage)
		{
			this.seconds = seconds;
			this.damage = damage;
		}
	}

	/** The best setup for one combat style, with everything the results tab shows about it. */
	public static final class Result
	{
		public final Group group;
		public final Loadout loadout;
		/** DPS, accuracy, max hit and notes at the monster's (possibly reduced) Defence, without specs. */
		public final DpsCalc.Eval eval;
		/** Spec weapons the player owns for this style, strongest per full bar first. */
		public final List<SpecOption> specs;
		/** Average time to kill without specs (the wiki calculator's method). */
		public final double ttkSeconds;
		/** Damage taken from the monster's regular attacks. */
		public DefenceCalc.Incoming incoming;
		/** How best to spend the special attack bar, or null if you own no spec weapon for this style. */
		public SpecPlanner.Recommendation specPlan;
		/** True when this setup was picked for its spec plan rather than for the highest DPS at full Defence. */
		public boolean pickedForSpecs;
		/** When a Lightbearer is worn for its faster special energy: the seconds that saves on an average kill, else 0. */
		public double lightbearerSaves;
		/** The ring the Lightbearer takes the place of (null if there was none). */
		public Gear lightbearerReplaces;
		/** In the Fortis Colosseum: the ammo worn for a ranged switch, and the weapon that fires it (null if none). */
		public Gear switchAmmo;
		public Gear switchAmmoFor;
		/** The same weapon with gear for the other goal (tankier for Max DPS, else faster), or null if it's no trade. */
		public Trade trade;
		/** A prayer item (blessing) put in the free ammo slot because prayers are on, or null. */
		public Gear prayerAmmo;
		/** The weapon to swap to for another style (e.g. a bow for the Abyssal Sire's tentacles), or null. */
		public WeaponSwitch weaponSwitch;

		/** Everything worn, slot by slot ({@link Slots} order, nulls for empty slots). */
		public Gear[] worn()
		{
			Gear[] out = new Gear[Slots.COUNT];
			for (int slot = 0; slot < Slots.COUNT; slot++)
			{
				out[slot] = loadout.get(slot);
			}
			return out;
		}

		/**
		 * What to carry besides the worn gear: the recommended spec weapons and the switch weapon, each with the ammo it
		 * fires or the darts loaded in it. Anything already worn is left out.
		 */
		public List<Gear> carried()
		{
			List<Gear> out = new ArrayList<>();
			if (specPlan != null && specPlan.best != null)
			{
				for (SpecOption o : specPlan.best.specs)
				{
					carry(out, o.weapon);
					carry(out, o.ammo());
					carry(out, o.dart());
				}
			}
			if (weaponSwitch != null)
			{
				carry(out, weaponSwitch.weapon);
				carry(out, weaponSwitch.ammo);
				carry(out, weaponSwitch.dart);
			}
			return out;
		}

		/** Adds an item to carry unless there is none, it's already worn (or loaded in the main weapon), or it's listed. */
		private void carry(List<Gear> list, Gear g)
		{
			if (g == null || (loadout.loadedDart() != null && loadout.loadedDart().displayId == g.displayId))
			{
				return;
			}
			for (Gear w : worn())
			{
				if (w != null && w.displayId == g.displayId)
				{
					return;
				}
			}
			addOnce(list, g);
		}

		/** Every item this setup uses: worn, loaded in a blowpipe, and carried. */
		public List<Gear> allItems()
		{
			List<Gear> out = new ArrayList<>();
			for (Gear g : worn())
			{
				if (g != null)
				{
					addOnce(out, g);
				}
			}
			if (loadout.loadedDart() != null)
			{
				addOnce(out, loadout.loadedDart());
			}
			for (Gear g : carried())
			{
				addOnce(out, g);
			}
			return out;
		}

		/** Adds an item unless the list already has one with the same id. */
		private static void addOnce(List<Gear> list, Gear g)
		{
			for (Gear o : list)
			{
				if (o.displayId == g.displayId)
				{
					return;
				}
			}
			list.add(g);
		}

		Result(Group group, Loadout loadout, DpsCalc.Eval eval, List<SpecOption> specs, double ttkSeconds)
		{
			this.group = group;
			this.loadout = loadout;
			this.eval = eval;
			this.specs = specs;
			this.ttkSeconds = ttkSeconds;
		}
	}

	/** A weapon to swap to mid-fight for another combat style, keeping the main setup's armour on. */
	public static final class WeaponSwitch
	{
		public final Group group;
		public final Gear weapon;
		/** Ammo it fires (worn in the ammo slot), or null. */
		public final Gear ammo;
		/** Darts loaded in it when it's a blowpipe, or null. */
		public final Gear dart;
		public final CombatStyle style;
		/** Spell it casts (autocast), or null. */
		public final Spell spell;
		/** Its DPS in the main setup's armour. */
		public final DpsCalc.Eval eval;

		WeaponSwitch(Group group, Gear weapon, Gear ammo, Gear dart, CombatStyle style, Spell spell, DpsCalc.Eval eval)
		{
			this.group = group;
			this.weapon = weapon;
			this.ammo = ammo;
			this.dart = dart;
			this.style = style;
			this.spell = spell;
			this.eval = eval;
		}
	}

	/** Gear sets whose effect needs several pieces worn together. Each row: one slot's acceptable names. */
	private static final String[][][] SETS = {
		{{"Void melee helm", "Void melee helm (or)"}, {"Void knight top", "Void knight top (or)", "Elite void top", "Elite void top (or)"},
			{"Void knight robe", "Void knight robe (or)", "Elite void robe", "Elite void robe (or)"}, {"Void knight gloves"}},
		{{"Void ranger helm", "Void ranger helm (or)"}, {"Elite void top", "Elite void top (or)", "Void knight top", "Void knight top (or)"},
			{"Elite void robe", "Elite void robe (or)", "Void knight robe", "Void knight robe (or)"}, {"Void knight gloves"}},
		{{"Void mage helm", "Void mage helm (or)"}, {"Elite void top", "Elite void top (or)", "Void knight top", "Void knight top (or)"},
			{"Elite void robe", "Elite void robe (or)", "Void knight robe", "Void knight robe (or)"}, {"Void knight gloves"}},
		{{"Obsidian helmet"}, {"Obsidian platebody"}, {"Obsidian platelegs"}},
		{{"Blood Moon helm"}, {"Blood Moon chestplate"}, {"Blood Moon tassets"}},
		{{"Crystal helm"}, {"Crystal body"}, {"Crystal legs"}},
		{{"Inquisitor's great helm"}, {"Inquisitor's hauberk"}, {"Inquisitor's plateskirt"}},
		{{"Verac's helm"}, {"Verac's brassard"}, {"Verac's plateskirt"}},
		{{"Karil's coif"}, {"Karil's leathertop"}, {"Karil's leatherskirt"}, {"Amulet of the Damned"}},
		{{"Ahrim's hood"}, {"Ahrim's robetop"}, {"Ahrim's robeskirt"}, {"Amulet of the Damned"}},
	};

	/** Name fragments of items with effects that raw stats don't show; never pruned. */
	private static final String[] SPECIAL = {
		"Slayer helmet", "Black mask", "V's helm", "Salve amulet", "Void", "Crystal ", "Obsidian", "Inquisitor's",
		"Blood Moon", "Verac's", "Karil's", "Ahrim's", "Amulet of the Damned", "Berserker necklace", "Amulet of ",
		"Elemental amulet", "Tome of", "Chaos gauntlets", "Confliction gauntlets", "Brimstone ring", "Dizana's",
		"Efaritay's aid", "Virtus", "Justiciar", "Elysian", "Rondache", "Saradomin cape", "Guthix cape", "Zamorak cape",
		"Saradomin max cape", "Guthix max cape", "Zamorak max cape",
		"Amulet of avarice", "Crystal blessing", "Gadderhammer", "Aranea boots",
	};

	/**
	 * Ranged weapons that use nothing up: no arrows, bolts or darts, they run on charges or nothing at all (names as
	 * prefixes, so every variant counts). Blowpipes, thrown weapons, chinchompas and salamanders use items up.
	 */
	private static final String[] FREE_RANGED = {"Bow of Faerdhinen", "Crystal bow", "Corrupted bow", "Craw's bow",
		"Webweaver bow", "Starter bow"};

	/** NPC ids in the Fortis Colosseum: the waves' monsters and Sol Heredit. */
	private static final int COLOSSEUM_FIRST = 12810;
	private static final int COLOSSEUM_LAST = 12821;
	/** A trade is shown when tankier gear takes this much less damage per kill (and share of it), or faster gear saves this. */
	private static final double TRADE_DAMAGE = 3;
	private static final double TRADE_SHARE = 0.1;
	private static final double TRADE_SECONDS = 1;
	private static final int SARACHNIS_ID = 8713;
	/**
	 * Share of melee attacks left without Aranea boots at Sarachnis: every 4 attacks (4 ticks each) she webs you for 6 ticks
	 * and walks off (OSRS Wiki). Counting the web as an attack, that's 6 ticks in every 24 or so.
	 */
	private static final double WEBBED = 0.75;

	/** How many of the best greedy weapons get the full slot-by-slot search. */
	private static final int WEAPONS_TO_REFINE = 12;
	/** Most passes over all slots in {@link #descend}; it usually settles in two. */
	private static final int MAX_PASSES = 4;

	private final PlayerSetup p;
	private final Target t;
	private final Map<Integer, List<Gear>> bySlot = new HashMap<>();
	/** Slots the player fixed to a specific item (e.g. prayer gear); the rest is optimized around them. */
	private final Map<Integer, Gear> locks = new HashMap<>();
	/** Ammo the player fixed: used by every weapon that can fire it; other weapons keep their best ammo. */
	private Gear ammoLock;
	/** Ammo choice "Free/Charged ammo": ranged only uses weapons that use nothing up (see {@link #FREE_RANGED}). */
	private boolean freeAmmoOnly;
	/** "Wear it on every style": the fixed ammo also fills the ammo slot for weapons that fire nothing from it. */
	private boolean ammoEverywhere;
	/** Style to find a weapon switch for (null: none). */
	private Group switchGroup;
	/** Darts loaded in a blowpipe: the best owned, or the ones the player fixed. */
	private Gear bestDart;
	private Goal goal = Goal.MAX_DPS;
	private DefenceCalc.Protect protect = DefenceCalc.Protect.AUTO;
	/** Max defence must keep at least this fraction of the best possible DPS. */
	private double minDpsFraction = 0.75;
	/** Ammo choice "Free/Charged ammo": only weapons like the Bowfa that use no ammo are used for ranged. */
	public void setFreeAmmoOnly(boolean on)
	{
		this.freeAmmoOnly = on;
	}

	/** Also find the best weapon of this style to swap to in the main setup's armour (null: no switch). */
	public void setWeaponSwitch(Group group)
	{
		this.switchGroup = group;
	}

	/** "Wear it on every style": keep the fixed ammo in the ammo slot even when the weapon doesn't fire it. */
	public void setAmmoEverywhere(boolean on)
	{
		this.ammoEverywhere = on;
	}

	/**
	 * The fixed ammo (as owned) to wear with a weapon that fires nothing from the ammo slot, when it's set to be worn on
	 * every style; else null.
	 */
	private Gear ammoWornAnyway(Gear weapon)
	{
		if (!ammoEverywhere || ammoLock == null || (weapon != null && weapon.stats.am != null && weapon.stats.am.length > 0))
		{
			return null;
		}
		// the fixed ammo comes from the panel's item list, so match it by id
		for (Gear a : bySlot.getOrDefault(Slots.AMMO, new ArrayList<>()))
		{
			if (a.displayId == ammoLock.displayId)
			{
				return a;
			}
		}
		return ammoLock;
	}

	/** Whether this slot is fixed for this loadout: a locked slot, or the ammo slot holding ammo worn on every style. */
	private boolean fixed(Loadout l, int slot)
	{
		return locked(slot) || (slot == Slots.AMMO && ammoWornAnyway(l.weapon()) != null);
	}

	/** Whether this ranged weapon is allowed under the current ammo choice. */
	private boolean ammoChoiceAllows(Gear weapon, Group group)
	{
		if (!freeAmmoOnly || group != Group.RANGED)
		{
			return true;
		}
		for (String name : FREE_RANGED)
		{
			if (weapon.name().startsWith(name))
			{
				return true;
			}
		}
		return false;
	}

	/** Whether results get a spec recommendation (and, for Max DPS, a setup picked around it). */
	private boolean specPlanner = true;
	/** The most specs per kill, counting the defence reduction specs entered in the panel. */
	private int maxSpecs = SpecPlanner.MAX_SPECS;
	/** Special energy (%) at the start of the kill, before any defence reduction specs entered in the panel. */
	private int startEnergy = 100;
	/** A Lightbearer has to save at least this many seconds to take the ring slot. */
	private static final double LIGHTBEARER_SAVING = 0.5;
	/** Set while optimizing for Max defence: the DPS floor for the current style. */
	private double dpsFloor;

	/** What to optimize for, and which protection prayer you'll use. */
	public void setGoal(Goal goal, DefenceCalc.Protect protect)
	{
		this.goal = goal;
		this.protect = protect;
	}

	/** Whether results include a special attack recommendation. */
	public void setSpecPlanner(boolean on)
	{
		this.specPlanner = on;
	}

	/** The most special attacks per kill, counting the defence reduction specs already entered. */
	public void setMaxSpecs(int max)
	{
		this.maxSpecs = max;
	}

	/** Special energy (%) you have when the kill starts (0-100). */
	public void setStartEnergy(int energy)
	{
		this.startEnergy = Math.max(0, Math.min(100, energy));
	}

	/** For Max defence: the share of your best DPS (0-1) a tank setup must still deal. */
	public void setMinDpsFraction(double fraction)
	{
		this.minDpsFraction = Math.max(0, Math.min(1, fraction));
	}

	/** A search over the player's owned gear for one target and set of boosts. */
	public Optimizer(List<Gear> owned, PlayerSetup p, Target t)
	{
		this.p = p;
		this.t = t;
		for (Gear g : owned)
		{
			if (g.slot >= 0)
			{
				bySlot.computeIfAbsent(g.slot, k -> new ArrayList<>()).add(g);
			}
			if (g.slot == Slots.WEAPON && g.name().endsWith(" dart") && (bestDart == null
				|| g.stats.rangedStr() > bestDart.stats.rangedStr()))
			{
				bestDart = g;
			}
		}
	}

	/** The same search (owned gear, locks, goal) against another target: used for the Defence a spec leaves. */
	private Optimizer(Optimizer src, Target t)
	{
		this.p = src.p;
		this.t = t;
		bySlot.putAll(src.bySlot);
		locks.putAll(src.locks);
		ammoLock = src.ammoLock;
		freeAmmoOnly = src.freeAmmoOnly;
		ammoEverywhere = src.ammoEverywhere;
		bestDart = src.bestDart;
		goal = src.goal;
		protect = src.protect;
		minDpsFraction = src.minDpsFraction;
		specPlanner = false;
	}

	/**
	 * Forces a slot to always hold this item. Ammo is the exception: it's only used by weapons that can fire it.
	 * {@link Slots#DARTS} picks the darts a blowpipe uses.
	 */
	public void lock(int slot, Gear g)
	{
		if (slot == Slots.AMMO)
		{
			ammoLock = g;
		}
		else if (slot == Slots.DARTS)
		{
			bestDart = g;
		}
		else
		{
			locks.put(slot, g);
		}
	}

	/** Whether the player fixed this slot to an item. */
	private boolean locked(int slot)
	{
		return locks.containsKey(slot);
	}

	/** Whether an item has an effect beyond its stats (see {@link #SPECIAL}), so it's always worth trying. */
	private static boolean isSpecial(Gear g)
	{
		String n = g.name();
		for (String s : SPECIAL)
		{
			if (n.contains(s))
			{
				return true;
			}
		}
		return false;
	}

	/** The bonuses that matter for this goal: offensive ones, plus the five defences unless the goal is Max DPS. */
	private int[] relevant(Gear g, Group group)
	{
		if (goal != Goal.MAX_DPS)
		{
			int[] off = offensive(g, group);
			int[] out = Arrays.copyOf(off, off.length + 5);
			for (int i = 0; i < 5; i++)
			{
				out[off.length + i] = g.stats.defence(i);
			}
			return out;
		}
		return offensive(g, group);
	}

	/** The attack and strength bonuses this combat style uses. */
	private static int[] offensive(Gear g, Group group)
	{
		switch (group)
		{
			case MELEE:
				return new int[]{g.stats.stab(), g.stats.slash(), g.stats.crush(), g.stats.str()};
			case RANGED:
				return new int[]{g.stats.ranged(), g.stats.rangedStr()};
			default:
				return new int[]{g.stats.magic(), g.stats.magicDmg()};
		}
	}

	/** Items worth trying in a slot: anything with useful stats or effects, minus items strictly worse than another. */
	private List<Gear> candidates(int slot, Group group)
	{
		if (locked(slot))
		{
			List<Gear> only = new ArrayList<>();
			only.add(locks.get(slot));
			return only;
		}
		List<Gear> all = bySlot.getOrDefault(slot, new ArrayList<>());
		List<Gear> useful = new ArrayList<>();
		for (Gear g : all)
		{
			int sum = 0;
			for (int v : relevant(g, group))
			{
				sum += Math.max(0, v);
			}
			if (sum > 0 || isSpecial(g))
			{
				useful.add(g);
			}
		}
		List<Gear> out = new ArrayList<>();
		outer:
		for (Gear a : useful)
		{
			if (!isSpecial(a) && slot != Slots.AMMO)
			{
				int[] ra = relevant(a, group);
				for (Gear b : useful)
				{
					if (a == b)
					{
						continue;
					}
					int[] rb = relevant(b, group);
					boolean geq = true;
					boolean gt = false;
					for (int i = 0; i < ra.length; i++)
					{
						if (rb[i] < ra[i])
						{
							geq = false;
							break;
						}
						if (rb[i] > ra[i])
						{
							gt = true;
						}
					}
					boolean duplicate = !gt && useful.indexOf(b) < useful.indexOf(a);
					if (geq && (gt || duplicate))
					{
						continue outer;
					}
				}
			}
			out.add(a);
		}
		return out;
	}

	/**
	 * Ammo this weapon can fire (only the player's fixed ammo, if it can fire that), or, for weapons that need none,
	 * ammo-slot items that help anyway.
	 */
	private List<Gear> ammoFor(Gear weapon, List<Gear> ammoCandidates)
	{
		if (weapon.stats.am == null || weapon.stats.am.length == 0)
		{
			if (ammoWornAnyway(weapon) != null)
			{
				List<Gear> only = new ArrayList<>();
				only.add(ammoWornAnyway(weapon));
				return only;
			}
			// Bowfa, crystal bow, blowpipe, thrown weapons: the ammo slot's ranged bonuses don't count,
			// so only keep items that help some other way (god blessings with defence, etc.)
			List<Gear> ok = new ArrayList<>();
			for (Gear a : ammoCandidates)
			{
				if (helpsWithoutFiring(a))
				{
					ok.add(a);
				}
			}
			return ok;
		}
		List<Gear> ok = new ArrayList<>();
		for (Gear a : bySlot.getOrDefault(Slots.AMMO, new ArrayList<>()))
		{
			for (int id : weapon.stats.am)
			{
				if (id == a.stats.id || id == a.displayId)
				{
					ok.add(a);
					break;
				}
			}
		}
		if (ammoLock != null)
		{
			// the fixed ammo comes from the panel's item list, so match it by id
			for (Gear a : ok)
			{
				if (a.displayId == ammoLock.displayId)
				{
					ok.clear();
					ok.add(a);
					break;
				}
			}
		}
		return ok;
	}

	/** Whether an ammo-slot item does anything when the weapon doesn't fire it. */
	private boolean helpsWithoutFiring(Gear a)
	{
		Equip e = a.stats;
		if (e.stab() > 0 || e.slash() > 0 || e.crush() > 0 || e.str() > 0 || e.magic() > 0 || e.magicDmg() > 0)
		{
			return true;
		}
		if (goal != Goal.MAX_DPS)
		{
			for (int i = 0; i < 5; i++)
			{
				if (e.defence(i) > 0)
				{
					return true;
				}
			}
		}
		return false;
	}

	/** The weapon's attack styles that belong to this group. */
	private List<CombatStyle> styles(Gear weapon, Group group)
	{
		List<CombatStyle> out = new ArrayList<>();
		for (CombatStyle s : CombatStyle.forCategory(weapon.stats.category()))
		{
			if (group.matches(s.type))
			{
				out.add(s);
			}
		}
		return out;
	}

	/** Spells to try with this style: none for a normal style, the chosen spell or every castable one for autocast. */
	private List<Spell> spellsFor(CombatStyle style)
	{
		List<Spell> out = new ArrayList<>();
		if (!style.isAutocast())
		{
			out.add(null);
			return out;
		}
		if (forcedSpellUsable())
		{
			out.add(p.spell);
			return out;
		}
		return Spell.candidates(p.baseMagic, p.ancients, p.arceuus);
	}

	/** The player's chosen spell, if they can cast it and it works on this monster. Otherwise the best spell is used. */
	public boolean forcedSpellUsable()
	{
		Spell s = p.spell;
		if (s == null || s.level > p.baseMagic)
		{
			return false;
		}
		if ((s.book == Spell.Book.ANCIENT && !p.ancients) || (s.book == Spell.Book.ARCEUUS && !p.arceuus))
		{
			return false;
		}
		if (s.isDemonbane() && !t.has("demon"))
		{
			return false;
		}
		return s != Spell.CRUMBLE_UNDEAD || t.has("undead");
	}

	/** Whether this setup loses attacks to Sarachnis's web: melee without Aranea boots. */
	private boolean webbed(Loadout l)
	{
		return t.base.id == SARACHNIS_ID && l.style != null && l.style.type.melee() && !wears(l, ARANEA_BOOTS);
	}

	private static boolean wears(Loadout l, String boots)
	{
		return l.get(Slots.FEET) != null && l.get(Slots.FEET).name().equals(boots);
	}

	private static final String ARANEA_BOOTS = "Aranea boots";

	/** Higher is better. Loadouts that can't damage the monster score -infinity. */
	private double dps(Loadout l)
	{
		double dps = DpsCalc.evaluate(l, p, t, false, false).dps;
		if (dps <= 0)
		{
			return Double.NEGATIVE_INFINITY;
		}
		if (webbed(l))
		{
			dps *= WEBBED;
		}
		if (goal == Goal.MAX_DPS)
		{
			return dps;
		}
		double taken = DefenceCalc.evaluate(l, p, t, protect, false).dps;
		if (goal == Goal.MAX_DEFENCE)
		{
			if (dps < dpsFloor)
			{
				// below the DPS floor: heavily penalised, but still ordered so the search climbs towards it
				return -1e6 - 1e6 * (dpsFloor - dps) / Math.max(dpsFloor, 1e-9);
			}
			return -taken + 1e-4 * dps;
		}
		// damage taken per kill is proportional to damage taken per second / damage dealt per second
		return -(taken / dps) + 1e-6 * dps;
	}

	/** Picks the best attack style (and spell) for the loadout as it stands. */
	private double chooseStyle(Loadout l, List<CombatStyle> styles)
	{
		double best = Double.NEGATIVE_INFINITY;
		CombatStyle bestStyle = styles.get(0);
		Spell bestSpell = null;
		for (CombatStyle s : styles)
		{
			for (Spell sp : spellsFor(s))
			{
				l.style = s;
				l.spell = sp;
				double d = dps(l);
				if (d > best)
				{
					best = d;
					bestStyle = s;
					bestSpell = sp;
				}
			}
		}
		l.style = bestStyle;
		l.spell = bestSpell;
		return best;
	}

	/** Rough value of an item for the greedy first pick (no DPS calculation). */
	private int score(Gear g, Group group)
	{
		int[] r = offensive(g, group);
		int s = 0;
		for (int i = 0; i < r.length; i++)
		{
			// strength-type bonuses (last entry) are worth more than accuracy
			s += (i == r.length - 1 ? 3 : 1) * r[i];
		}
		if (goal != Goal.MAX_DPS)
		{
			int def = 0;
			for (int i = 0; i < 5; i++)
			{
				def += g.stats.defence(i);
			}
			s = goal == Goal.MAX_DEFENCE ? def + s / 10 : s + def / 3;
		}
		return s;
	}

	/** A quick starting setup for this weapon: the best-scoring candidate in each slot (locked slots kept). */
	private Loadout greedy(Gear weapon, Group group, Map<Integer, List<Gear>> cands)
	{
		Loadout l = new Loadout();
		l.set(Slots.WEAPON, weapon);
		l.dart = bestDart;
		for (int slot : Slots.NON_WEAPON)
		{
			if (slot == Slots.SHIELD && weapon.stats.twoHanded())
			{
				continue;
			}
			if (locked(slot))
			{
				l.set(slot, locks.get(slot));
				continue;
			}
			if (slot == Slots.AMMO && ammoWornAnyway(weapon) != null)
			{
				l.set(slot, ammoWornAnyway(weapon));
				continue;
			}
			Gear best = null;
			int bestScore = 0;
			for (Gear g : cands.get(slot))
			{
				int s = score(g, group);
				if (s > bestScore || (best == null && slot == Slots.AMMO && weapon.stats.am != null && weapon.stats.am.length > 0))
				{
					bestScore = s;
					best = g;
				}
			}
			l.set(slot, best);
		}
		return l;
	}

	/** Extra starting setups: the base setup with each gear set the player owns in full put on. */
	private List<Loadout> seeds(Loadout base, Gear weapon)
	{
		List<Loadout> out = new ArrayList<>();
		for (String[][] set : SETS)
		{
			Loadout l = base.copy();
			boolean complete = true;
			for (String[] piece : set)
			{
				Gear found = findOwned(piece, weapon);
				if (found == null || (locked(found.slot) && locks.get(found.slot).stats.id != found.stats.id))
				{
					complete = false;
					break;
				}
				l.set(found.slot, found);
			}
			if (complete)
			{
				out.add(l);
			}
		}
		return out;
	}

	/** The first owned item with one of these names that can be worn with this weapon, or null. */
	private Gear findOwned(String[] names, Gear weapon)
	{
		for (String n : names)
		{
			for (List<Gear> list : bySlot.values())
			{
				for (Gear g : list)
				{
					if (g.name().equals(n) && !(g.slot == Slots.SHIELD && weapon.stats.twoHanded()))
					{
						return g;
					}
				}
			}
		}
		return null;
	}

	/**
	 * Tries putting each effect item (salve, slayer helm, ...) in while also changing one other slot,
	 * since effects that replace each other only pay off when both slots change together.
	 */
	private double pairSwaps(Loadout l, Map<Integer, List<Gear>> cands, double current)
	{
		boolean twoHanded = l.weapon().stats.twoHanded();
		boolean improved = true;
		for (int round = 0; round < 2 && improved; round++)
		{
			improved = false;
			for (int a : Slots.NON_WEAPON)
			{
				if ((a == Slots.SHIELD && twoHanded) || fixed(l, a))
				{
					continue;
				}
				for (Gear special : cands.get(a))
				{
					if (!isSpecial(special) || special == l.get(a))
					{
						continue;
					}
					for (int b : Slots.NON_WEAPON)
					{
						if (b == a || (b == Slots.SHIELD && twoHanded) || fixed(l, b))
						{
							continue;
						}
						Gear keepA = l.get(a);
						Gear keepB = l.get(b);
						List<Gear> options = new ArrayList<>(cands.get(b));
						options.add(null);
						Gear bestB = null;
						boolean found = false;
						l.set(a, special);
						for (Gear g : options)
						{
							l.set(b, g);
							double d = dps(l);
							if (d > current + 1e-9)
							{
								current = d;
								bestB = g;
								found = true;
							}
						}
						if (found)
						{
							l.set(b, bestB);
							improved = true;
						}
						else
						{
							l.set(a, keepA);
							l.set(b, keepB);
						}
					}
				}
			}
		}
		return current;
	}

	/**
	 * Swaps one slot at a time to whichever candidate scores best, repeating while anything improves. With Max DPS, an
	 * item with exactly the same DPS still wins if you take less damage with it (then: more prayer bonus).
	 */
	private double descend(Loadout l, Map<Integer, List<Gear>> cands, double current)
	{
		boolean twoHanded = l.weapon().stats.twoHanded();
		for (int pass = 0; pass < MAX_PASSES; pass++)
		{
			boolean improved = false;
			for (int slot : Slots.NON_WEAPON)
			{
				if ((slot == Slots.SHIELD && twoHanded) || fixed(l, slot))
				{
					continue;
				}
				Gear keep = l.get(slot);
				// tie-break values of the item kept, worked out only when a tie comes up
				double[] keepTie = null;
				List<Gear> options = new ArrayList<>(cands.get(slot));
				options.add(null);
				for (Gear g : options)
				{
					if (g == keep)
					{
						continue;
					}
					l.set(slot, g);
					double d = dps(l);
					if (d > current + 1e-9)
					{
						current = d;
						keep = g;
						keepTie = null;
						improved = true;
					}
					else if (goal == Goal.MAX_DPS && d > current - 1e-9)
					{
						double[] tie = tieScore(l);
						if (keepTie == null)
						{
							l.set(slot, keep);
							keepTie = tieScore(l);
							l.set(slot, g);
						}
						if (betterTie(tie, keepTie))
						{
							keep = g;
							keepTie = tie;
							improved = true;
						}
					}
				}
				l.set(slot, keep);
			}
			if (!improved)
			{
				break;
			}
		}
		return current;
	}

	/**
	 * The best setup for one combat style under the current goal, or null if the style can't be used. With a weapon
	 * switch set, it also says what to swap to for that style.
	 */
	public Result best(Group group)
	{
		Result result = planned(group);
		if (result == null)
		{
			return null;
		}
		if (switchGroup != null && switchGroup != group)
		{
			WeaponSwitch sw = bestSwitch(result.loadout, switchGroup);
			if (sw != null)
			{
				result = withSwitchAmmo(group, result, sw);
				result.weaponSwitch = sw;
			}
		}
		else if (switchGroup == null && t.base.id >= COLOSSEUM_FIRST && t.base.id <= COLOSSEUM_LAST && group != Group.RANGED
			&& !fixed(result.loadout, Slots.AMMO))
		{
			// every Colosseum run needs a ranged switch, so its arrows beat a blessing in the ammo slot
			WeaponSwitch sw = bestSwitch(result.loadout, Group.RANGED);
			if (sw != null && sw.ammo != null && !firesAmmo(result.loadout.weapon()))
			{
				result = withSwitchAmmo(group, result, sw);
				result.prayerAmmo = null;
				result.switchAmmo = sw.ammo;
				result.switchAmmoFor = sw.weapon;
			}
		}
		result.trade = trade(group, result);
		return result;
	}

	/** The setup with the switch's ammo in the ammo slot, when the main weapon leaves it free: the numbers are redone. */
	private Result withSwitchAmmo(Group group, Result result, WeaponSwitch sw)
	{
		if (sw.ammo == null || firesAmmo(result.loadout.weapon()) || result.loadout.get(Slots.AMMO) == sw.ammo)
		{
			return result;
		}
		Loadout l = result.loadout.copy();
		l.set(Slots.AMMO, sw.ammo);
		Result withAmmo = result(group, l);
		withAmmo.pickedForSpecs = result.pickedForSpecs;
		withAmmo.lightbearerSaves = result.lightbearerSaves;
		withAmmo.lightbearerReplaces = result.lightbearerReplaces;
		if (specPlanner)
		{
			withAmmo.specPlan = SpecPlanner.recommend(l, p, t, withAmmo.specs, specEnergy(), specsLeft());
		}
		return withAmmo;
	}

	/**
	 * What gear for the other goal would change with this weapon: tankier (Balanced) gear for Max DPS, the fastest for the
	 * other goals. Null when the damage isn't modelled or the difference is too small to matter.
	 */
	private Trade trade(Group group, Result result)
	{
		if (result.incoming == null || !result.incoming.modelled)
		{
			return null;
		}
		Optimizer other = new Optimizer(this, t);
		other.goal = goal == Goal.MAX_DPS ? Goal.BALANCED : Goal.MAX_DPS;
		other.locks.put(Slots.WEAPON, result.loadout.weapon());
		Result r = other.search(group);
		if (r == null)
		{
			return null;
		}
		double seconds = r.ttkSeconds - result.ttkSeconds;
		double mine = result.incoming.dps * result.ttkSeconds;
		double damage = r.incoming.dps * r.ttkSeconds - mine;
		boolean worth = goal == Goal.MAX_DPS ? damage <= -Math.max(TRADE_DAMAGE, mine * TRADE_SHARE) : seconds <= -TRADE_SECONDS;
		return worth ? new Trade(seconds, damage) : null;
	}

	/** Whether a weapon fires something from the ammo slot. */
	private static boolean firesAmmo(Gear weapon)
	{
		return weapon != null && weapon.stats.am != null && weapon.stats.am.length > 0;
	}

	/** A blowpipe with no darts to load can't be used. */
	private boolean missingDarts(Gear weapon)
	{
		return weapon.name().contains("blowpipe") && bestDart == null;
	}

	/** Special energy (%) left for the planner after the defence reductions entered in the panel. */
	private int specEnergy()
	{
		return Math.max(0, startEnergy - t.reductions().energyUsed());
	}

	/** Specs the planner may still use after the defence reductions entered in the panel. */
	private int specsLeft()
	{
		return maxSpecs - t.reductions().specsUsed();
	}

	/**
	 * The best weapon of another style to swap to while wearing this setup's armour: weapon (and a shield slot freed
	 * for two-handers), its best ammo if it fires any, and the attack style or spell with the most DPS. Null if none.
	 */
	private WeaponSwitch bestSwitch(Loadout main, Group group)
	{
		WeaponSwitch best = null;
		for (Gear w : bySlot.getOrDefault(Slots.WEAPON, new ArrayList<>()))
		{
			List<CombatStyle> styles = styles(w, group);
			if (styles.isEmpty() || w.stats.category().isEmpty() || !ammoChoiceAllows(w, group) || missingDarts(w))
			{
				continue;
			}
			Loadout l = main.copy();
			l.set(Slots.WEAPON, w);
			if (w.stats.twoHanded())
			{
				l.set(Slots.SHIELD, null);
			}
			List<Gear> ammoOptions = new ArrayList<>();
			boolean firesAmmo = firesAmmo(w);
			if (firesAmmo)
			{
				ammoOptions.addAll(ammoFor(w, new ArrayList<>()));
				if (ammoEverywhere && ammoLock != null)
				{
					// "Wear it on every style" keeps that ammo on, so the switch has to be able to fire it
					ammoOptions.removeIf(a -> a.displayId != ammoLock.displayId);
				}
				if (ammoOptions.isEmpty())
				{
					continue;
				}
			}
			else
			{
				ammoOptions.add(main.get(Slots.AMMO));
			}
			for (Gear ammo : ammoOptions)
			{
				l.set(Slots.AMMO, ammo);
				for (CombatStyle s : styles)
				{
					for (Spell sp : spellsFor(s))
					{
						l.style = s;
						l.spell = sp;
						DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, false, false);
						if (e.dps > 0 && (best == null || e.dps > best.eval.dps + 1e-9))
						{
							best = new WeaponSwitch(group, w, firesAmmo ? ammo : null, l.loadedDart(), s, sp, e);
						}
					}
				}
			}
		}
		return best;
	}

	/** {@link #best} without the weapon switch: the searched setup, with its spec plan. */
	private Result planned(Group group)
	{
		Result result = search(group);
		if (result == null || !specPlanner)
		{
			return result;
		}
		int energy = specEnergy();
		int specsLeft = specsLeft();
		result.specPlan = SpecPlanner.recommend(result.loadout, p, t, result.specs, energy, specsLeft);
		if (goal != Goal.MAX_DPS || result.specPlan == null)
		{
			return result;
		}
		// One setup for the whole kill: also try the setups that are best once the likely specs have landed, and keep
		// whichever gives the fastest average kill with its own best spec plan (misses included).
		Result best = result;
		List<Result> all = new ArrayList<>();
		all.add(result);
		Set<String> tried = new HashSet<>();
		tried.add(gearKey(result.loadout));
		for (Target.Reductions r : result.specPlan.outcomes)
		{
			Result after = new Optimizer(this, t.withReductions(r)).search(group);
			if (after == null || !tried.add(gearKey(after.loadout)))
			{
				continue;
			}
			Result candidate = result(group, after.loadout);
			candidate.prayerAmmo = after.prayerAmmo;
			candidate.specPlan = SpecPlanner.recommend(candidate.loadout, p, t, candidate.specs, energy, specsLeft);
			all.add(candidate);
			if (candidate.specPlan != null && candidate.specPlan.ttk() < best.specPlan.ttk() - 1e-9)
			{
				candidate.pickedForSpecs = true;
				best = candidate;
			}
		}
		return withLightbearer(group, best, all);
	}

	/**
	 * The fastest of these setups with a Lightbearer in the ring slot, if you own one and its faster special energy beats
	 * the ring it replaces; otherwise {@code best}. The rest of the gear stays as it is.
	 */
	private Result withLightbearer(Group group, Result best, List<Result> setups)
	{
		Gear lightbearer = bySlot.getOrDefault(Slots.RING, new ArrayList<>()).stream()
			.filter(g -> g.name().equals(SpecPlanner.LIGHTBEARER)).findFirst().orElse(null);
		if (lightbearer == null || locked(Slots.RING) || best.loadout.get(Slots.RING) == lightbearer)
		{
			return best;
		}
		Result fastest = null;
		for (Result r : setups)
		{
			Loadout l = r.loadout.copy();
			l.set(Slots.RING, lightbearer);
			Result with = result(group, l);
			with.prayerAmmo = r.prayerAmmo;
			with.specPlan = SpecPlanner.recommend(l, p, t, with.specs, specEnergy(), specsLeft());
			if (with.specPlan != null && (fastest == null || with.specPlan.ttk() < fastest.specPlan.ttk()))
			{
				fastest = with;
			}
		}
		double saves = fastest == null ? 0 : best.specPlan.ttk() - fastest.specPlan.ttk();
		if (saves < LIGHTBEARER_SAVING)
		{
			return best;
		}
		fastest.pickedForSpecs = true;
		fastest.lightbearerSaves = saves;
		fastest.lightbearerReplaces = best.loadout.get(Slots.RING);
		return fastest;
	}

	/** Tie-break values for setups with the same DPS: damage taken per second, then prayer bonus (negated). Lower wins. */
	private double[] tieScore(Loadout l)
	{
		int prayer = 0;
		for (int slot = 0; slot < Slots.COUNT; slot++)
		{
			if (l.get(slot) != null)
			{
				prayer += l.get(slot).stats.prayer();
			}
		}
		return new double[]{DefenceCalc.evaluate(l, p, t, protect, false).dps, -prayer};
	}

	/** Whether tie-break values {@code a} beat {@code b}: less damage taken, or the same with more prayer. */
	private static boolean betterTie(double[] a, double[] b)
	{
		if (a[0] < b[0] - 1e-9)
		{
			return true;
		}
		return a[0] <= b[0] + 1e-9 && a[1] < b[1] - 1e-9;
	}

	/** Item names in every slot, plus the attack style and spell: equal keys mean the same setup. */
	private static String gearKey(Loadout l)
	{
		StringBuilder sb = new StringBuilder();
		for (int slot = 0; slot < Slots.COUNT; slot++)
		{
			Gear g = l.get(slot);
			sb.append(g == null ? "-" : g.name()).append('|');
		}
		return sb.append(l.style == null ? "" : l.style.name).append('|').append(l.spell).toString();
	}

	/** The best setup under the current goal (Max defence first finds the best DPS to set its floor). */
	private Result search(Group group)
	{
		if (goal == Goal.MAX_DEFENCE)
		{
			// you still have to kill the boss: find the best DPS first, then the tankiest setup above the floor
			goal = Goal.MAX_DPS;
			Result fastest = bestFor(group);
			goal = Goal.MAX_DEFENCE;
			if (fastest == null)
			{
				return null;
			}
			dpsFloor = fastest.eval.dps * minDpsFraction;
		}
		return bestFor(group);
	}

	/** One full search: greedy setups for every weapon, then the slot-by-slot refinement for the best few. */
	private Result bestFor(Group group)
	{
		Map<Integer, List<Gear>> common = new HashMap<>();
		for (int slot : Slots.NON_WEAPON)
		{
			common.put(slot, candidates(slot, group));
		}

		// Quick first pass: every weapon with greedy gear, keep the most promising ones.
		List<Object[]> ranked = new ArrayList<>();
		List<Gear> weapons = new ArrayList<>(bySlot.getOrDefault(Slots.WEAPON, new ArrayList<>()));
		if (locked(Slots.WEAPON))
		{
			weapons.clear();
			weapons.add(locks.get(Slots.WEAPON));
		}
		for (Gear w : weapons)
		{
			if (w.stats.twoHanded() && locked(Slots.SHIELD))
			{
				continue;
			}
			List<CombatStyle> styles = styles(w, group);
			if (styles.isEmpty() || w.stats.category().isEmpty() || !ammoChoiceAllows(w, group))
			{
				continue;
			}
			if (missingDarts(w))
			{
				continue;
			}
			Map<Integer, List<Gear>> cands = new HashMap<>(common);
			// (salamanders burn tar whichever style they use)
			if (group == Group.RANGED || firesAmmo(w))
			{
				List<Gear> ammo = ammoFor(w, common.get(Slots.AMMO));
				if (ammo.isEmpty() && firesAmmo(w))
				{
					continue;
				}
				cands.put(Slots.AMMO, ammo);
			}
			Loadout l = greedy(w, group, cands);
			double d = chooseStyle(l, styles);
			if (d > Double.NEGATIVE_INFINITY)
			{
				ranked.add(new Object[]{w, d, cands, styles});
			}
		}
		ranked.sort(Comparator.comparingDouble((Object[] o) -> -(double) o[1]));

		Loadout best = null;
		double bestDps = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < Math.min(WEAPONS_TO_REFINE, ranked.size()); i++)
		{
			Gear w = (Gear) ranked.get(i)[0];
			@SuppressWarnings("unchecked")
			Map<Integer, List<Gear>> cands = (Map<Integer, List<Gear>>) ranked.get(i)[2];
			@SuppressWarnings("unchecked")
			List<CombatStyle> styles = (List<CombatStyle>) ranked.get(i)[3];

			Loadout start = greedy(w, group, cands);
			List<Loadout> starts = new ArrayList<>();
			starts.add(start);
			starts.addAll(seeds(start, w));
			for (Loadout l : starts)
			{
				double d = chooseStyle(l, styles);
				d = descend(l, cands, d);
				d = chooseStyle(l, styles);
				d = descend(l, cands, d);
				d = pairSwaps(l, cands, d);
				d = descend(l, cands, d);
				if (d > bestDps + 1e-9
					|| (goal == Goal.MAX_DPS && best != null && d > bestDps - 1e-9 && betterTie(tieScore(l), tieScore(best))))
				{
					bestDps = Math.max(bestDps, d);
					best = l.copy();
				}
			}
		}
		if (best == null)
		{
			return null;
		}
		Gear prayerAmmo = addPrayerAmmo(best, group);
		Result result = result(group, best);
		result.prayerAmmo = prayerAmmo;
		return result;
	}

	/** Preference for the free ammo slot: any Rada's blessing with prayer first (highest tier wins), then most prayer. */
	private static int blessingRank(Gear g)
	{
		String n = g.name();
		if (n.startsWith("Rada's blessing") && g.stats.prayer() > 0)
		{
			return 1000 + Character.getNumericValue(n.charAt(n.length() - 1));
		}
		return g.stats.prayer();
	}

	/** Whether prayer is being used with this style: an overhead prayer, or an offensive prayer for the style. */
	private boolean usesPrayer(Group group)
	{
		if (protect != DefenceCalc.Protect.NONE)
		{
			return true;
		}
		switch (group)
		{
			case MELEE:
				return p.meleeAccuracyPct > 100 || p.meleeStrengthPct > 100;
			case RANGED:
				return p.rangedAccuracyPct > 100 || p.rangedStrengthPct > 100;
			default:
				return p.magicAccuracyPct > 100 || p.magicDamagePrayer > 0;
		}
	}

	/**
	 * While prayers are on, if the weapon fires nothing from the ammo slot (melee, magic, Bowfa, blowpipe, ...), wear a
	 * prayer blessing there, as long as that doesn't lower the score: the highest Rada's blessing owned (2 to 4: they add
	 * prayer and Kourend teleports; 1 adds no prayer), else the item with the most prayer. Returns it, or null.
	 */
	private Gear addPrayerAmmo(Loadout l, Group group)
	{
		Gear w = l.weapon();
		if (!usesPrayer(group) || w == null || (w.stats.am != null && w.stats.am.length > 0) || ammoWornAnyway(w) != null)
		{
			return null;
		}
		Gear best = null;
		for (Gear a : bySlot.getOrDefault(Slots.AMMO, new ArrayList<>()))
		{
			if (!a.stats.firedAmmo() && a.stats.prayer() > 0 && (best == null || blessingRank(a) > blessingRank(best)))
			{
				best = a;
			}
		}
		Gear current = l.get(Slots.AMMO);
		if (best == null)
		{
			return null;
		}
		if (current != null && blessingRank(current) >= blessingRank(best))
		{
			// already wearing the right prayer item (the search can pick it on a DPS tie): report it
			return current.stats.prayer() > 0 && !current.stats.firedAmmo() ? current : null;
		}
		double before = dps(l);
		l.set(Slots.AMMO, best);
		if (dps(l) < before - 1e-9)
		{
			l.set(Slots.AMMO, current);
			return null;
		}
		return best;
	}

	/** Stats, spec weapons and damage taken for a setup against this target. */
	private Result result(Group group, Loadout l)
	{
		DpsCalc.Eval eval = DpsCalc.evaluate(l, p, t, false, true);
		Result result = new Result(group, l, eval, specs(l, group), DpsCalc.timeToKill(l, p, t, eval));
		result.incoming = DefenceCalc.evaluate(l, p, t, protect, true);
		if (webbed(l))
		{
			eval.notes.add("Her web costs you about a quarter of your attacks (not in the DPS above). Aranea boots prevent it");
		}
		else if (t.base.id == SARACHNIS_ID && l.style.type.melee())
		{
			eval.notes.add("Aranea boots: her web can't hold you (it would cost about a quarter of your attacks)");
		}
		return result;
	}

	/** Special attack weapons the player owns, ranked by damage per full spec bar, used with this loadout. */
	private List<SpecOption> specs(Loadout base, Group group)
	{
		List<SpecOption> out = new ArrayList<>();
		for (Gear w : bySlot.getOrDefault(Slots.WEAPON, new ArrayList<>()))
		{
			String baseName = w.name().replaceAll("\\s*\\(p\\+*\\)$", "");
			Integer cost = DpsCalc.SPEC_COSTS.get(w.name());
			if (cost == null)
			{
				cost = DpsCalc.SPEC_COSTS.get(baseName);
			}
			// poisoned / cosmetic variants of a weapon only need listing once
			boolean seen = false;
			for (SpecOption o : out)
			{
				if (o.weapon.name().replaceAll("\\s*\\(p\\+*\\)$", "").equals(baseName))
				{
					seen = true;
					break;
				}
			}
			if (seen)
			{
				continue;
			}
			if (cost == null)
			{
				continue;
			}
			// these autocast staves have a spec of their own, cast like a powered staff's
			List<CombatStyle> styles = group == Group.MAGIC && DpsCalc.SPELL_SPEC_STAVES.contains(w.name())
				? CombatStyle.forCategory("Powered Staff") : styles(w, group);
			if (styles.isEmpty() || !ammoChoiceAllows(w, group) || missingDarts(w))
			{
				continue;
			}
			Loadout l = base.copy();
			l.set(Slots.WEAPON, w);
			l.spell = null;
			if (w.stats.twoHanded())
			{
				l.set(Slots.SHIELD, null);
			}
			if (w.name().equals("Dual macuahuitl") && !DpsCalc.bloodMoonSet(l))
			{
				continue; // its special attack comes from the full Blood Moon set
			}
			List<Gear> ammoOptions = new ArrayList<>();
			if (firesAmmo(w))
			{
				ammoOptions.addAll(ammoFor(w, new ArrayList<>()));
			}
			else
			{
				ammoOptions.add(base.get(Slots.AMMO));
			}
			DpsCalc.Eval best = null;
			CombatStyle bestStyle = null;
			Gear bestAmmo = null;
			for (Gear ammo : ammoOptions)
			{
				l.set(Slots.AMMO, ammo);
				for (CombatStyle s : styles)
				{
					if (s.isAutocast())
					{
						continue;
					}
					l.style = s;
					DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, true, false);
					if (best == null || e.expected > best.expected)
					{
						best = e;
						bestStyle = s;
						bestAmmo = ammo;
					}
				}
			}
			if (best != null && best.expected > 0)
			{
				l.style = bestStyle;
				l.set(Slots.AMMO, bestAmmo);
				out.add(new SpecOption(w, cost, best, l));
			}
		}
		out.sort(Comparator.comparingDouble((SpecOption s) -> -s.perFullBar()));
		return out;
	}
}
