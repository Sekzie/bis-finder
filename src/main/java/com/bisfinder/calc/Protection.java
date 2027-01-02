package com.bisfinder.calc;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gear some monsters can't be fought safely without: a mirror shield for basilisks, earmuffs for banshees, a shield against
 * a wyvern's icy breath. From the monsters' OSRS Wiki pages.
 */
final class Protection
{
	final int slot;
	/** Any of these protects (canonical names). */
	final List<String> items;
	/** "a mirror shield or V's shield": for "You need ...". */
	private final String what;
	/** What happens without it: "its gaze drains your stats and hits hard". */
	private final String why;

	private Protection(int slot, String what, String why, String... items)
	{
		this.slot = slot;
		this.what = what;
		this.why = why;
		this.items = Collections.unmodifiableList(Arrays.asList(items));
	}

	private static final Map<String, Protection> NEEDED = new HashMap<>();

	static
	{
		String helm = "Slayer helmet";
		String imbued = "Slayer helmet (i)";
		add(new Protection(Slots.SHIELD, "a mirror shield or V's shield", "its gaze drains your stats and hits hard", "Mirror shield", "V's shield"),
			"Basilisk", "Basilisk Knight", "Basilisk Sentinel", "Monstrous basilisk", "Cockatrice", "Cockathrice", "Moonlight Cockatrice",
			"Basilisk (The Fremennik Exiles)", "Monstrous Basilisk (The Fremennik Exiles)", "Basilisk Youngling");
		add(new Protection(Slots.SHIELD, "an elemental, mind, dragonfire or ancient wyvern shield (or a dragonfire ward)",
				"its icy breath hits very hard and freezes you", "Elemental shield", "Mind shield", "Dragonfire shield", "Dragonfire ward",
				"Ancient wyvern shield"),
			"Skeletal Wyvern", "Long-tailed Wyvern", "Spitting Wyvern", "Taloned Wyvern", "Ancient Wyvern");
		add(new Protection(Slots.HEAD, "earmuffs or a Slayer helmet", "its scream drains your stats", "Earmuffs", helm, imbued),
			"Banshee", "Twisted Banshee", "Screaming banshee", "Screaming twisted banshee", "Ancient Banshee");
		add(new Protection(Slots.HEAD, "a nose peg or Slayer helmet", "its smell always hits and drains your stats", "Nose peg", helm, imbued),
			"Aberrant spectre", "Deviant spectre", "Abhorrent spectre", "Repugnant spectre");
		add(new Protection(Slots.HEAD, "a facemask or Slayer helmet", "its dust or smoke hits you every time and drains your stats", "Facemask", helm,
			imbued), "Dust devil", "Choke devil", "Smoke devil", "Nuclear smoke devil", "Thermonuclear smoke devil");
		add(new Protection(Slots.HEAD, "a spiny helmet or Slayer helmet", "it grabs you without one", "Spiny helmet", helm, imbued), "Wall beast");
		add(new Protection(Slots.HEAD, "reinforced goggles or a Slayer helmet", "you can't kill it without them", "Reinforced goggles", helm, imbued),
			"Sourhog");
		add(new Protection(Slots.HEAD, "reinforced goggles", "it spits at you for up to 30 without them", "Reinforced goggles"), "Sourhog (A Porcine of Interest)");
		add(new Protection(Slots.SHIELD, "a lit bug lantern", "nothing hurts these bugs without one", "Bug lantern"), "Harpie Bug Swarm");
		add(new Protection(Slots.FEET, "insulated boots", "its shocks hit much harder without them", "Insulated boots"), "Killerwatt");
		add(new Protection(Slots.HANDS, "slayer gloves", "it diseases and damages you without them", "Slayer gloves"), "Fever spider");
		add(new Protection(Slots.CAPE, "a tortugan shield", "its attacks are devastating without one", "Tortugan shield"), "Shellbane gryphon",
			"Dire gryphon");
	}

	/** The Karuulm Slayer Dungeon's floor burns you without these, until you finish the elite Kourend & Kebos diary. */
	private static final Protection HOT_FLOOR = new Protection(Slots.FEET, "boots of stone, boots of brimstone or granite boots",
		"the Karuulm dungeon's floor burns you, until you finish the elite Kourend & Kebos diary", "Boots of stone", "Boots of Brimstone",
		"Boots of brimstone", "Granite boots");
	private static final List<String> KARUULM = Arrays.asList("Wyrm", "Shadow Wyrm", "Drake", "Guardian Drake", "Hydra", "Colossal Hydra",
		"Alchemical Hydra", "Sulphur Lizard");

	/** Up close, these burning warriors make you drop your weapon. From a distance they can't. */
	private static final Protection DISARMS = new Protection(Slots.HANDS, "ice gloves", "he takes your weapon out of your hands without them",
		"Ice gloves", "Smiths gloves (i)");
	private static final List<String> BURNING = Arrays.asList("Fareed", "Fareed (Nightmare Zone)", "Flambeed", "Flambeed (Nightmare Zone)");

	/** Zulrah's snakelings have 1 health, so hitting you once kills them: what the wiki, and Balanced, want in the ring slot. */
	private static final Protection RECOIL = new Protection(Slots.RING, "a ring of recoil or a ring of suffering with recoil",
		"recoil kills the snakelings, which have 1 health", "Ring of suffering (i)", "Ring of suffering", "Ring of recoil");

	/** Cave horrors' howl always takes a tenth of your health, unless you wear this or pray against melee. */
	private static final Protection HOWL = new Protection(Slots.NECK, "a witchwood icon (or Protect from Melee)",
		"its howl hits you every time", "Witchwood icon");

	private static void add(Protection p, String... monsters)
	{
		for (String m : monsters)
		{
			NEEDED.put(m, p);
		}
	}

	/**
	 * What this player needs to wear against this monster with this overhead prayer, or null. Skeletal Wyverns' breath only reaches you up close: the
	 * wiki's ranged and magic setups for them go without a shield.
	 */
	static Protection against(Target t, PlayerSetup p, Optimizer.Group group, DefenceCalc.Protect prayer, Optimizer.Goal goal)
	{
		if (t.name.equals("Zulrah"))
		{
			return goal == Optimizer.Goal.BALANCED ? RECOIL : null;
		}
		if (t.name.equals("Cave horror") || t.name.equals("Cave abomination"))
		{
			return prayer == DefenceCalc.Protect.AUTO || prayer == DefenceCalc.Protect.MELEE ? null : HOWL;
		}
		if (BURNING.contains(t.name))
		{
			return group == Optimizer.Group.MELEE ? DISARMS : null;
		}
		if (t.name.equals("Skeletal Wyvern") && group != Optimizer.Group.MELEE)
		{
			return null;
		}
		return !p.karuulmSafe && KARUULM.contains(t.name) ? HOT_FLOOR : NEEDED.get(t.name);
	}

	boolean protects(Gear g)
	{
		return g != null && items.contains(g.name());
	}

	/** Why the item worn was picked. */
	String reason(Gear worn)
	{
		return worn.displayName + ": needed here, as " + why;
	}

	/** What to say when nothing worn protects. */
	String missing(boolean owned)
	{
		return "You need " + what + " here: " + why + "." + (owned ? "" : " You don't seem to own any.");
	}
}
