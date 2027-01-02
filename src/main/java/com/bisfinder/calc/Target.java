package com.bisfinder.calc;

import com.bisfinder.data.Monster;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** The monster being fought, after raid scaling and defence-lowering special attacks. */
public final class Target
{
	public final Monster base;
	public final String name;
	public final int id;
	public final int size;
	/** HP to deal: all of it, or a phase's share. */
	public final int hp;
	public final int defence;
	/** Its Defence before any drains, the least it can be drained to, and how many levels it has to get back altogether. */
	final int undrained;
	final int lowestDefence;
	final int drained;
	public final int magicLevel;
	public final int magicAttack;
	/** stab, slash, crush, magic, light, standard, heavy. */
	public final int[] defBonus;
	public final int flatArmour;
	/** Flat magic damage reduction (Bork's phases). */
	public final int magicResistance;
	/** Fight phase picked by the player (wiki calculator's phase setting), or the boss's first phase. */
	public final String phase;
	public final Set<String> attrs;
	public final boolean slayerMonster;
	public final String weakness;
	public final int weaknessPct;
	/** Tombs of Amascut multiplies the defence roll by (250 + invocation) / 250. */
	public final int toaInvocation;
	/** What the raid and path level make this boss's hits do there, in % of its normal damage (100 elsewhere). */
	public final int toaDamagePct;
	/** HP left to deal before the phase (or the kill) is over: {@link #hp} unless set for an HP-by-HP kill time. */
	public final int currentHp;
	/** The monster's full HP. {@link #hp} is less than this when a phase covers only part of it. */
	public final int fullHp;
	/** HP the monster still has when this phase ends (0 when it dies). */
	public final int hpAfter;
	/** The HP at which a mechanic takes {@link #skipHp} off, highest first (empty for none). */
	private final int[] skips;
	private final int skipHp;
	private final Reductions reductions;
	private final Raid raid;
	/** No prayers work in this fight: neither offensive nor protection prayers. */
	public final boolean noPrayers;

	/**
	 * Defence-lowering specs that have landed: the ones entered in the panel (assumed to land before the fight), or an
	 * outcome the spec planner is following.
	 */
	public static final class Reductions
	{
		/** Landed Dragon warhammer specs: -30% of current Defence each. */
		public int dwh;
		/** Landed Elder maul specs: -35% of current Defence each. */
		public int elderMaul;
		/** Total damage of landed BGS specs: Defence drops by that much, then Strength, Attack and Magic once it's at 0. */
		public int bgsDamage;
		/** Landed Arclight (or Darklight) specs: -(5% of base Defence + 1) each, 10% against demons. */
		public int arclight;
		/** Emberlight specs: like Arclight, but 15% (not 10%) of base Defence against demons. */
		public int emberlight;
		/** Missed DWH / Elder maul specs on Tekton, which still lower his Defence by 5%. */
		public int tektonMisses;
		/** Hits landed by Tonalztics of Ralos specs (two each): Defence -1/8 of the Magic level per hit. */
		public int ralos;
		/** Total damage of landed Eye of Ayak specs: the Magic defence bonus drops by that much, down to 0. */
		public int ayak;
		/** Accursed sceptre spec landed: Defence and Magic -15% (doesn't stack). */
		public boolean accursed;
		/** Levels the monster has got back since (see {@link Target#regains}): the spec planner counts the time that passes. */
		double regained;

		/** An independent copy (the planner changes copies as specs land). */
		public Reductions copy()
		{
			Reductions r = new Reductions();
			r.dwh = dwh;
			r.elderMaul = elderMaul;
			r.bgsDamage = bgsDamage;
			r.arclight = arclight;
			r.emberlight = emberlight;
			r.tektonMisses = tektonMisses;
			r.accursed = accursed;
			r.ralos = ralos;
			r.ayak = ayak;
			r.regained = regained;
			return r;
		}

		/** Special energy (%) these reductions cost, as entered in the panel (a BGS drain counts as one spec). */
		public int energyUsed()
		{
			return 50 * (dwh + elderMaul + arclight + emberlight) + (bgsDamage > 0 ? 50 : 0);
		}

		/** How many specs these reductions took, as entered in the panel (a BGS drain counts as one). */
		public int specsUsed()
		{
			return dwh + elderMaul + arclight + emberlight + (bgsDamage > 0 ? 1 : 0);
		}

		/** Equal for equal reductions: used as a cache key. */
		String key()
		{
			return dwh + "/" + elderMaul + "/" + bgsDamage + "/" + arclight + "/" + emberlight + "/" + tektonMisses + "/" + accursed + "/" + ralos
				+ "/" + ayak + "/" + Math.round(regained * 120);
		}
	}

	/** Raid settings. Party max combat / hitpoints default to a maxed account. */
	public static final class Raid
	{
		public int partySize = 1;
		/** Tombs of Amascut raid level. */
		public int toaInvocation = 0;
		/** Tombs of Amascut path level (0-6). */
		public int toaPathLevel = 0;
		public boolean coxChallengeMode;
		/** Chambers of Xeric scales monsters to the party's highest combat level and hitpoints. */
		public int partyMaxCombat = 126;
		public int partyMaxHp = 99;
		/** The party's average Mining level (the Guardians' health depends on it). */
		public int mining = 99;
	}

	/** A monster at full HP, outside a raid, in its default phase. */
	public Target(Monster m, Reductions r)
	{
		this(m, r, null);
	}

	/** A monster at full HP in its default phase, with raid scaling. */
	public Target(Monster m, Reductions r, Raid raid)
	{
		this(m, r, raid, null, -1);
	}

	/** @param phase one of {@link #phasesFor}, or null for the boss's default phase */
	public Target(Monster m, Reductions r, Raid raid, String phase)
	{
		this(m, r, raid, phase, -1);
	}

	/** Whether nothing has hurt the monster or lowered its Defence when this fight starts. */
	boolean untouched()
	{
		return !base.later && hp + hpAfter + skips.length * skipHp >= fullHp && (reductions == null || reductions.key().equals(new Reductions().key()));
	}

	/** Whether this is a phase that covers only part of the monster's HP. */
	public boolean partOfKill()
	{
		return hp - base.hl != fullHp;
	}

	/** The monster's own HP right now: what's left of this phase to deal, what it loses by itself, and what it has after it. */
	int healthNow()
	{
		int health = (currentHp > base.hl ? currentHp - base.hl : currentHp) + hpAfter;
		for (int i = skips.length - 1; i >= 0; i--)
		{
			if (health > skips[i] - skipHp)
			{
				health += skipHp; // it hasn't happened yet
			}
		}
		return health;
	}

	/** The same monster with this much HP left to deal (stats that change during the fight, e.g. Vardorvis, are rescaled). */
	public Target atHp(int hp)
	{
		return new Target(base, reductions, raid, phase, hp);
	}

	/** The same monster with other defence reductions. */
	public Target withReductions(Reductions r)
	{
		return new Target(base, r, raid, phase, currentHp);
	}

	/** A copy of the defence reductions applied (empty if none). */
	public Reductions reductions()
	{
		return reductions == null ? new Reductions() : reductions.copy();
	}

	private static final String[] TD_PHASES = {"Shielded", "Shielded (Defenceless)", "Unshielded"};
	private static final String[] BORK_PHASES = {"Smork HP 100% - 75%", "Smork HP 75% - 50%", "Smork HP 50% - 25%",
		"Smork HP 25% - 0%", "Stunned"};
	private static final String[] OCELLUS_PHASES = {"Phase 3", "Phase 3 Untethered", "Phase 4 Standard",
		"Phase 4 Explosions - With Speed-Up", "Phase 4 Explosions - No Speed-Up"};

	/** The fight phases the wiki calculator offers for this monster (first = default), or an empty array. */
	public static String[] phasesFor(Monster m)
	{
		switch (m.id)
		{
			case 13599:
			case 13600:
			case 13601:
			case 13602:
			case 13603:
			case 13604:
			case 13605:
			case 13606:
				return TD_PHASES;
			case 13668:
				return new String[]{"Standard", "Enraged"};
			case 14009:
			case 14010:
			case 14013:
			case 14014:
				return new String[]{"Without Pillar", "With Pillar"};
			case 12596:
			case 14147:
				return new String[]{"In Melee Range", "Out of Melee Range"};
			case 14707:
				return new String[]{"Normal", "Shielded", "Burrowing"};
			case 5886:
			case 5889:
			case 5891:
				return new String[]{"Standard", "Transition"};
			case 14176:
				return "Phase 3".equals(m.v) ? new String[0] : new String[]{"Tank using magic", "Tank not using magic"};
			case 15742:
				return new String[]{"Standard", "Melee Punish"};
			case 16305:
			case 16309:
			case 16314:
			case 16315:
				return new String[]{"Standard", "Sword Cleave", "Perfect Lightning"};
			case 16640:
				return BORK_PHASES;
			case 16677:
				return OCELLUS_PHASES;
			default:
				return new String[0];
		}
	}

	/**
	 * The special rules that apply to this monster by id or version (immunities, raid bosses, phase lists, ...): equal
	 * keys mean the same rules, so look-alike variants with equal keys can be merged. Monsters with a rule of their own
	 * (Araxxor, Bork, Ocellus, Yama, Vardorvis, ...) get a key nobody else shares.
	 */
	public static String ruleKey(Monster m)
	{
		if (m.id == 13668 || m.id == 16640 || m.id == 16677 || "Yama".equals(m.n) || "Vardorvis".equals(m.n)
			|| (m.v != null && m.v.contains("Glyphic")))
		{
			return "own:" + m.key();
		}
		return DpsCalc.idRuleKey(m.id) + "|" + String.join("/", phasesFor(m));
	}

	/** Whether this target is in the given fight phase. */
	public boolean phase(String p)
	{
		return p.equals(phase);
	}

	/** Whether this monster's stats or the player's damage depend on its current HP. */
	public boolean hpDependent()
	{
		return "Vardorvis".equals(name);
	}

	/** Works out the monster's stats: phase changes, raid scaling, HP-based changes, then defence reductions. */
	private Target(Monster m, Reductions r, Raid raid, String phase, int currentHp)
	{
		this.reductions = r;
		this.raid = raid;
		String[] phases = phasesFor(m);
		this.phase = phases.length == 0 ? null
			: (phase != null && Arrays.asList(phases).contains(phase) ? phase : phases[0]);
		base = m;
		name = m.n;
		noPrayers = m.np;
		id = m.id;
		size = Math.max(1, m.sz);
		magicAttack = m.omag;
		defBonus = m.d == null ? new int[7] : m.d.clone();
		int fa = m.fa;
		int mr = 0;
		if (m.id == 14176 && !"Phase 3".equals(m.v))
		{
			// Yama's magic defence is 60 while the tank uses magic (-30 otherwise), as in the wiki calculator.
			defBonus[3] = "Tank not using magic".equals(this.phase) ? -30 : 60;
		}
		if (m.id == 16640)
		{
			if ("Stunned".equals(this.phase))
			{
				defBonus[0] -= 100;
				defBonus[1] -= 100;
				defBonus[2] -= 50;
			}
			else
			{
				mr = 2 * Arrays.asList(BORK_PHASES).indexOf(this.phase);
				fa = mr + 8;
			}
		}
		boolean ocellusP4 = m.id == 16677 && this.phase != null && this.phase.startsWith("Phase 4");
		if (m.id == 16677 && !"Phase 3".equals(this.phase))
		{
			defBonus[3] = 100;
			defBonus[4] = 100;
			defBonus[5] = 100;
			defBonus[6] = 100;
		}
		if (r != null && r.ayak > 0 && magicDefenceDrains())
		{
			defBonus[3] = Math.max(0, defBonus[3] - r.ayak);
		}
		flatArmour = fa;
		magicResistance = mr;
		attrs = new HashSet<>(m.at == null ? Arrays.asList() : Arrays.asList(m.at));
		slayerMonster = m.sl;
		weakness = m.we;
		weaknessPct = m.ws;
		if (raid == null)
		{
			raid = new Raid();
		}

		int[] skills = {m.atk, m.str, m.rng, m.mag, m.def, m.hp};
		if (m.id == 13668 && "Enraged".equals(this.phase))
		{
			skills[4] += 35;
			skills[3] += 28;
			skills[2] += 31;
		}
		if (ocellusP4)
		{
			skills[4] = 166;
		}
		if (attrs.contains("xerician"))
		{
			skills = coxScaling(m, skills, raid);
		}
		int hpScaled = tobScaling(m, skills[5], raid);
		hpScaled = Math.max(1, toaHp(m, hpScaled, raid));
		toaInvocation = m.tagged("toa") && !m.tagged("kephriOverlord") ? Math.max(0, raid.toaInvocation) : 0;
		// 2% more for every 5 raid levels, up to 150%; then 8% for the first path level and 5% for each after it (OSRS Wiki)
		int path = m.tagged("toaPath") ? Math.min(6, Math.max(0, raid.toaPathLevel)) : 0;
		toaDamagePct = (100 + Math.min(150, 2 * (toaInvocation / 5))) * (path > 0 ? 103 + 5 * path : 100) / 100;
		fullHp = hpScaled;
		int[] range = m.pp != null && m.pp.containsKey(this.phase) ? m.pp.get(this.phase) : m.ph;
		hpAfter = range == null ? 0 : (int) ((long) fullHp * range[1] / 100);
		skips = range == null || m.sk == null ? new int[0] : Arrays.stream(m.sk.at).map(at -> (int) ((long) fullHp * at / 100)).toArray();
		skipHp = skips.length == 0 ? 0 : (int) (fullHp * m.sk.takes / 100);
		hp = range == null ? fullHp + m.hl : Math.max(1, (int) ((long) fullHp * range[0] / 100) - hpAfter - skips.length * skipHp);
		this.currentHp = currentHp < 0 ? hp : Math.min(hp, currentHp);

		if ("Vardorvis".equals(m.n))
		{
			// Vardorvis's strength and defence change linearly as he loses HP (wiki calculator)
			int[][] v = "Quest".equals(m.v) ? new int[][]{{500}, {210, 280}, {180, 130}}
				: "Awakened".equals(m.v) ? new int[][]{{1400}, {391, 522}, {268, 181}}
				: new int[][]{{700}, {270, 360}, {215, 145}};
			int max = v[0][0];
			int cur = Math.min(max, this.currentHp);
			skills[1] = lerp(cur, max, 0, v[1][0], v[1][1]);
			skills[4] = lerp(cur, max, 0, v[2][0], v[2][1]);
		}

		int def = skills[4];
		int mag = skills[3];
		// a floor only stops drains: it never raises a Defence that's already below it
		int floor = Math.min(def, defenceFloor(m, def));
		int baseDef = def;
		undrained = baseDef;
		lowestDefence = floor;
		if (r != null && !drainImmune(m))
		{
			if (r.accursed)
			{
				def = Math.max(floor, def * 17 / 20);
				mag = mag * 17 / 20;
			}
			for (int i = 0; i < r.elderMaul; i++)
			{
				def = Math.max(floor, def - def * 35 / 100);
			}
			for (int i = 0; i < r.dwh; i++)
			{
				def = Math.max(floor, def - def * 3 / 10);
			}
			for (int i = 0; i < r.tektonMisses; i++)
			{
				def = Math.max(floor, def - def * 5 / 100);
			}
			boolean demon = attrs.contains("demon");
			def = afterLight(def, baseDef, floor, r, demon);
			for (int i = 0; i < r.ralos; i++)
			{
				def = Math.max(floor, def - mag / 8);
			}
			// a stat has to reach 0 before a Bandos godsword drains the next one (Prayer comes in between, and is 0 for monsters)
			int left = r.bgsDamage - def;
			def = Math.max(floor, def - r.bgsDamage);
			if (left > 0 && def == 0)
			{
				left -= afterLight(skills[1], skills[1], 0, r, demon) + afterLight(skills[0], skills[0], 0, r, demon);
				mag = Math.max(0, mag - Math.max(0, left));
			}
			int back = regainsAtOnce() ? 0 : (int) Math.round(r.regained);
			def = Math.min(baseDef, def + back);
			mag = Math.min(skills[3], mag + back);
		}
		drained = Math.max(baseDef - def, skills[3] - mag);
		defence = def;
		magicLevel = mag;
	}

	/** A level after Arclight (or Darklight) and Emberlight specs: each takes a share of the undrained level, plus 1. */
	private static int afterLight(int level, int undrained, int floor, Reductions r, boolean demon)
	{
		return Math.max(floor, level - r.arclight * ((demon ? 2 : 1) * undrained / 20 + 1)
			- r.emberlight * ((demon ? 3 : 1) * undrained / 20 + 1));
	}

	/** Integer linear interpolation of {@code curr} from one range to another (the wiki calculator's lerp). */
	private static int lerp(int curr, int srcStart, int srcEnd, int dstStart, int dstEnd)
	{
		return (int) Math.floorDiv((long) (curr - srcStart) * (dstEnd - dstStart), (long) (srcEnd - srcStart)) + dstStart;
	}

	/** Tombs of Amascut monster (any room). */
	public boolean isToa()
	{
		return base.tagged("toa");
	}

	/** Whether the monster has this attribute ("demon", "undead", "dragon", "xerician", ...). */
	public boolean has(String attribute)
	{
		return attrs.contains(attribute);
	}

	/** Whether the Eye of Ayak's special can lower this monster's Magic defence bonus (not below 0, and not the Archive Guardian's). */
	boolean magicDefenceDrains()
	{
		return defBonus[3] > 0 && !name.equals("Archive Guardian") && !drainImmune(base);
	}

	/** Monsters whose stats can't be drained at all (OSRS Wiki: Temporary skill drain, and the bosses' own pages). */
	private static boolean drainImmune(Monster m)
	{
		switch (m.n)
		{
			case "Verzik Vitur":
			case "Demonic Brutus":
			case "Blood Moon":
			case "Blue Moon":
			case "Eclipse Moon":
				return true;
			case "Duke Sucellus":
			case "The Leviathan":
			case "The Whisperer":
			case "Vardorvis":
				return m.v != null && m.v.startsWith("Awakened");
			case "Yama":
				return m.v != null && m.v.contains("Glyphic"); // any of his contracts
			default:
				return false;
		}
	}

	/** How strongly demonbane effects work on this demon, in percent (from the wiki DPS calculator). */
	public int demonbaneVulnerability()
	{
		switch (name)
		{
			case "Duke Sucellus":
				return 70;
			case "Ocellus":
			case "Xarth":
				return 80;
			case "Dreadnoth the Jellied":
			case "Jelly (Dreadnoth)":
				return 25;
			case "Yama":
				return 120;
			case "Void Flare":
				return 200;
			case "Ice demon":
				return 115;
			default:
				return 100;
		}
	}

	// ------------------------------------------------------------------ raid scaling (OSRS Wiki formulas)

	/** {@code v} increased by {@code pct}%, rounded down. */
	private static int addPercent(int v, int pct)
	{
		return v + v * pct / 100;
	}

	/** Integer square root, rounded down. */
	private static int isqrt(int n)
	{
		return (int) Math.floor(Math.sqrt(n));
	}

	/** Returns scaled {atk, str, rng, mag, def, hp}. */
	private static int[] coxScaling(Monster m, int[] s, Raid raid)
	{
		boolean magicDef = m.tagged("coxMagicDef");
		int baseOff = 1;
		for (int i : magicDef ? new int[]{0, 1, 2} : new int[]{0, 1, 2, 3})
		{
			if (s[i] != 1)
			{
				baseOff = Math.max(baseOff, s[i]);
			}
		}
		int baseDef = 1;
		for (int i : magicDef ? new int[]{4, 3} : new int[]{4})
		{
			if (s[i] != 1)
			{
				baseDef = Math.max(baseDef, s[i]);
			}
		}
		int baseHp = m.tagged("guardian") ? 151 + raid.mining : s[5];
		int off;
		int def;
		int hp;
		int ps = Math.min(Math.max(raid.partySize, 1), 100);

		if (m.tagged("coxSingles"))
		{
			int hpScaler = Math.max(Math.min(raid.partyMaxCombat, 126), 60);
			int statScaler = Math.max(Math.min(raid.partyMaxHp, 99), 55);
			if (raid.coxChallengeMode)
			{
				statScaler = addPercent(statScaler, 50);
				hpScaler = addPercent(hpScaler, 50);
			}
			hp = Math.max(baseHp * hpScaler / 126, 5);
			off = Math.max(baseOff * statScaler / 99, 1);
			def = Math.max(baseDef * statScaler / 99, 1);
		}
		else
		{
			int m1 = ps - 1;
			int highestCom = Math.max(Math.min(raid.partyMaxCombat, 126), 60);
			int highestHp = Math.max(Math.min(55 + 44 * raid.partyMaxHp / 99, 99), 55);
			off = baseOff * highestHp / 99;
			def = baseDef * highestHp / 99;
			hp = baseHp * highestCom / 126;
			off = off * (100 + isqrt(m1) * 7 + m1) / 100;
			def = def * (100 + isqrt(m1) + m1 * 7 / 10) / 100;
			hp += hp * (ps * 50 / 100);
			if (raid.coxChallengeMode)
			{
				off = addPercent(off, 50);
				if (!m.tagged("glowingCrystal"))
				{
					hp = addPercent(hp, 50);
				}
				if (m.tagged("tekton"))
				{
					def = addPercent(def, ps < 4 ? 20 : 35);
				}
				else if (!m.tagged("glowingCrystal"))
				{
					def = addPercent(def, 50);
				}
			}
			hp = Math.max(Math.min(hp, 30000), 50);
			off = Math.max(Math.min(off, 5000), 50);
			def = Math.max(Math.min(def, 20000), 50);
		}

		int[] out = s.clone();
		out[5] = hp;
		for (int i : magicDef ? new int[]{0, 1, 2} : new int[]{0, 1, 2, 3})
		{
			if (s[i] != 1)
			{
				out[i] = off;
			}
		}
		for (int i : magicDef ? new int[]{4, 3} : new int[]{4})
		{
			if (s[i] != 1)
			{
				out[i] = def;
			}
		}
		if (m.tagged("olm"))
		{
			boolean lhand = m.tagged("olmMelee");
			boolean rhand = m.tagged("olmMage");
			int f = Math.min(ps - 1, 50) - 3 * (Math.min(ps, 50) / 8);
			if (rhand)
			{
				out[3] = out[3] / 2;
			}
			out[5] = (lhand || rhand) ? 600 + 300 * f : 800 + 400 * f;
		}
		return out;
	}

	/** Theatre of Blood HP scaling: smaller teams (3-4 players) fight monsters with less HP. */
	private static int tobScaling(Monster m, int hp, Raid raid)
	{
		if (m.tagged("tob"))
		{
			int ps = Math.min(5, Math.max(3, raid.partySize));
			return hp * (ps + 3) / 8;
		}
		if (m.tagged("tobEm"))
		{
			int ps = Math.min(5, Math.max(1, raid.partySize));
			int[] num = {10, 19, 27, 34, 40};
			return hp * num[ps - 1] / 40;
		}
		return hp;
	}

	/** Tombs of Amascut HP scaling by raid level, path level and party size. */
	private static int toaHp(Monster m, int hp, Raid raid)
	{
		if (!m.tagged("toa") || m.tagged("babaMonkey"))
		{
			return hp;
		}
		boolean core = m.tagged("toaCore");
		int newHp = core ? 4500 : hp;
		int invoFactor = (core ? 1 : 4) * raid.toaInvocation / 10;
		newHp += newHp * invoFactor / 100;
		int path = Math.min(6, Math.max(0, raid.toaPathLevel));
		if (m.tagged("toaPath") && path >= 1)
		{
			newHp = newHp * (100 + 3 + 5 * path) / 100;
		}
		int ps = Math.min(8, Math.max(1, raid.partySize));
		if (ps >= 2)
		{
			int partyFactor = 9 * (ps >= 3 ? 2 : 1);
			if (ps >= 4)
			{
				partyFactor += 6 * (ps - 3);
			}
			newHp = newHp * (10 + partyFactor) / 10;
		}
		if (newHp > 100)
		{
			int roundTo = newHp > 300 ? 10 : 5;
			newHp = (newHp + roundTo / 2) / roundTo * roundTo;
		}
		return newHp;
	}

	/**
	 * Ticks it takes these monsters to get a drained level back, from their OSRS Wiki pages. It's 100 (a minute) for everything else.
	 */
	private static final Map<String, Integer> REGAIN_TICKS = new HashMap<>();

	static
	{
		REGAIN_TICKS.put("Corporeal Beast", 20);
		REGAIN_TICKS.put("The Nightmare", 5);
		REGAIN_TICKS.put("Phosani's Nightmare", 5);
		REGAIN_TICKS.put("Tekton", 15);
		REGAIN_TICKS.put("Vasa Nistirio", 10);
		REGAIN_TICKS.put("Vespula", 10);
		REGAIN_TICKS.put("Vespine soldier", 16);
		REGAIN_TICKS.put("Abyssal portal", 45);
		REGAIN_TICKS.put("Glowing crystal", 9);
		REGAIN_TICKS.put("Guardian (Chambers of Xeric)", 8);
		REGAIN_TICKS.put("Skeletal Mystic", 25);
		REGAIN_TICKS.put("Lizardman shaman (Chambers of Xeric)", 20);
		REGAIN_TICKS.put("Count Draynor", 5);
	}

	private static final int USUAL_REGAIN_TICKS = 100;
	/** The Bloat's stomp, 30 ticks after it lies down, gives it all of its Defence back. */
	private static final int STOMP_TICKS = 30;

	/** Ticks until this monster gets its next drained level back: all of them at once for the Bloat. */
	double regainTicks()
	{
		if (regainsAtOnce())
		{
			return STOMP_TICKS * (1 - (reductions == null ? 0 : reductions.regained));
		}
		return REGAIN_TICKS.getOrDefault(name, USUAL_REGAIN_TICKS);
	}

	/** Whether all drained levels come back at the same moment (then {@link Reductions#regained} is how near that is, from 0 to 1). */
	boolean regainsAtOnce()
	{
		return name.equals("Pestilent Bloat");
	}

	/** How many drained levels this monster gets back in this many ticks. */
	double regains(double ticks)
	{
		return regainsAtOnce() ? ticks >= regainTicks() - 1e-9 ? drained : ticks / STOMP_TICKS : ticks / regainTicks();
	}

	/** Some bosses can't have their defence drained below a floor. {@code def} is the Defence before any drains. */
	private static int defenceFloor(Monster m, int def)
	{
		if (m.id >= 11761 && m.id <= 11764)
		{
			return 120; // Wardens in their last phase (they can be drained freely before it)
		}
		if (m.id == 16677)
		{
			return 150; // Ocellus from phase 3 on
		}
		switch (m.n)
		{
			case "Vardorvis":
				return def; // goes down with his HP instead
			case "Maggot King":
			case "Vanguard":
				return def; // he gets it back after every screech, they do in their shells: a drain doesn't last
			case "Doom of Mokhaiotl":
				return 60;
			case "Phantom Muspah":
				return m.v != null && m.v.contains("Quest") ? 0 : 125;
			case "Archive Guardian":
			case "Bork":
			case "Ezekiel":
			case "Moia":
			case "Xarth":
				return def * 6 / 10;
			case "Ocellus":
				return "Phase 2".equals(m.v) ? 0 : def * 6 / 10; // the Blade itself can be drained completely
			case "Sotetseg":
				return 100;
			case "The Nightmare":
			case "Phosani's Nightmare":
			case "Hueycoatl":
			case "The Hueycoatl":
				return 120;
			case "Akkha":
				return 70;
			case "Ba-Ba":
			case "Kephri":
			case "Obelisk (Tombs of Amascut)":
				return 60;
			case "Zebak":
				return 50;
			case "Nex":
				return 250;
			case "Araxxor":
				return 90;
			case "Yama":
				return 145;
			default:
				return 0;
		}
	}
}
