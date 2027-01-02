package com.bisfinder.data;

import com.bisfinder.calc.Target;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Getter;

/** Loads the bundled monster and equipment data. */
public final class GameData
{
	/** The monster list, with variants that have identical stats merged into one entry (see {@link #mergeIdentical}). */
	@Getter
	private final List<Monster> monsters;
	private final Map<Integer, Equip> equipment = new HashMap<>();
	private final Map<Integer, Integer> aliases;
	private final Map<String, Equip> byName = new HashMap<>();
	/** Variant suffixes whose items share their base item's stats (ornament kits, locked, Deadman, ...). */
	private static final String[] VARIANT_SUFFIXES = {" (or)", " (l)", " (deadman)", " (cr)", " (g)", " (t)", " (h1)",
		" (h2)", " (h3)", " (h4)", " (h5)", " (Last Man Standing)"};

	/** Loads the bundled monster, item and alias data. */
	public GameData(Gson gson)
	{
		monsters = mergeIdentical(gson, read(gson, "monsters.json", new TypeToken<List<Monster>>()
		{
		}.getType()));
		addMinions();
		for (Monster m : monsters)
		{
			if (m.th != null)
			{
				m.then = monsters.stream().filter(o -> o.n.equals(m.n) && o.v.equals(m.th)).findFirst().orElseThrow(IllegalStateException::new);
				m.then.later = true;
			}
		}
		List<Equip> items = read(gson, "equipment.json", new TypeToken<List<Equip>>()
		{
		}.getType());
		for (Equip e : items)
		{
			equipment.put(e.id, e);
			byName.putIfAbsent(e.n, e);
		}
		// mark everything a weapon can fire, so it can be told apart from blessings and the like
		for (Equip e : items)
		{
			if (e.am != null)
			{
				for (int id : e.am)
				{
					Equip ammo = equipment.get(id);
					if (ammo != null)
					{
						ammo.fired = true;
					}
				}
			}
		}
		// a few bow / crossbow variants (recolours, ornament kits, Deadman, Karil's degrade levels) come without their ammo
		// list, which would make them fire nothing: give them their base item's ("Rune crossbow (or)" -> "Rune crossbow")
		Map<String, int[]> ammoByName = new HashMap<>();
		for (Equip e : items)
		{
			if (e.am != null && e.am.length > 0)
			{
				ammoByName.putIfAbsent(e.n, e.am);
			}
		}
		for (Equip e : items)
		{
			if ((e.am == null || e.am.length == 0) && ("Bow".equals(e.c) || "Crossbow".equals(e.c)))
			{
				int[] am = ammoByName.get(e.n.replaceAll("\\s*\\([^)]*\\)\\s*$", ""));
				if (am != null)
				{
					e.am = am;
				}
			}
		}
		aliases = read(gson, "aliases.json", new TypeToken<Map<Integer, Integer>>()
		{
		}.getType());
	}

	/** Bosses whose versions are the same fight: before and after a quest, or only another look. */
	private static final Set<String> SAME_BOSS = new HashSet<>(Arrays.asList("Brutus", "Demonic Brutus", "Dagon'hai Monk", "Me"));

	/** Variant labels joined like "Post-quest / Quest" are only used up to this length. */
	private static final int MAX_JOINED_LABEL = 30;

	/**
	 * Monsters that attack you along with a boss, where the OSRS Wiki says how long they're there.
	 *
	 * Sarachnis calls a melee and a magic spawn at 66% of her HP, and again at 33%. Left alone they stay until she dies
	 * (OSRS Wiki), so each kind is there for 66% + 33% of the kill.
	 */
	private void addMinions()
	{
		Monster sarachnis = byMonsterId(8713);
		Monster melee = byMonsterId(8714);
		Monster magic = byMonsterId(8715);
		if (sarachnis != null && melee != null && magic != null)
		{
			sarachnis.minions = Arrays.asList(new Monster.Minion(melee, 0.99), new Monster.Minion(magic, 0.99));
			sarachnis.minionNote = "her spawns, left alive: a melee and a magic one from 66% HP, and again from 33%";
			// a spec saves the same time whenever it's used, but all four spawns are only there at the end
			sarachnis.specTip = "Use it below 33% HP, once her last spawns are out: you tank all four for less time";
		}
		// the God Wars bodyguards fight on until their general is dead
		String guards = "the three bodyguards, alive for the whole kill";
		minions("General Graardor", guards, 1, "Sergeant Strongstack", "Sergeant Steelwill", "Sergeant Grimspike");
		minions("K'ril Tsutsaroth", guards, 1, "Tstanon Karlak", "Zakl'n Gritch", "Balfrug Kreeyath");
		minions("Commander Zilyana", guards, 1, "Starlight", "Growler", "Bree");
		minions("Kree'arra", guards, 1, "Flight Kilisa", "Wingman Skree", "Flockleader Geerin");
		minions("Kraken", "the four tentacles, left alive", 4, "Enormous Tentacle");
	}

	/** Adds these monsters to a boss's fight, each there {@code present} times for the whole kill. */
	private void minions(String boss, String note, double present, String... names)
	{
		List<Monster.Minion> out = new ArrayList<>();
		for (String name : names)
		{
			for (Monster m : monsters)
			{
				if (m.n.equals(name) && m.ak != null)
				{
					out.add(new Monster.Minion(m, present));
					break;
				}
			}
		}
		for (Monster m : monsters)
		{
			if (m.n.equals(boss) && m.ak != null)
			{
				m.minions = out;
				m.minionNote = note;
			}
		}
	}

	/**
	 * The entry for a monster seen in the game: by its id, a variant merged into an entry included, or else by its name and
	 * combat level, as the data has one id for monsters that come in several looks. Null if there's none.
	 */
	public Monster forNpc(int id, String name, int level)
	{
		Monster byName = null;
		for (Monster m : monsters)
		{
			if (m.hasId(id))
			{
				return m;
			}
			if (m.n.equals(name) && (byName == null || (byName.lvl != level && m.lvl == level)))
			{
				byName = m;
			}
		}
		return byName;
	}

	private Monster byMonsterId(int id)
	{
		return monsters.stream().filter(m -> m.id == id).findFirst().orElse(null);
	}

	/**
	 * Merges variants of a monster whose data is identical apart from id and version (e.g. Wyrm "Idle" / "Attacking"),
	 * so the list only shows variants that really differ. The first variant stays as the entry, with a shorter
	 * {@link Monster#label} and the saved keys of all of them. Variants are only merged when their special rules match
	 * too ({@link Target#ruleKey}), and Wilderness / non-Wilderness variants never are. Nor are a boss's: its versions are
	 * phases or modes, which play differently even when their stats match, apart from a few {@link #SAME_BOSS} ones.
	 */
	private static List<Monster> mergeIdentical(Gson gson, List<Monster> all)
	{
		Map<String, List<Monster>> groups = new LinkedHashMap<>();
		Map<String, Integer> perName = new HashMap<>();
		for (Monster m : all)
		{
			if (m.po != null)
			{
				continue; // can't be damaged: listed as the version it belongs to, below
			}
			perName.merge(m.n, 1, Integer::sum);
			String rules = Target.ruleKey(m);
			String key;
			if (rules.startsWith("own:"))
			{
				key = rules;
			}
			else if (m.bo && !SAME_BOSS.contains(m.n))
			{
				key = "boss:" + m.n + "|" + m.key();
			}
			else
			{
				boolean wild = m.wildernessOnly();
				int id = m.id;
				String v = m.v;
				m.id = 0;
				m.v = null;
				key = gson.toJson(m) + "|" + wild + "|" + rules;
				m.id = id;
				m.v = v;
			}
			groups.computeIfAbsent(key, k -> new ArrayList<>()).add(m);
		}
		List<Monster> out = new ArrayList<>(groups.size());
		for (List<Monster> group : groups.values())
		{
			Monster first = group.get(0);
			if (group.size() > 1)
			{
				first.mergedKeys = new ArrayList<>();
				List<String> labels = new ArrayList<>();
				for (Monster m : group)
				{
					first.mergedKeys.add(m.key());
					labels.add(m.v == null ? "" : m.v);
				}
				first.label = group.size() == perName.get(first.n) ? "" : mergedLabel(labels);
			}
			out.add(first);
		}
		for (Monster m : all)
		{
			if (m.po != null)
			{
				Monster listed = out.stream().filter(o -> o.n.equals(m.n) && m.po.equals(o.v)).findFirst()
					.orElseThrow(() -> new IllegalStateException("No " + m.n + " (" + m.po + ")"));
				if (listed.replacedKeys == null)
				{
					listed.replacedKeys = new ArrayList<>();
				}
				listed.replacedKeys.add(m.key());
			}
		}
		return out;
	}

	/** A short label for some merged variants: "Post-quest / Quest", or their shared start ("Task only"). */
	private static String mergedLabel(List<String> labels)
	{
		String joined = String.join(" / ", labels);
		if (joined.length() <= MAX_JOINED_LABEL)
		{
			return joined;
		}
		String prefix = labels.get(0);
		for (String l : labels)
		{
			int i = 0;
			while (i < prefix.length() && i < l.length() && prefix.charAt(i) == l.charAt(i))
			{
				i++;
			}
			prefix = prefix.substring(0, i);
		}
		// cut back to a word boundary ("Level 10 (A" -> "Level 10 (") unless a whole label is shared
		if (!labels.contains(prefix))
		{
			int cut = -1;
			for (char c : new char[]{' ', ',', '(', '/', '-'})
			{
				cut = Math.max(cut, prefix.lastIndexOf(c));
			}
			prefix = cut < 0 ? "" : prefix.substring(0, cut + 1);
		}
		// the shared start once, then the rest of each: "Phase 1 / 2 / 3 (stage 1)", "Task only, 1 / 2 / 3"
		if (!prefix.isEmpty() && !labels.contains(prefix))
		{
			List<String> rests = new ArrayList<>();
			for (String l : labels)
			{
				rests.add(l.substring(prefix.length()));
			}
			String compressed = prefix + String.join(" / ", rests);
			if (compressed.length() <= MAX_JOINED_LABEL)
			{
				return compressed;
			}
		}
		// otherwise just the shared start, without trailing separators ("Level 10 (" -> "Level 10")
		prefix = prefix.replaceAll("[\\s,(/-]+$", "").trim();
		return prefix.isEmpty() ? labels.get(0) + " +" + (labels.size() - 1) : prefix;
	}

	/** Reads one of the bundled JSON files. */
	private static <T> T read(Gson gson, String file, Type type)
	{
		try (InputStream in = GameData.class.getResourceAsStream("/com/bisfinder/" + file);
			Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			return gson.fromJson(reader, type);
		}
		catch (Exception e)
		{
			throw new IllegalStateException("Couldn't load " + file, e);
		}
	}

	/** Every kind of dart a blowpipe can be loaded with (poisoned ones can't). */
	public List<Equip> blowpipeDarts()
	{
		return equipment.values().stream().filter(e -> e.n.endsWith(" dart") && "Unpoisoned".equals(e.v)).collect(Collectors.toList());
	}

	/** Stats for an item id, falling back to its base item for cosmetic variants. Null if not equipment. */
	public Equip item(int itemId)
	{
		Equip e = equipment.get(itemId);
		if (e == null)
		{
			Integer base = aliases.get(itemId);
			if (base != null)
			{
				e = equipment.get(base);
			}
		}
		return e;
	}

	/**
	 * An item we know by name, for new item ids of an existing item (a new recolour, ornament or locked variant).
	 * Tries the exact name first, then the name without a variant suffix such as " (or)". Null if unknown.
	 */
	public Equip byName(String name)
	{
		if (name == null)
		{
			return null;
		}
		Equip e = byName.get(name);
		if (e != null)
		{
			return e;
		}
		for (String suffix : VARIANT_SUFFIXES)
		{
			if (name.endsWith(suffix))
			{
				return byName.get(name.substring(0, name.length() - suffix.length()));
			}
		}
		return null;
	}

	/** The charged version of an uncharged / inactive item, or the item itself. */
	public Equip charged(Equip e)
	{
		if (e.ch != null)
		{
			Equip c = equipment.get(e.ch);
			if (c != null)
			{
				return c;
			}
		}
		return e;
	}
}
