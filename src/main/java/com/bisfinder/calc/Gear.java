package com.bisfinder.calc;

import com.bisfinder.data.Equip;

/** An item the player owns: what to show (their actual item) and the stats to calculate with. */
public final class Gear
{
	/** The player's own item id, used for the icon. */
	public final int displayId;
	public final String displayName;
	public final Equip stats;
	public final int slot;
	/** Darts the player may have, but only inside a blowpipe: the game doesn't show what one is loaded with. */
	public final boolean maybeLoaded;
	/** Where the item is when it's not in the bank, inventory or worn, e.g. "your house: Armour Case". Null otherwise. */
	public final String storedAt;
	/** What it weighs in kg, where that matters (see {@link Optimizer#needsWeight}), else 0. */
	public double weight;

	/** An owned item: the player's own id and name for display, and the stats to calculate with. */
	public Gear(int displayId, String displayName, Equip stats)
	{
		this(displayId, displayName, stats, false, null);
	}

	private Gear(int displayId, String displayName, Equip stats, boolean maybeLoaded, String storedAt)
	{
		this.displayId = displayId;
		this.displayName = displayName;
		this.stats = stats;
		this.slot = Slots.fromWiki(stats.s);
		this.maybeLoaded = maybeLoaded;
		this.storedAt = storedAt;
	}

	/** Darts that aren't in the bank but could be loaded in the player's blowpipe. */
	public static Gear maybeLoaded(Equip dart)
	{
		return new Gear(dart.id, dart.n, dart, true, null);
	}

	/** An item the player has to fetch from somewhere other than the bank first. */
	public static Gear stored(int displayId, String displayName, Equip stats, String place)
	{
		return new Gear(displayId, displayName, stats, false, place);
	}

	/** Canonical name used for set effects and passives. */
	public String name()
	{
		return stats.name();
	}

	@Override
	public String toString()
	{
		return displayName;
	}
}
