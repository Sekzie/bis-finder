package com.bisfinder.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A monster as stored in monsters.json (generated from the OSRS Wiki DPS calculator data). */
public final class Monster
{
	public int id;
	/** Name. */
	public String n;
	/** Version / phase, e.g. "Enraged". */
	public String v;
	/** Combat level. */
	public int lvl;
	/** Size in tiles. */
	public int sz;
	public int hp;
	/** Defence level. */
	public int def;
	/** Magic level. */
	public int mag;
	/** Magic attack bonus (used by the Twisted bow). */
	public int omag;
	/** Attack, strength and ranged levels (raid scaling uses them). */
	public int atk;
	public int str;
	public int rng;
	/** One regular attack the monster can use. */
	public static final class Attack
	{
		/** Defence bonus it rolls against: stab, slash, crush, ranged, magic. */
		public String d;
		/** NPC skill + bonus used for its accuracy: melee, ranged, magic. */
		public String r;
		/** Protection prayer that blocks it: melee, ranged, magic, or none. */
		public String p;
		/** Max hit. */
		public int m;
		/** Least damage when it hits (0 for most attacks). */
		public int n;
		/** How many times it hits (0 for once). */
		public int x;
		/** Max hits of a combo that stops at the first miss, or null. */
		public int[] c;
		/** 1 when it always hits. */
		public int s;
	}

	/** A monster that joins a boss's fight and attacks you too. */
	public static final class Minion
	{
		public final Monster monster;
		/** Share of the kill it's there for (more than 1 when several are). */
		public final double present;

		public Minion(Monster monster, double present)
		{
			this.monster = monster;
			this.present = present;
		}
	}

	/** Minions counted in this boss's damage (set when the data is loaded; null for none). */
	public transient List<Minion> minions;
	/** What is counted of them, for the notes. */
	public transient String minionNote;
	/** When in the kill to use damage specs, where it matters (null for most). */
	public transient String specTip;

	/** Regular attacks (empty if none can be modelled). */
	public List<Attack> ak;
	/** Attack speed in ticks. */
	public int spd;
	/** Its attack speed varies, or the wiki doesn't give it: {@link #spd} is the usual 4 ticks. */
	public boolean vs;
	/** Offensive accuracy bonuses: melee attack, ranged, magic. */
	public int[] ob;
	/** Attack styles that can't be modelled (typeless, dragonfire, poison...). */
	public String[] um;
	/** It never attacks. */
	public boolean pa;
	/** Attacks you can dodge, which aren't counted in the damage you take (null for none). */
	public String[] av;
	/** Raid tags: toa, tob, tobEm, coxSingles, olm, tekton, ... */
	public String[] rt;
	/** Defence bonuses: stab, slash, crush, magic, light ranged, standard ranged, heavy ranged. */
	public int[] d;
	/** Flat armour: damage taken off every melee or ranged hit (negative adds damage instead). */
	public int fa;
	/** Immune to burning (Burning claws' and the Arkan blade's burn). */
	public boolean bi;
	/** Attributes: demon, dragon, undead, kalphite, flying, ... */
	public String[] at;
	/** Slayer monster. */
	public boolean sl;
	/** The Slayer tasks it counts for, as the wiki names them ("Blue Dragons"). Null when it lists none. */
	public String[] tk;
	/** On the wiki's list of bosses. */
	public boolean bo;
	/** Elemental weakness and its severity (%). */
	public String we;
	public int ws;
	/** The HP this phase of a fight covers, from and to, in % of full HP. Null for all of it. */
	public int[] ph;
	/** Parts of this phase's HP that one of the fight's mechanics takes off for you (null for none). */
	public Skips sk;

	/** HP that goes without you dealing it: the Wardens' skull sets. */
	public static final class Skips
	{
		/** When it happens, in % of full HP, highest first. */
		public int[] at;
		/** How much goes each time, in % of full HP. */
		public double takes;
	}

	/** The same as {@link #ph} for each choice in the Fight phase box that covers part of the kill. */
	public Map<String, int[]> pp;
	/** The version the fight goes on in, when the boss keeps its lowered Defence there (null for most). */
	public String th;
	/** That version, and whether this is one the fight goes on in (set when the data is loaded). */
	public transient Monster then;
	public transient boolean later;
	/** Health it heals once when it reaches 0, getting its lowered stats back at that moment (0 for most). */
	public int hl;
	/** Something to know about this phase, shown with the results. */
	public String nt;
	/** The only attacks that hurt it, and attacks that don't (kinds from scripts/monster_rules.json; null when there's no such rule). */
	public String[] on;
	public String[] no;
	/** The most a hit can do to it (0 for no limit). */
	public int mx;
	/** You can only bring a weapon to this fight. */
	public boolean wo;
	/** Prayers don't work in this fight. */
	public boolean np;
	/** Special attacks don't work in this fight. */
	public boolean ns;
	/** It can't be killed in this phase, so there's no kill time. */
	public boolean nk;
	/** Set when it can't be damaged like this: the version it's a moment of, which is listed instead. */
	public String po;

	/**
	 * Variant label shown when other variants with identical stats were merged into this entry ("" for none).
	 * {@link #v} itself is kept unchanged, since a few rules read it. Null when nothing was merged.
	 */
	public transient String label;
	/** Saved-selection keys ({@link #key()}) of the variants merged into this entry, this one included. */
	public transient List<String> mergedKeys;
	/** Saved-selection keys of versions that can't be damaged ({@link #po}), so this entry is listed instead (null for none). */
	public transient List<String> replacedKeys;

	/** Wiki monster attribute, e.g. "demon", "undead", "dragon", "flying". */
	public boolean has(String attribute)
	{
		return at != null && Arrays.asList(at).contains(attribute);
	}

	/** Raid tag (see {@link #rt}), e.g. "toa", "tob". */
	public boolean tagged(String tag)
	{
		return rt != null && Arrays.asList(rt).contains(tag);
	}

	/** Monsters only found in the Wilderness. */
	private static final Set<String> WILDERNESS_ONLY = new HashSet<>(Arrays.asList(
		"Artio", "Callisto", "Calvar'ion", "Vet'ion", "Spindel", "Venenatis", "Chaos Elemental", "Chaos Fanatic",
		"Crazy archaeologist", "Scorpia", "Scorpia's offspring", "Lava dragon", "Elder Chaos druid", "Mammoth", "Rogue",
		"Deadly red spider", "Zombie pirate", "Ent"));
	/** Monsters found both in and out of the Wilderness. */
	private static final Set<String> WILDERNESS_SOMETIMES = new HashSet<>(Arrays.asList(
		"Chaos druid", "Ice warrior", "Ice giant", "Green dragon", "Black dragon", "Blue dragon", "Skeleton Hellhound",
		"Hill Giant", "Moss giant", "Black demon", "Greater demon", "Lesser demon", "Hellhound", "Earth warrior",
		"Bandit", "Dark warrior", "Giant spider", "Poison spider", "Scorpion", "Skeleton", "Bear", "Grizzly bear"));

	/** Always fought in the Wilderness (so Wilderness weapon bonuses apply by default). */
	public boolean wildernessOnly()
	{
		return WILDERNESS_ONLY.contains(n) || n.startsWith("Revenant") || n.contains("Wilderness")
			|| (v != null && v.contains("Wilderness"));
	}

	/** Can be fought in the Wilderness at all. */
	public boolean inWilderness()
	{
		return wildernessOnly() || WILDERNESS_SOMETIMES.contains(n);
	}

	/** Whether raid settings (party size, invocation level) affect this monster. */
	public boolean isRaid()
	{
		return has("xerician") || tagged("toa") || tagged("tob") || tagged("tobEm");
	}

	/** Name plus version, e.g. "Zulrah (Serpentine)" (the merged label when identical variants were merged). */
	public String displayName()
	{
		String shown = label != null ? label : v;
		return shown == null || shown.isEmpty() ? n : n + " (" + shown + ")";
	}

	/** {@link #displayName()} with the combat level, e.g. "Wyrm (lvl 97)". */
	public String levelName()
	{
		return lvl > 0 ? displayName() + " (lvl " + lvl + ")" : displayName();
	}

	/** How a picked monster is saved: id and version. */
	public String key()
	{
		return id + "|" + (v == null ? "" : v);
	}

	/** "Same stats as: Attacking, Idle" for an entry that merges variants, else null. */
	public String mergedNote()
	{
		if (mergedKeys == null)
		{
			return null;
		}
		List<String> names = new ArrayList<>();
		for (String k : mergedKeys)
		{
			String variant = k.substring(k.indexOf('|') + 1);
			names.add(variant.isEmpty() ? n : variant);
		}
		return "Same stats as: " + String.join(", ", names);
	}

	/** Whether a saved selection points at this entry, or at a variant merged into it. */
	public boolean matches(String savedKey)
	{
		return key().equals(savedKey) || (mergedKeys != null && mergedKeys.contains(savedKey))
			|| (replacedKeys != null && replacedKeys.contains(savedKey));
	}

	/** Whether this entry, or a variant it stands for, has this NPC id. */
	boolean hasId(int npc)
	{
		String start = npc + "|";
		return id == npc || (mergedKeys != null && mergedKeys.stream().anyMatch(k -> k.startsWith(start)))
			|| (replacedKeys != null && replacedKeys.stream().anyMatch(k -> k.startsWith(start)));
	}

	@Override
	public String toString()
	{
		return levelName();
	}
}
