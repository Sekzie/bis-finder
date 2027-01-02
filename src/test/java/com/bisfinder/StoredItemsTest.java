package com.bisfinder;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.client.events.PluginMessage;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class StoredItemsTest
{
	private static Map<String, Object> storage(String kind, String name, int... ids)
	{
		Map<String, Object> s = new HashMap<>();
		s.put("category", kind);
		s.put("name", name);
		s.put("lastUpdated", 5L);
		s.put("items", Arrays.stream(ids).mapToObj(id -> Map.of("id", (Object) id, "quantity", (Object) 1L))
			.collect(java.util.stream.Collectors.toList()));
		return s;
	}

	private static PluginMessage answer(Object target, Object version, List<?> storages)
	{
		Map<String, Object> data = new HashMap<>();
		data.put("source", "Dude, Where's My Stuff?");
		data.put("target", target);
		data.put("version", version);
		data.put("storages", storages);
		return new PluginMessage("dudewheresmystuff", "storages-response", data);
	}

	@Test
	public void readsGearStoredOutsideTheBank()
	{
		Map<Integer, String> places = StoredItems.read(answer("BIS Finder", 1, Arrays.asList(storage("poh", "Armour Case", 8839),
			storage("stash", "Warriors' Guild", 4151), storage("death", "Grave", 11832, 8839), storage("world", "Bank", 1),
			storage("world", "Group Storage", 2), storage("poh", "Menagerie", 3), storage("carryable", "Equipment", 4), "junk")));
		assertEquals(Map.of(8839, "your house: Armour Case", 4151, "STASH unit: Warriors' Guild", 11832, "Grave"), places);
	}

	@Test
	public void ignoresEveryOtherMessage()
	{
		assertNull("meant for another plugin", StoredItems.read(answer("Loadout Lab", 1, Collections.emptyList())));
		assertNull("a version it doesn't know", StoredItems.read(answer("BIS Finder", 2, Collections.emptyList())));
		assertNull(StoredItems.read(answer("BIS Finder", 1, null)));
		assertNull("its own question", StoredItems.read(StoredItems.request()));
		assertNull(StoredItems.read(new PluginMessage("something", "else")));
		assertTrue(StoredItems.read(answer("BIS Finder", 1, Collections.emptyList())).isEmpty());
	}
}
