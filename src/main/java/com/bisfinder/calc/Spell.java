package com.bisfinder.calc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Damaging combat spells that can be autocast. */
public enum Spell
{
	// Standard elemental spells: max hit depends on the tier you've unlocked (see maxHit()).
	WIND_STRIKE("Wind Strike", Book.STANDARD, "air", 1, 2),
	WATER_STRIKE("Water Strike", Book.STANDARD, "water", 5, 4),
	EARTH_STRIKE("Earth Strike", Book.STANDARD, "earth", 9, 6),
	FIRE_STRIKE("Fire Strike", Book.STANDARD, "fire", 13, 8),
	WIND_BOLT("Wind Bolt", Book.STANDARD, "air", 17, 9),
	WATER_BOLT("Water Bolt", Book.STANDARD, "water", 23, 10),
	EARTH_BOLT("Earth Bolt", Book.STANDARD, "earth", 29, 11),
	FIRE_BOLT("Fire Bolt", Book.STANDARD, "fire", 35, 12),
	WIND_BLAST("Wind Blast", Book.STANDARD, "air", 41, 13),
	WATER_BLAST("Water Blast", Book.STANDARD, "water", 47, 14),
	EARTH_BLAST("Earth Blast", Book.STANDARD, "earth", 53, 15),
	FIRE_BLAST("Fire Blast", Book.STANDARD, "fire", 59, 16),
	WIND_WAVE("Wind Wave", Book.STANDARD, "air", 62, 17),
	WATER_WAVE("Water Wave", Book.STANDARD, "water", 65, 18),
	EARTH_WAVE("Earth Wave", Book.STANDARD, "earth", 70, 19),
	FIRE_WAVE("Fire Wave", Book.STANDARD, "fire", 75, 20),
	WIND_SURGE("Wind Surge", Book.STANDARD, "air", 81, 21),
	WATER_SURGE("Water Surge", Book.STANDARD, "water", 85, 22),
	EARTH_SURGE("Earth Surge", Book.STANDARD, "earth", 90, 23),
	FIRE_SURGE("Fire Surge", Book.STANDARD, "fire", 95, 24),
	CRUMBLE_UNDEAD("Crumble Undead", Book.STANDARD, null, 39, 15),
	MAGIC_DART("Magic Dart", Book.STANDARD, null, 50, 0),
	/** Only cast from Iban's staff. */
	IBAN_BLAST("Iban Blast", Book.STANDARD, null, 50, 25),
	// God spells (Mage Arena): need the matching god staff; Charge + matching god cape adds 10.
	SARADOMIN_STRIKE("Saradomin Strike", Book.STANDARD, null, 60, 20),
	CLAWS_OF_GUTHIX("Claws of Guthix", Book.STANDARD, null, 60, 20),
	FLAMES_OF_ZAMORAK("Flames of Zamorak", Book.STANDARD, null, 60, 20),

	SMOKE_RUSH("Smoke Rush", Book.ANCIENT, null, 50, 13),
	SHADOW_RUSH("Shadow Rush", Book.ANCIENT, null, 52, 14),
	BLOOD_RUSH("Blood Rush", Book.ANCIENT, null, 56, 15),
	ICE_RUSH("Ice Rush", Book.ANCIENT, null, 58, 16),
	SMOKE_BURST("Smoke Burst", Book.ANCIENT, null, 62, 17),
	SHADOW_BURST("Shadow Burst", Book.ANCIENT, null, 64, 18),
	BLOOD_BURST("Blood Burst", Book.ANCIENT, null, 68, 21),
	ICE_BURST("Ice Burst", Book.ANCIENT, null, 70, 22),
	SMOKE_BLITZ("Smoke Blitz", Book.ANCIENT, null, 74, 23),
	SHADOW_BLITZ("Shadow Blitz", Book.ANCIENT, null, 76, 24),
	BLOOD_BLITZ("Blood Blitz", Book.ANCIENT, null, 80, 25),
	ICE_BLITZ("Ice Blitz", Book.ANCIENT, null, 82, 26),
	SMOKE_BARRAGE("Smoke Barrage", Book.ANCIENT, null, 86, 27),
	SHADOW_BARRAGE("Shadow Barrage", Book.ANCIENT, null, 88, 28),
	BLOOD_BARRAGE("Blood Barrage", Book.ANCIENT, null, 92, 29),
	ICE_BARRAGE("Ice Barrage", Book.ANCIENT, null, 94, 30),

	GHOSTLY_GRASP("Ghostly Grasp", Book.ARCEUUS, null, 35, 12),
	INFERIOR_DEMONBANE("Inferior Demonbane", Book.ARCEUUS, null, 44, 16),
	SKELETAL_GRASP("Skeletal Grasp", Book.ARCEUUS, null, 56, 17),
	SUPERIOR_DEMONBANE("Superior Demonbane", Book.ARCEUUS, null, 62, 23),
	UNDEAD_GRASP("Undead Grasp", Book.ARCEUUS, null, 79, 24),
	DARK_DEMONBANE("Dark Demonbane", Book.ARCEUUS, null, 82, 30);

	/** The spellbook a spell belongs to. */
	public enum Book
	{
		STANDARD, ANCIENT, ARCEUUS
	}

	public final String displayName;
	public final Book book;
	/** air / water / earth / fire, or null. */
	public final String element;
	public final int level;
	public final int baseMax;

	Spell(String displayName, Book book, String element, int level, int baseMax)
	{
		this.displayName = displayName;
		this.book = book;
		this.element = element;
		this.level = level;
		this.baseMax = baseMax;
	}

	/** Saradomin Strike, Claws of Guthix or Flames of Zamorak (boosted by Charge with the matching cape). */
	public boolean isGodSpell()
	{
		return this == SARADOMIN_STRIKE || this == CLAWS_OF_GUTHIX || this == FLAMES_OF_ZAMORAK;
	}

	/** Ice spells and the Arceuus grasps, which hold the target in place. */
	public boolean freezes()
	{
		return displayName.startsWith("Ice ") || displayName.endsWith(" Grasp");
	}

	/** Arceuus Demonbane spells (boosted against demons, more so with Mark of Darkness). */
	public boolean isDemonbane()
	{
		return displayName.contains("Demonbane");
	}

	/** Elemental spells of one tier all hit as hard as the highest of that tier you can cast. */
	public int maxHit(int magicLevel)
	{
		if (element == null)
		{
			return baseMax;
		}
		String tier = displayName.substring(displayName.indexOf(' ') + 1);
		int best = baseMax;
		for (Spell s : values())
		{
			if (s.element != null && s.displayName.endsWith(" " + tier) && s.level <= magicLevel)
			{
				best = Math.max(best, s.baseMax);
			}
		}
		return best;
	}

	/** For each element, the strongest spell of these tiers ("Bolt", "Wave", ...) the player can cast. */
	static List<Spell> strongestOf(int magicLevel, String... tiers)
	{
		List<Spell> out = new ArrayList<>();
		for (String element : new String[]{"air", "water", "earth", "fire"})
		{
			Spell best = null;
			for (Spell s : values())
			{
				if (element.equals(s.element) && s.level <= magicLevel && (best == null || s.level > best.level)
					&& Arrays.stream(tiers).anyMatch(tier -> s.displayName.endsWith(" " + tier)))
				{
					best = s;
				}
			}
			if (best != null)
			{
				out.add(best);
			}
		}
		return out;
	}

	/** All Arceuus combat spells but the weakest two come with the quest A Kingdom Divided (OSRS Wiki). */
	boolean needsKingdomDivided()
	{
		return book == Book.ARCEUUS && this != GHOSTLY_GRASP && this != INFERIOR_DEMONBANE;
	}

	/**
	 * Spells worth trying: for each element / spell family, the strongest one the player can cast. (Weaker ones are only
	 * better with the Twinflame staff and Chaos gauntlets: see {@link #strongestOf}.)
	 */
	public static List<Spell> candidates(int magicLevel, boolean ancients, boolean arceuus)
	{
		return candidates(magicLevel, ancients, arceuus, true);
	}

	/** As above; without A Kingdom Divided done, only the Arceuus spells that don't need it. */
	static List<Spell> candidates(int magicLevel, boolean ancients, boolean arceuus, boolean kingdomDivided)
	{
		List<Spell> out = new ArrayList<>();
		String[] families = {"Wind", "Water", "Earth", "Fire", "Smoke", "Shadow", "Blood", "Ice"};
		for (String family : families)
		{
			Spell best = null;
			for (Spell s : values())
			{
				if (s.displayName.startsWith(family + " ") && s.level <= magicLevel
					&& (s.book == Book.STANDARD || (s.book == Book.ANCIENT && ancients)))
				{
					if (best == null || s.level > best.level)
					{
						best = s;
					}
				}
			}
			if (best != null)
			{
				out.add(best);
			}
		}
		if (magicLevel >= CRUMBLE_UNDEAD.level)
		{
			out.add(CRUMBLE_UNDEAD);
		}
		if (magicLevel >= MAGIC_DART.level)
		{
			out.add(MAGIC_DART);
			// same level; only works with Iban's staff, ruled out per weapon like the god spells below
			out.add(IBAN_BLAST);
		}
		if (magicLevel >= SARADOMIN_STRIKE.level)
		{
			// each only works with its own staves; the others are ruled out per weapon
			out.add(SARADOMIN_STRIKE);
			out.add(CLAWS_OF_GUTHIX);
			out.add(FLAMES_OF_ZAMORAK);
		}
		if (arceuus)
		{
			Spell bestBane = null;
			Spell bestGrasp = null;
			for (Spell s : values())
			{
				if (s.book != Book.ARCEUUS || s.level > magicLevel || (s.needsKingdomDivided() && !kingdomDivided))
				{
					continue;
				}
				if (s.isDemonbane() && (bestBane == null || s.level > bestBane.level))
				{
					bestBane = s;
				}
				if (!s.isDemonbane() && (bestGrasp == null || s.level > bestGrasp.level))
				{
					bestGrasp = s;
				}
			}
			if (bestBane != null)
			{
				out.add(bestBane);
			}
			if (bestGrasp != null)
			{
				out.add(bestGrasp);
			}
		}
		return out;
	}
}
