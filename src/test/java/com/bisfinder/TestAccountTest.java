package com.bisfinder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Optimizer;
import com.bisfinder.calc.PlayerSetup;
import com.bisfinder.calc.SpellsForTest;
import com.bisfinder.calc.Target;
import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import com.bisfinder.data.Monster;
import com.bisfinder.ui.BisFinderPanel;
import com.google.gson.Gson;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

/** The made-up accounts the developer client can use. */
public class TestAccountTest
{
	private static final GameData DATA = new GameData(new Gson());

	private static List<TestAccount> accounts()
	{
		List<TestAccount> out = new ArrayList<>();
		for (TestAccountConfig.Account a : TestAccountConfig.Account.values())
		{
			if (a.file != null)
			{
				out.add(TestAccount.read(a.file, DATA)); // fails on an item name that doesn't exist
			}
		}
		return out;
	}

	@Test
	public void betterAccountsKillFaster()
	{
		for (String boss : new String[]{"Sarachnis", "General Graardor", "Kree'arra", "Vorkath"})
		{
			Monster m = DATA.getMonsters().stream().filter(x -> x.n.equals(boss)).findFirst().orElseThrow(AssertionError::new);
			double before = 0;
			for (TestAccount a : accounts())
			{
				double best = 0;
				for (Optimizer.Group g : Optimizer.Group.values())
				{
					Optimizer.Result r = new Optimizer(gear(a), levels(a), new Target(m, null)).best(g);
					best = Math.max(best, r == null || r.eval == null ? 0 : r.eval.dps);
				}
				assertTrue(boss + ": " + best + " after " + before, best > before * 1.1);
				before = best;
			}
		}
	}

	/** A cheap, weak spec used to take a place on the planner's list from Dragon claws. */
	@Test
	public void worseSpecWeaponsNeverSlowThePlan()
	{
		TestAccount maxed = TestAccount.read("maxed.txt", DATA);
		List<String> worse = Arrays.asList("Dragon halberd", "Dragon longsword", "Dragon mace", "Dragon scimitar", "Saradomin sword");
		List<Gear> without = gear(maxed);
		without.removeIf(g -> worse.contains(g.name()));
		List<Gear> with = new ArrayList<>(without);
		for (String n : worse)
		{
			Equip e = DATA.byName(n);
			with.add(new Gear(e.id, e.n, e));
		}
		// super combat and Piety
		PlayerSetup boosted = levels(maxed);
		boosted.attack = boosted.strength = boosted.defence = 118;
		boosted.meleeAccuracyPct = 120;
		boosted.meleeStrengthPct = 123;
		for (String boss : new String[]{"The Maiden of Sugadinti (30% Health) (lvl 940)", "Sarachnis (lvl 318)", "Akkha (lvl 337)"})
		{
			Monster m = DATA.getMonsters().stream().filter(x -> x.levelName().equals(boss)).findFirst().orElseThrow(AssertionError::new);
			Optimizer.Result few = new Optimizer(without, boosted, new Target(m, null)).best(Optimizer.Group.MELEE);
			Optimizer.Result many = new Optimizer(with, boosted, new Target(m, null)).best(Optimizer.Group.MELEE);
			assertEquals(boss, few.specPlan.best.ttk, many.specPlan.best.ttk, 0.01);
		}
	}

	private static List<Gear> gear(TestAccount a)
	{
		List<Gear> out = new ArrayList<>();
		for (int id : a.items)
		{
			Equip e = DATA.item(id);
			if (e != null) // hearts aren't worn
			{
				out.add(new Gear(id, e.n, DATA.charged(e)));
			}
		}
		return out;
	}

	private static PlayerSetup levels(TestAccount a)
	{
		PlayerSetup p = new PlayerSetup();
		p.attack = a.level(Skill.ATTACK);
		p.strength = a.level(Skill.STRENGTH);
		p.defence = a.level(Skill.DEFENCE);
		p.ranged = a.level(Skill.RANGED);
		p.magic = p.baseMagic = a.level(Skill.MAGIC);
		return p;
	}

	/** Spells and the bolt bonus follow what the account has done, and the two spell settings can only turn them off. */
	@Test
	public void checksUnlocksByItself() throws Exception
	{
		for (String file : new String[]{"early.txt", "late.txt"})
		{
			boolean done = file.equals("late.txt");
			PlayerSetup p = setup(file, new BisFinderConfig()
			{
			});
			assertEquals(file, done, p.ancients);
			assertEquals(file, done, p.kingdomDivided);
			assertEquals(file, done, p.kandarinDiary);
		}
		PlayerSetup off = setup("late.txt", new BisFinderConfig()
		{
			@Override
			public boolean ancients()
			{
				return false;
			}
		});
		assertFalse(off.ancients);
		assertTrue(off.arceuus);
		assertTrue(SpellsForTest.arceuus(99, true).containsAll(Arrays.asList("Dark Demonbane", "Undead Grasp")));
		assertEquals("the two that don't need the quest", Arrays.asList("Inferior Demonbane", "Ghostly Grasp"), SpellsForTest.arceuus(99, false));
	}

	private static PlayerSetup setup(String file, BisFinderConfig config) throws Exception
	{
		Client real = (Client) Proxy.newProxyInstance(TestAccountTest.class.getClassLoader(), new Class<?>[]{Client.class}, (proxy, method, args) ->
			method.getReturnType() == int.class ? (Object) 0 : null);
		BisFinderPlugin plugin = new BisFinderPlugin();
		TestAccountPlugin.set(plugin, "client", TestAccountPlugin.pretend(real, TestAccount.read(file, DATA)));
		TestAccountPlugin.set(plugin, "config", config);
		Method m = BisFinderPlugin.class.getDeclaredMethod("playerSetup", BisFinderPanel.Request.class);
		m.setAccessible(true);
		return (PlayerSetup) m.invoke(plugin, new BisFinderPanel.Request());
	}

	@Test
	public void ownsNothingBroken()
	{
		for (TestAccount a : accounts())
		{
			for (int id : a.items)
			{
				Equip e = DATA.item(id);
				assertFalse(e == null ? "" : e.n + " (" + e.v + ")", e != null && Arrays.asList("Broken", "Locked", "0").contains(e.v));
			}
		}
	}

	@Test
	public void answersForTheMadeUpAccountOnly()
	{
		Client real = (Client) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Client.class}, (proxy, method, args) ->
			method.getName().equals("getWorld") ? 301 : method.getReturnType() == int.class ? (Object) 7 : null);
		TestAccount late = TestAccount.read("late.txt", DATA);
		Client c = TestAccountPlugin.pretend(real, late);
		assertEquals(92, c.getRealSkillLevel(Skill.ATTACK));
		assertNull("nothing carried", c.getItemContainer(93));
		assertEquals(1, c.getVarbitValue(VarbitID.PRAYER_RIGOUR_UNLOCKED));
		assertEquals("not unlocked", 0, c.getVarbitValue(VarbitID.PRAYER_ZEAL_UNLOCKED));
		assertEquals("anything else is the real client's answer", 301, c.getWorld());
		assertEquals(7, c.getVarbitValue(VarbitID.KOUREND_DIARY_ELITE_COMPLETE));
		assertEquals(117, c.getLocalPlayer().getCombatLevel());
		assertEquals("maxed", 126, TestAccount.read("maxed.txt", DATA).combatLevel());
	}

	/** The helper reaches into the plugin by name, so a rename there has to fail here. */
	@Test
	public void findsWhatItSwapsInThePlugin() throws Exception
	{
		BisFinderPlugin plugin = new BisFinderPlugin();
		BisFinderConfig settings = new BisFinderConfig()
		{
		};
		BisFinderConfig without = TestAccountPlugin.withoutStoredGear(settings);
		assertTrue(settings.storedGear());
		assertFalse(without.storedGear());
		assertEquals(settings.onlyWearable(), without.onlyWearable());
		TestAccountPlugin.set(plugin, "config", without);
		assertSame(without, TestAccountPlugin.get(plugin, "config"));
		TestAccountPlugin.set(plugin, "client", null);
		TestAccount early = TestAccount.read("early.txt", DATA);
		TestAccountPlugin.fill(plugin, early);
		assertEquals(early.items, TestAccountPlugin.bank(plugin));
		for (String field : new String[]{"panel", "data"})
		{
			assertNull(TestAccountPlugin.get(plugin, field));
		}
		for (String method : new String[]{"refreshFromSavedBank", "collectOwnedGear"})
		{
			BisFinderPlugin.class.getDeclaredMethod(method);
		}
	}
}
