package com.bisfinder.data;

import java.util.Map;

/**
 * Stats for one item, as stored in equipment.json (generated from the OSRS Wiki DPS calculator data).
 * Field names are short to keep the bundled JSON small.
 */
public final class Equip
{
	/** Item id. */
	public int id;
	/** Item name. */
	public String n;
	/** Canonical name: cosmetic / locked / imbued-variant recolours share their base item's name. */
	public String cn;
	/** Version, e.g. "Charged", "Uncharged", "Inactive". */
	public String v;
	/** Wiki slot name: head, cape, neck, weapon, body, shield, legs, hands, feet, ring, ammo. */
	public String s;
	/** Weapon category, e.g. "Bow", "Powered Staff". */
	public String c;
	/** Attack speed in ticks (weapons). */
	public int sp;
	/** 1 if two-handed. */
	public int h;
	/** Attack bonuses: stab, slash, crush, magic, ranged. */
	public int[] o;
	/** Other bonuses: melee strength, ranged strength, magic damage (tenths of a percent), prayer. */
	public int[] b;
	/** Defence bonuses: stab, slash, crush, magic, ranged. */
	public int[] d;
	/** Id of the charged version, for uncharged / inactive items. */
	public Integer ch;
	/** For ranged weapons that fire ammo: the ammo ids it accepts (empty = uses no ammo). */
	public int[] am;
	/** Levels needed to wear it, by skill ("Attack"). Empty for none, null when the wiki doesn't say. */
	public Map<String, Integer> rq;
	/** Quests to finish, and quests to have started, before you can wear it (null for none). */
	public String[] qs;
	public String[] qb;
	/**
	 * True for an item missing from the bundled data whose stats came from RuneLite instead (a new release):
	 * its bonuses count, but any special effect isn't modelled until the data is updated.
	 */
	public transient boolean fromRuneLite;
	/** True when some weapon fires this item (set when the data is loaded). */
	public transient boolean fired;

	/** A copy with the same stats but no name, so none of its effects: shows what the effects are worth. */
	public Equip plain()
	{
		Equip e = new Equip();
		e.id = -1;
		e.n = "";
		e.v = v;
		e.s = s;
		e.c = c;
		e.sp = sp;
		e.h = h;
		e.o = o;
		e.b = b;
		e.d = d;
		e.am = am;
		return e;
	}

	/** Canonical name (base item for recolours and variants), used for effect checks. */
	public String name()
	{
		return cn != null ? cn : n;
	}

	/**
	 * Whether the item only works in PvP areas or modes, so it's no use against monsters: Bounty Hunter "(bh)" gear, Vesta's
	 * blighted longsword, and Deadman Mode's own gear. "(Deadman)" items are ornamented normal items and work everywhere.
	 */
	public boolean pvpOnly()
	{
		if (n == null)
		{
			return false;
		}
		String lower = n.toLowerCase();
		return lower.contains("(bh)") || lower.contains("(deadman mode)") || lower.startsWith("vesta's blighted longsword")
			|| lower.matches("starter (sword|bow|staff|cape)");
	}

	/** Version ("Charged", "Inactive", ...), or "" if none. */
	public String version()
	{
		return v == null ? "" : v;
	}

	/** Weapon category, or "" for non-weapons. */
	public String category()
	{
		return c == null ? "" : c;
	}

	/** Whether the item uses both hands (blocks the shield slot). */
	public boolean twoHanded()
	{
		return h == 1;
	}

	/** Attack bonuses, by type. */
	public int stab()
	{
		return o[0];
	}

	public int slash()
	{
		return o[1];
	}

	public int crush()
	{
		return o[2];
	}

	public int magic()
	{
		return o[3];
	}

	public int ranged()
	{
		return o[4];
	}

	/** Melee strength bonus. */
	public int str()
	{
		return b[0];
	}

	/** Ranged strength bonus. */
	public int rangedStr()
	{
		return b[1];
	}

	/** Magic damage bonus in tenths of a percent (50 = +5%). */
	public int magicDmg()
	{
		return b[2];
	}

	/** Prayer bonus. */
	public int prayer()
	{
		return b[3];
	}

	/**
	 * Whether this is ammo meant to be fired (arrows, bolts, javelins, darts, ...) rather than something worn in the ammo
	 * slot for its own bonus, like a blessing.
	 */
	public boolean firedAmmo()
	{
		String lower = n == null ? "" : n.toLowerCase();
		return fired || lower.matches(".*\\b(arrows?|bolts?|javelins?|darts?|grapple|rack)\\b.*");
	}

	/** Defence bonus by index: 0 stab, 1 slash, 2 crush, 3 magic, 4 ranged. */
	public int defence(int index)
	{
		return d == null ? 0 : d[index];
	}
}
