package com.bisfinder.ui;

import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Slots;
import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SlotOverridePanelTest
{
	private static final int DRAGON_DART = 11230;
	private static final int POISONED_DRAGON_DART = 11234;
	private static final int RUNE_DART = 811;
	private static final int TOXIC_BLOWPIPE = 12926;

	@Test
	public void dartsInsideABlowpipeCanBePicked()
	{
		GameData data = new GameData(new Gson());
		List<Gear> owned = new ArrayList<>();
		for (int id : new int[]{TOXIC_BLOWPIPE, RUNE_DART, POISONED_DRAGON_DART})
		{
			Equip e = data.item(id);
			owned.add(new Gear(id, e.n, e));
		}
		for (Equip dart : data.blowpipeDarts())
		{
			if (dart.id != RUNE_DART)
			{
				owned.add(Gear.maybeLoaded(dart));
			}
		}
		SlotOverridePanel panel = new SlotOverridePanel();
		// a saved choice is applied once the items are known, and it's what gets saved again
		panel.setPendingLocks(Collections.singletonMap(Slots.DARTS, DRAGON_DART));
		panel.setOwned(owned);
		assertEquals(DRAGON_DART, panel.locks().get(Slots.DARTS).stats.id);
		assertTrue(panel.locks().get(Slots.DARTS).maybeLoaded);
		assertEquals(DRAGON_DART, (int) panel.lockIds().get(Slots.DARTS));
		panel.reset();
		assertTrue(panel.locks().isEmpty());
		// your own darts, not the "if loaded" kind
		panel.setPendingLocks(Collections.singletonMap(Slots.DARTS, RUNE_DART));
		panel.setOwned(owned);
		assertFalse(panel.locks().get(Slots.DARTS).maybeLoaded);
		// poisoned darts can't be loaded, so there's nothing to pick
		panel.reset();
		panel.setPendingLocks(Collections.singletonMap(Slots.DARTS, POISONED_DRAGON_DART));
		panel.setOwned(owned);
		assertNull(panel.locks().get(Slots.DARTS));
	}
}
