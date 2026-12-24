package com.bisfinder;

import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Optimizer;
import com.bisfinder.calc.Slots;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.util.List;

/**
 * Turns a result into the text the Inventory Setups plugin imports ("Import" → paste): the worn gear as its equipment
 * and the carried items (spec weapons, weapon switch) as its inventory. The format is Inventory Setups' own export
 * format: {"setup": {name, inv[28], eq[14], hc, ...}, "layout": []}, with null for empty slots.
 */
public final class SetupExport
{
	private static final int INVENTORY_SLOTS = 28;
	/** Inventory Setups' default highlight colour (red), written the way RuneLite's Gson writes a java.awt.Color. */
	private static final int HIGHLIGHT_RGB = 0xFFFF0000;

	private SetupExport()
	{
	}

	/** The Inventory Setups import text for this result, named {@code name}. */
	public static String inventorySetups(Gson gson, String name, String notes, Optimizer.Result r)
	{
		JsonArray eq = new JsonArray();
		Gear[] worn = r.worn();
		for (int slot = 0; slot < Slots.COUNT; slot++)
		{
			eq.add(item(worn[slot]));
		}
		JsonArray inv = new JsonArray();
		List<Gear> carried = r.carried();
		for (int i = 0; i < INVENTORY_SLOTS; i++)
		{
			inv.add(item(i < carried.size() ? carried.get(i) : null));
		}
		JsonObject colour = new JsonObject();
		colour.addProperty("value", HIGHLIGHT_RGB);
		colour.addProperty("falpha", 0.0f);

		JsonObject setup = new JsonObject();
		setup.addProperty("name", name);
		setup.add("inv", inv);
		setup.add("eq", eq);
		setup.add("hc", colour);
		setup.addProperty("notes", notes);
		if (worn[Slots.WEAPON] != null)
		{
			setup.addProperty("iId", worn[Slots.WEAPON].displayId);
		}
		JsonObject portable = new JsonObject();
		portable.add("setup", setup);
		portable.add("layout", new JsonArray());
		return gson.toJson(portable);
	}

	/** One slot: {"id": item id}, or null when empty. */
	private static JsonElement item(Gear g)
	{
		if (g == null)
		{
			return JsonNull.INSTANCE;
		}
		JsonObject o = new JsonObject();
		o.addProperty("id", g.displayId);
		return o;
	}
}
