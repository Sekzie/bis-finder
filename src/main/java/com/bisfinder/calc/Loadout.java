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

	public Loadout copy()
	{
		return new Loadout(this);
	}

	public Gear get(int slot)
	{
		return items[slot];
	}

	public void set(int slot, Gear g)
	{
		items[slot] = g;
	}

	public Gear weapon()
	{
		return items[Slots.WEAPON];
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
