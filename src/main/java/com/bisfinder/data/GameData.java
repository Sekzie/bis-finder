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
		}
		aliases = read(gson, "aliases.json", new TypeToken<Map<Integer, Integer>>()
		{
		}.getType());
	}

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
