package com.bisfinder.ui;

import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Optimizer;
import com.bisfinder.calc.PlayerSetup;
import com.bisfinder.calc.Target;
import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import com.bisfinder.data.Monster;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.JLabel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.laf.RuneLiteLAF;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Test;

/** The results part of the panel, drawn without a game client. */
public class ResultsTest
{
	static GameData data;

	@BeforeClass
	public static void load() throws Exception
	{
		data = new GameData(new Gson());
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
	}

	static Monster monster(String name)
	{
		return data.getMonsters().stream().filter(m -> m.n.equals(name)).findFirst().orElseThrow(AssertionError::new);
	}

	static List<Gear> kit(String... names)
	{
		List<Gear> out = new ArrayList<>();
		for (String n : names)
		{
			Equip e = data.byName(n);
			out.add(new Gear(e.id, e.n, data.charged(e)));
		}
		return out;
	}

	static PlayerSetup maxed()
	{
		PlayerSetup p = new PlayerSetup();
		p.attack = p.strength = 118;
		p.ranged = 112;
		p.magic = p.baseMagic = p.defence = 99;
		p.meleeAccuracyPct = 120;
		p.meleeStrengthPct = 123;
		return p;
	}

	static Map<Optimizer.Group, Optimizer.Result> search(Monster m, Optimizer.Goal goal, List<Gear> owned)
	{
		Map<Optimizer.Group, Optimizer.Result> out = new EnumMap<>(Optimizer.Group.class);
		for (Optimizer.Group g : Optimizer.Group.values())
		{
			Optimizer o = new Optimizer(owned, maxed(), new Target(m, null));
			o.setGoal(goal, com.bisfinder.calc.DefenceCalc.Protect.AUTO);
			out.put(g, o.best(g));
		}
		return out;
	}

	static <T extends Component> List<T> all(Container c, Class<T> type)
	{
		List<T> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (type.isInstance(k))
			{
				out.add(type.cast(k));
			}
			if (k instanceof Container)
			{
				out.addAll(all((Container) k, type));
			}
		}
		return out;
	}

	static BisFinderPanel panel(List<BisFinderPanel.Request> asked)
	{
		return new BisFinderPanel(data.getMonsters(), FakeClient.items(), FakeClient.sprites(), m -> false, m -> false, asked::add);
	}

	private static void show(BisFinderPanel panel, Monster m, Map<Optimizer.Group, Optimizer.Result> results)
	{
		panel.showResults(m, results, new EnumMap<>(Optimizer.Group.class), Collections.emptyMap());
	}

	private static String openTab(BisFinderPanel panel)
	{
		return all(panel, JToggleButton.class).stream().filter(b -> b.isSelected() && Arrays.stream(Optimizer.Group.values()).anyMatch(g -> g.label.equals(b.getText())))
			.map(JToggleButton::getText).findFirst().orElse("none");
	}

	private static void click(BisFinderPanel panel, String tab)
	{
		all(panel, JToggleButton.class).stream().filter(b -> b.getText().equals(tab)).forEach(JToggleButton::doClick);
	}

	@Test
	public void aNewMonsterOpensOnItsBestStyle() throws Exception
	{
		List<Gear> owned = kit("Abyssal whip", "Twisted bow", "Dragon arrow", "Trident of the Swamp (e)");
		Map<Optimizer.Group, Optimizer.Result> spider = search(monster("Sarachnis"), Optimizer.Goal.MAX_DPS, owned);
		Map<Optimizer.Group, Optimizer.Result> hydra = search(monster("Alchemical Hydra"), Optimizer.Goal.MAX_DPS, owned);
		SwingUtilities.invokeAndWait(() ->
		{
			BisFinderPanel panel = panel(new ArrayList<>());
			show(panel, monster("Sarachnis"), spider);
			click(panel, "Melee");
			show(panel, monster("Sarachnis"), spider);
			assertEquals("same monster: the tab you picked stays", "Melee", openTab(panel));
			show(panel, monster("Alchemical Hydra"), hydra);
			assertEquals("another monster: its best style", "Ranged", openTab(panel));
		});
	}

	@Test
	public void specsThatSaveNoTimeAreNotListed() throws Exception
	{
		Monster m = monster("Sarachnis");
		List<Gear> owned = kit("Obligator", "Inquisitor's great helm", "Inquisitor's hauberk", "Inquisitor's plateskirt", "Masori body (f)",
			"Masori chaps (f)", "Dragon claws", "Crimson kisten", "Bandos godsword", "Darklight");
		Map<Optimizer.Group, Optimizer.Result> fast = search(m, Optimizer.Goal.MAX_DPS, owned);
		Map<Optimizer.Group, Optimizer.Result> balanced = search(m, Optimizer.Goal.BALANCED, owned);
		SwingUtilities.invokeAndWait(() ->
		{
			List<BisFinderPanel.Request> asked = new ArrayList<>();
			BisFinderPanel panel = panel(asked);
			panel.initState("monster=" + m.key(), s ->
			{
			});
			show(panel, m, fast);
			List<String> text = all(panel, JLabel.class).stream().map(l -> String.valueOf(l.getText())).collect(Collectors.toList());
			assertTrue(text.toString(), text.stream().anyMatch(s -> s.contains("Dragon claws") && s.contains("TTK reduction per spec: ")));
			assertTrue(text.stream().anyMatch(s -> s.contains("2nd best:") && s.contains("Crimson kisten")));
			assertFalse(text.toString(), text.stream().anyMatch(s -> s.contains("Darklight")));
			// her magic spawns make the faster setup cost a lot of health: one click shows the other one
			JLabel trade = all(panel, JLabel.class).stream().filter(l -> String.valueOf(l.getText()).contains("Tankier gear")).findFirst()
				.orElseThrow(AssertionError::new);
			trade.dispatchEvent(new MouseEvent(trade, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
			assertEquals(1, asked.size());
			assertEquals(Optimizer.Goal.BALANCED, asked.get(0).goal);
			assertEquals("Masori body (f)", balanced.get(Optimizer.Group.MELEE).loadout.get(com.bisfinder.calc.Slots.BODY).name());
		});
	}
}
