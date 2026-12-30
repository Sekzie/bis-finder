package com.bisfinder.calc;

import java.util.ArrayList;
import java.util.List;

/** One entry of a weapon's attack style list. */
public final class CombatStyle
{
	/** What the style attacks with, and so which of the monster's defences it rolls against. */
	public enum Type
	{
		STAB, SLASH, CRUSH, RANGED, MAGIC;

		/** Stab, slash or crush. */
		public boolean melee()
		{
			return this == STAB || this == SLASH || this == CRUSH;
		}
	}

	/** The style's stance: decides the invisible level boost and, for ranged, rapid's faster attacks. */
	public enum Stance
	{
		ACCURATE, AGGRESSIVE, CONTROLLED, DEFENSIVE, RAPID, LONGRANGE, AUTOCAST, DEFENSIVE_AUTOCAST
	}

	public final String name;
	public final Type type;
	public final Stance stance;

	CombatStyle(String name, Type type, Stance stance)
	{
		this.name = name;
		this.type = type;
		this.stance = stance;
	}

	/** Whether this style casts the chosen spell instead of using the weapon itself. */
	public boolean isAutocast()
	{
		return stance == Stance.AUTOCAST || stance == Stance.DEFENSIVE_AUTOCAST;
	}

	@Override
	public String toString()
	{
		return name + " (" + type.name().toLowerCase() + ", " + stance.name().toLowerCase().replace('_', ' ') + ")";
	}

	/** Short constructor for the style tables below. */
	private static CombatStyle s(String name, Type t, Stance st)
	{
		return new CombatStyle(name, t, st);
	}

	/**
	 * Attack styles for a weapon category, from the OSRS Wiki. Defensive / longrange styles are left out
	 * because they never give more damage than the other styles.
	 */
	public static List<CombatStyle> forCategory(String category)
	{
		Type st = Type.STAB, sl = Type.SLASH, cr = Type.CRUSH, ra = Type.RANGED, ma = Type.MAGIC;
		Stance acc = Stance.ACCURATE, agg = Stance.AGGRESSIVE, con = Stance.CONTROLLED, rap = Stance.RAPID;
		List<CombatStyle> l = new ArrayList<>();
		switch (category.toLowerCase())
		{
			case "2h sword":
				l.add(s("Chop", sl, acc));
				l.add(s("Slash", sl, agg));
				l.add(s("Smash", cr, agg));
				break;
			case "axe":
				l.add(s("Chop", sl, acc));
				l.add(s("Hack", sl, agg));
				l.add(s("Smash", cr, agg));
				break;
			case "banner":
				l.add(s("Lunge", st, acc));
				l.add(s("Swipe", sl, agg));
				l.add(s("Pound", cr, con));
				break;
			case "bladed staff":
				l.add(s("Jab", st, acc));
				l.add(s("Swipe", sl, agg));
				l.add(s("Spell", ma, Stance.AUTOCAST));
				break;
			case "staff":
				l.add(s("Bash", cr, acc));
				l.add(s("Pound", cr, agg));
				l.add(s("Spell", ma, Stance.AUTOCAST));
				break;
			case "bow":
			case "crossbow":
			case "thrown":
			case "blaster":
				l.add(s("Accurate", ra, acc));
				l.add(s("Rapid", ra, rap));
				break;
			case "chinchompas":
				l.add(s("Medium fuse", ra, rap));
				break;
			case "bludgeon":
				l.add(s("Pound", cr, agg));
				break;
			case "blunt":
				l.add(s("Pound", cr, acc));
				l.add(s("Pummel", cr, agg));
				break;
			case "polestaff":
				l.add(s("Bash", cr, acc));
				l.add(s("Pound", cr, agg));
				break;
			case "bulwark":
				l.add(s("Pummel", cr, acc));
				break;
			case "claw":
			case "slash sword":
				l.add(s("Chop", sl, acc));
				l.add(s("Slash", sl, agg));
				l.add(s("Lunge", st, con));
				break;
			case "dagger":
			case "stab sword":
				l.add(s("Stab", st, acc));
				l.add(s("Lunge", st, agg));
				l.add(s("Slash", sl, agg));
				break;
			case "multi-melee":
				l.add(s("Poke", st, acc));
				l.add(s("Slash", sl, agg));
				l.add(s("Pound", cr, agg));
				break;
			case "partisan":
				l.add(s("Stab", st, acc));
				l.add(s("Lunge", st, agg));
				l.add(s("Pound", cr, agg));
				break;
			case "pickaxe":
				l.add(s("Spike", st, acc));
				l.add(s("Impale", st, agg));
				l.add(s("Smash", cr, agg));
				break;
			case "polearm":
				l.add(s("Jab", st, con));
				l.add(s("Swipe", sl, agg));
				break;
			case "powered staff":
			case "powered wand":
			case "powered book":
				l.add(s("Accurate", ma, acc));
				break;
			case "salamander":
				l.add(s("Scorch", sl, agg));
				l.add(s("Flare", ra, rap));
				// defensive, but it's the only style that uses magic
				l.add(s("Blaze", ma, Stance.DEFENSIVE));
				break;
			case "spiked":
				l.add(s("Pound", cr, acc));
				l.add(s("Pummel", cr, agg));
				l.add(s("Spike", st, con));
				break;
			case "scythe":
				l.add(s("Reap", sl, acc));
				l.add(s("Chop", sl, agg));
				l.add(s("Jab", cr, agg));
				break;
			case "spear":
				l.add(s("Lunge", st, con));
				l.add(s("Swipe", sl, con));
				l.add(s("Pound", cr, con));
				break;
			case "whip":
				l.add(s("Flick", sl, acc));
				l.add(s("Lash", sl, con));
				break;
			case "flail":
				l.add(s("Chop", sl, acc));
				l.add(s("Slash", sl, agg));
				break;
			case "extending chain mace":
				l.add(s("Thrust", cr, acc));
				l.add(s("Thrust", cr, agg));
				l.add(s("Smash", cr, agg));
				break;
			case "gun":
				l.add(s("Kick", cr, agg));
				break;
			default: // unarmed and anything unknown
				l.add(s("Punch", cr, acc));
				l.add(s("Kick", cr, agg));
				break;
		}
		return l;
	}
}
