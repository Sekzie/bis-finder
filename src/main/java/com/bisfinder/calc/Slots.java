package com.bisfinder.calc;

/** Equipment slot indexes (same as RuneLite's EquipmentInventorySlot). */
public final class Slots
{
	public static final int HEAD = 0;
	public static final int CAPE = 1;
	public static final int NECK = 2;
	public static final int WEAPON = 3;
	public static final int BODY = 4;
	public static final int SHIELD = 5;
	public static final int LEGS = 7;
	public static final int HANDS = 9;
	public static final int FEET = 10;
	public static final int RING = 12;
	public static final int AMMO = 13;
	public static final int COUNT = 14;
	/** Not a worn slot: the dart loaded in a blowpipe. Used as the override key for the Darts choice. */
	public static final int DARTS = -2;
	/** Not a worn slot either: the override key for what to wear in the ammo slot when the weapon fires no ammo. */
	public static final int FREE_AMMO = -3;

	/** Every slot except the weapon, in the order the optimizer tries them. */
	public static final int[] NON_WEAPON = {HEAD, CAPE, NECK, BODY, SHIELD, LEGS, HANDS, FEET, RING, AMMO};

	private Slots()
	{
	}

	/** Maps the wiki's slot names to slot indexes; -1 if unknown. */
	public static int fromWiki(String slot)
	{
		if (slot == null)
		{
			return -1;
		}
		switch (slot)
		{
			case "head":
				return HEAD;
			case "cape":
				return CAPE;
			case "neck":
				return NECK;
			case "weapon":
				return WEAPON;
			case "body":
				return BODY;
			case "shield":
				return SHIELD;
			case "legs":
				return LEGS;
			case "hands":
				return HANDS;
			case "feet":
				return FEET;
			case "ring":
				return RING;
			case "ammo":
				return AMMO;
			default:
				return -1;
		}
	}
}
