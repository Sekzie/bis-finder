package com.bisfinder.calc;

/** The player's levels (after potions), prayers and situational options. */
public final class PlayerSetup implements Cloneable
{
	// Levels after potion boosts.
	public int attack;
	public int strength;
	public int ranged;
	public int magic;
	/** Defence level after potions. */
	public int defence = 99;
	/** Unboosted magic level (spell unlocks, freeze thresholds). */
	public int baseMagic;

	// Prayer multipliers, in percent (100 = no prayer).
	public int meleeAccuracyPct = 100;
	public int meleeStrengthPct = 100;
	public int rangedAccuracyPct = 100;
	public int rangedStrengthPct = 100;
	public int magicAccuracyPct = 100;
	/** Magic damage bonus from prayer, in tenths of a percent (Augury = 40). */
	public int magicDamagePrayer = 0;

	// Defence multipliers from the prayer of the style you're attacking with, in percent.
	public int meleeDefencePct = 100;
	public int rangedDefencePct = 100;
	public int magicDefencePct = 100;
	/** Augury / Mystic prayers also boost the magic part of magic defence. */
	public int magicMagicDefencePct = 100;

	/** Soulreaper axe stacks to assume (0-5). */
	public int soulreaperStacks = 5;

	public boolean onSlayerTask;
	public boolean inWilderness;
	public boolean kandarinDiary = true;
	/** Elite Kourend & Kebos diary done: the Karuulm dungeon's floor no longer burns. */
	public boolean karuulmSafe;
	public boolean ancients = true;
	public boolean arceuus = true;
	/** A Kingdom Divided done: most Arceuus combat spells need it. */
	public boolean kingdomDivided = true;
	/** Mark of Darkness cast: demonbane spells get +40% accuracy and +25% damage vs demons. */
	public boolean markOfDarkness;
	/** Charge cast: god spells hit 10 higher with the matching god cape. */
	public boolean charge;
	/** Sunfire runes: fire spells hit at least 10% of their max hit. */
	public boolean sunfireRunes;
	/** Elemental spell upgrades (Fragments of whispering wind / deep water / living earth / burning fire): +2 max hit. */
	public boolean fragmentWind;
	public boolean fragmentWater;
	public boolean fragmentEarth;
	public boolean fragmentFire;
	/** Forinthry surge active: Amulet of avarice gives +35% instead of +20% against revenants. */
	public boolean forinthrySurge;
	/** Mining level (Chambers of Xeric Guardians take more damage from pickaxes the higher it is). */
	public int mining = 99;
	/** Spell to use with autocast weapons, or null to pick the best one. */
	public Spell spell;

	/** The same player with no prayers on, for fights where none work. */
	PlayerSetup withoutPrayers()
	{
		try
		{
			PlayerSetup off = (PlayerSetup) clone();
			off.meleeAccuracyPct = off.meleeStrengthPct = off.rangedAccuracyPct = off.rangedStrengthPct = off.magicAccuracyPct = 100;
			off.meleeDefencePct = off.rangedDefencePct = off.magicDefencePct = off.magicMagicDefencePct = 100;
			off.magicDamagePrayer = 0;
			return off;
		}
		catch (CloneNotSupportedException e)
		{
			throw new AssertionError(e);
		}
	}
}
