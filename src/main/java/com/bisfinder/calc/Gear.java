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

	public Gear(int displayId, String displayName, Equip stats)
	{
		this.displayId = displayId;
		this.displayName = displayName;
		this.stats = stats;
		this.slot = Slots.fromWiki(stats.s);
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
