package com.bisfinder.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;

/** Loads the bundled monster and equipment data. */
public final class GameData
{
	@Getter
	private final List<Monster> monsters;
	private final Map<Integer, Equip> equipment = new HashMap<>();
	private final Map<Integer, Integer> aliases;
	private final Map<String, Equip> byName = new HashMap<>();
	/** Variant suffixes whose items share their base item's stats (ornament kits, locked, Deadman, ...). */
	private static final String[] VARIANT_SUFFIXES = {" (or)", " (l)", " (deadman)", " (cr)", " (bh)", " (g)", " (t)", " (h1)",
		" (h2)", " (h3)", " (h4)", " (h5)", " (Last Man Standing)"};

	/** Loads the bundled monster, item and alias data. */
	public GameData(Gson gson)
	{
		monsters = read(gson, "monsters.json", new TypeToken<List<Monster>>()
		{
		}.getType());
		List<Equip> items = read(gson, "equipment.json", new TypeToken<List<Equip>>()
		{
		}.getType());
		for (Equip e : items)
		{
			equipment.put(e.id, e);
			byName.putIfAbsent(e.n, e);
		}
		aliases = read(gson, "aliases.json", new TypeToken<Map<Integer, Integer>>()
		{
		}.getType());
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
