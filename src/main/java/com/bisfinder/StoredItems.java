package com.bisfinder;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.client.events.PluginMessage;

/**
 * Items kept outside the bank (STASH units, the player's house, a grave, ...), as tracked by the "Dude, Where's My Stuff?"
 * plugin. It answers a "storages-request" message with a "storages-response", version 1. Without that plugin there's no
 * answer, and nothing changes.
 */
final class StoredItems
{
	private static final String NAMESPACE = "dudewheresmystuff";
	private static final String REQUEST = "storages-request";
	private static final String RESPONSE = "storages-response";
	private static final String SOURCE = "BIS Finder";
	private static final int VERSION = 1;
	/** Kinds of storage that can hold gear. The bank, group storage and worn gear aren't taken from there. */
	private static final Set<String> KINDS = new HashSet<>(Arrays.asList("carryable", "stash", "poh", "death", "sailing"));
	/** What you carry or wear is read from the game; what's on show in a house may not be yours to take. */
	private static final Set<String> SKIPPED = new HashSet<>(Arrays.asList("Inventory", "Equipment", "Menagerie", "Cape Hanger",
		"Boss Lair Display"));

	private StoredItems()
	{
	}

	/** Asks for the storages. */
	static PluginMessage request()
	{
		return new PluginMessage(NAMESPACE, REQUEST, Collections.singletonMap("source", SOURCE));
	}

	/** Item id -> where it's stored, from an answer meant for this plugin. Null for any other message. */
	static Map<Integer, String> read(PluginMessage message)
	{
		Map<String, Object> data = message.getData();
		if (!NAMESPACE.equals(message.getNamespace()) || !RESPONSE.equals(message.getName()) || data == null
			|| !SOURCE.equals(data.get("target")) || !(data.get("version") instanceof Number)
			|| ((Number) data.get("version")).intValue() != VERSION || !(data.get("storages") instanceof List))
		{
			return null;
		}
		Map<Integer, String> places = new LinkedHashMap<>();
		for (Object o : (List<?>) data.get("storages"))
		{
			if (!(o instanceof Map))
			{
				continue;
			}
			Map<?, ?> storage = (Map<?, ?>) o;
			String kind = String.valueOf(storage.get("category"));
			String name = String.valueOf(storage.get("name"));
			if (!KINDS.contains(kind) || SKIPPED.contains(name) || !(storage.get("items") instanceof List))
			{
				continue;
			}
			for (Object i : (List<?>) storage.get("items"))
			{
				Object id = i instanceof Map ? ((Map<?, ?>) i).get("id") : null;
				Object quantity = i instanceof Map ? ((Map<?, ?>) i).get("quantity") : null;
				if (id instanceof Number && quantity instanceof Number && ((Number) quantity).longValue() > 0)
				{
					places.putIfAbsent(((Number) id).intValue(), place(kind, name));
				}
			}
		}
		return places;
	}

	/** "STASH unit: Varrock Museum", "your house: Armour Case", "Grave". */
	private static String place(String kind, String name)
	{
		return kind.equals("stash") ? "STASH unit: " + name : kind.equals("poh") ? "your house: " + name : name;
	}
}
