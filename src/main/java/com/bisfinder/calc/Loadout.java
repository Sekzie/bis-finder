package com.bisfinder.calc;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Gear in every slot plus the attack style / spell being used. */
public final class Loadout
{
	final Gear[] items;
	public CombatStyle style;
	public Spell spell;
	/** Dart loaded into a blowpipe, if any. */
	public Gear dart;

	/** An empty loadout. */
	public Loadout()
	{
		items = new Gear[Slots.COUNT];
	}

	private Loadout(Loadout o)
	{
		items = Arrays.copyOf(o.items, Slots.COUNT);
		style = o.style;
		spell = o.spell;
		dart = o.dart;
	}

	/** An independent copy (the item array is copied; the items themselves are shared). */
	public Loadout copy()
	{
		return new Loadout(this);
	}

	/** The item in a slot ({@link Slots}), or null. */
	public Gear get(int slot)
	{
		return items[slot];
	}

	/** Puts an item in a slot, or empties it with null. */
	public void set(int slot, Gear g)
	{
		items[slot] = g;
	}

	/** The weapon, or null when unarmed. */
	public Gear weapon()
	{
		return items[Slots.WEAPON];
	}

	/** The dart the weapon fires when it's a blowpipe (loaded in it, not worn), or null. */
	public Gear loadedDart()
	{
		Gear w = weapon();
		return w != null && dart != null && w.name().contains("blowpipe") ? dart : null;
	}

	/** Canonical names of everything worn, for effect checks. */
	Set<String> names()
	{
		Set<String> s = new HashSet<>();
		for (Gear g : items)
		{
			if (g != null)
			{
				s.add(g.name());
			}
		}
		return s;
	}
}
