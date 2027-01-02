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
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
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

	/** New players start on Balanced. Picking Max DPS says what it leaves out, until "Never show again" is ticked. */
	@Test
	public void startsOnBalancedAndExplainsMaxDps() throws Exception
	{
		boolean[] explain = {true};
		boolean[] tick = {false};
		List<String> saved = new ArrayList<>();
		List<Object[]> shown = new ArrayList<>();
		BisFinderPanel[] panel = new BisFinderPanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			panel[0] = panel(new ArrayList<>());
			panel[0].initPrayers(new com.bisfinder.BisFinderConfig()
			{
				@Override
				public boolean explainMaxDps()
				{
					return explain[0];
				}

				@Override
				public boolean confirmReset()
				{
					return false;
				}
			}, (key, value) ->
			{
				saved.add(key + "=" + value);
				explain[0] &= !key.equals("explainMaxDps");
			});
			panel[0].notice = message ->
			{
				shown.add(message);
				((JCheckBox) message[1]).setSelected(tick[0]);
			};
			panel[0].initState("", state ->
			{
			});
			assertEquals(Optimizer.Goal.BALANCED, goalBox(panel[0]).getSelectedItem());
			goalBox(panel[0]).setSelectedItem(Optimizer.Goal.MAX_DPS);
			assertEquals("not while the list is still closing: it would stay on top of the message", 0, shown.size());
		});
		pick(panel[0], null);
		assertEquals(1, shown.size());
		assertTrue(String.valueOf(shown.get(0)[0]).contains("kills per hour"));
		pick(panel[0], Optimizer.Goal.MAX_DPS);
		assertEquals("picking it again changes nothing", 1, shown.size());
		pick(panel[0], Optimizer.Goal.MAX_DEFENCE);
		tick[0] = true;
		pick(panel[0], Optimizer.Goal.MAX_DPS);
		assertEquals(2, shown.size());
		assertEquals(Collections.singletonList("explainMaxDps=false"), saved);
		pick(panel[0], Optimizer.Goal.BALANCED);
		pick(panel[0], Optimizer.Goal.MAX_DPS);
		assertEquals("never again", 2, shown.size());
		// Reset All goes back to Balanced, and a saved goal stays
		SwingUtilities.invokeAndWait(() ->
		{
			all(panel[0], javax.swing.JButton.class).stream().filter(b -> "Reset All".equals(b.getText())).findFirst().orElseThrow(AssertionError::new).doClick();
			assertEquals(Optimizer.Goal.BALANCED, goalBox(panel[0]).getSelectedItem());
			explain[0] = true;
			BisFinderPanel old = panel(new ArrayList<>());
			old.notice = shown::add;
			old.initState("goal=MAX_DPS", state ->
			{
			});
			assertEquals(Optimizer.Goal.MAX_DPS, goalBox(old).getSelectedItem());
		});
		pick(panel[0], null);
		assertEquals("loading your settings says nothing", 2, shown.size());
	}

	/** Typing in the search box or clearing it leaves the ticks and phase alone while the monster stays the same. */
	@Test
	public void searchingKeepsWhatYouTicked() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			boolean[] task = {false};
			List<BisFinderPanel.Request> asked = new ArrayList<>();
			BisFinderPanel panel = new BisFinderPanel(data.getMonsters(), FakeClient.items(), FakeClient.sprites(), m -> task[0], m -> false, asked::add);
			Monster araxxor = monster("Araxxor");
			panel.initState("monster=" + araxxor.key(), s ->
			{
			});
			JCheckBox onTask = all(panel, JCheckBox.class).stream().filter(b -> "Slayer task".equals(b.getText())).findFirst().orElseThrow(AssertionError::new);
			JComboBox<?> phase = all(panel, JComboBox.class).stream().filter(b -> "Enraged".equals(b.getItemAt(b.getItemCount() - 1))).findFirst()
				.orElseThrow(AssertionError::new);
			javax.swing.JTextField search = all(panel, javax.swing.JTextField.class).stream().filter(t -> t.isShowing() || t.getParent() != null
				&& !(t instanceof javax.swing.JFormattedTextField)).findFirst().orElseThrow(AssertionError::new);
			assertFalse(onTask.isSelected());
			onTask.doClick();
			phase.setSelectedItem("Enraged");
			for (String typed : new String[]{"a", "arax", "araxxor", ""})
			{
				search.setText(typed);
				press(panel, "Find BIS Setup");
				BisFinderPanel.Request r = asked.get(asked.size() - 1);
				assertEquals(araxxor, r.monster);
				assertTrue("'" + typed + "' keeps the tick", r.onTask);
				assertEquals("Enraged", r.phase);
			}
			// another monster starts from its own ticks, and so does this one when it's picked again
			search.setText("sarachnis");
			assertFalse(onTask.isSelected());
			search.setText("araxxor");
			assertFalse(onTask.isSelected());
			// right-clicked in the game: ticked from the Slayer task, though it was showing already
			task[0] = true;
			panel.find(araxxor);
			assertTrue(asked.get(asked.size() - 1).onTask);
		});
	}

	/** New players and Reset All start with one special attack a kill. A number you saved yourself stays. */
	@Test
	public void maxSpecsStartsAtOne() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			String m = "monster=" + monster("Sarachnis").key();
			for (Object[] c : new Object[][]{{m, 1}, {m + "\nmaxSpecs=10\nspecEnergy=100", 10}, {m + "\nmaxSpecs=3\nspecEnergy=100", 3}})
			{
				List<BisFinderPanel.Request> asked = new ArrayList<>();
				BisFinderPanel panel = panel(asked);
				panel.initPrayers(new com.bisfinder.BisFinderConfig()
				{
					@Override
					public boolean confirmReset()
					{
						return false;
					}
				}, (key, value) ->
				{
				});
				List<String> state = new ArrayList<>();
				panel.initState((String) c[0], state::add);
				press(panel, "Find BIS Setup");
				assertEquals(c[1], asked.get(0).maxSpecs);
				press(panel, "Reset All");
				assertTrue(state.get(state.size() - 1), state.get(state.size() - 1).contains("maxSpecs=1\n") || state.get(state.size() - 1).contains("maxSpecs=1\r"));
			}
		});
	}

	private static void press(BisFinderPanel panel, String button)
	{
		all(panel, javax.swing.JButton.class).stream().filter(b -> button.equals(b.getText())).findFirst().orElseThrow(AssertionError::new).doClick();
	}

	/** The bottom of the panel: the instructions first, and the same gap between all three buttons. */
	@Test
	public void footerButtonsAreEvenlySpaced() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			BisFinderPanel panel = panel(new ArrayList<>());
			panel.setSize(242, 3000);
			for (int i = 0; i < 4; i++)
			{
				layOut(panel);
			}
			List<javax.swing.AbstractButton> buttons = new ArrayList<>();
			for (String text : new String[]{"Instructions / How-To", "About", "Send Feedback"})
			{
				buttons.add(all(panel, javax.swing.AbstractButton.class).stream().filter(b -> b.getText() != null && b.getText().startsWith(text)).findFirst()
					.orElseThrow(AssertionError::new));
			}
			int[] gaps = new int[2];
			for (int i = 0; i < 2; i++)
			{
				java.awt.Rectangle up = SwingUtilities.convertRectangle(buttons.get(i).getParent(), buttons.get(i).getBounds(), panel);
				java.awt.Rectangle down = SwingUtilities.convertRectangle(buttons.get(i + 1).getParent(), buttons.get(i + 1).getBounds(), panel);
				gaps[i] = down.y - up.y - up.height;
			}
			assertEquals(4, gaps[0]);
			assertEquals(4, gaps[1]);
		});
	}

	private static void layOut(java.awt.Container c)
	{
		c.doLayout();
		for (java.awt.Component child : c.getComponents())
		{
			if (child instanceof java.awt.Container)
			{
				layOut((java.awt.Container) child);
			}
		}
	}

	private static JComboBox<?> goalBox(BisFinderPanel panel)
	{
		return all(panel, JComboBox.class).stream().filter(b -> b.getItemAt(0) instanceof Optimizer.Goal).findFirst().orElseThrow(AssertionError::new);
	}

	/** Picks a goal (null: none) and lets everything that follows from it happen. */
	private static void pick(BisFinderPanel panel, Optimizer.Goal goal) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			if (goal != null)
			{
				goalBox(panel).setSelectedItem(goal);
			}
		});
		SwingUtilities.invokeAndWait(() ->
		{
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
			Optimizer.Result quick = fast.get(Optimizer.Group.MELEE);
			Optimizer.Result safe = balanced.get(Optimizer.Group.MELEE);
			assertTrue(safe.incoming.perKill(safe.ttkSeconds) < quick.incoming.perKill(quick.ttkSeconds) - 3);
		});
	}

	@Test
	public void rightClickingAnItemNeverUsesItAgain() throws Exception
	{
		Monster m = monster("Sarachnis");
		Map<Optimizer.Group, Optimizer.Result> r = search(m, Optimizer.Goal.MAX_DPS, kit("Abyssal whip", "Torva full helm", "Dragon claws"));
		SwingUtilities.invokeAndWait(() ->
		{
			List<BisFinderPanel.Request> asked = new ArrayList<>();
			List<String> saved = new ArrayList<>();
			BisFinderPanel panel = panel(asked);
			panel.initState("monster=" + m.key(), saved::add);
			show(panel, m, r);
			List<JMenuItem> never = all(panel, JComponent.class).stream().filter(c -> c.getComponentPopupMenu() != null)
				.flatMap(c -> Arrays.stream(c.getComponentPopupMenu().getComponents())).filter(JMenuItem.class::isInstance)
				.map(JMenuItem.class::cast).collect(Collectors.toList());
			List<String> text = never.stream().map(JMenuItem::getText).collect(Collectors.toList());
			assertTrue(text.toString(), text.containsAll(Arrays.asList("Never use Torva full helm", "Never use Dragon claws")));
			never.get(text.indexOf("Never use Torva full helm")).doClick();
			assertEquals("searches again", 1, asked.size());
			assertEquals(Collections.singleton("Torva full helm"), asked.get(0).neverUse);

			// remembered next time, and it can be taken off again
			BisFinderPanel later = panel(asked);
			later.initState(saved.get(saved.size() - 1), saved::add);
			later.find(m);
			assertEquals(Collections.singleton("Torva full helm"), asked.get(1).neverUse);
			JLabel remove = all(later, JLabel.class).stream().filter(l -> "Remove".equals(l.getText())).findFirst().orElseThrow(AssertionError::new);
			remove.dispatchEvent(new MouseEvent(remove, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
			later.find(m);
			assertTrue(asked.get(2).neverUse.isEmpty());
		});
	}

	@Test
	public void picksTheSlayerTasksMonster() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			List<BisFinderPanel.Request> asked = new ArrayList<>();
			BisFinderPanel panel = panel(asked);
			JLabel link = all(panel, JLabel.class).stream().filter(l -> String.valueOf(l.getToolTipText()).contains("Your task from"))
				.findFirst().orElseThrow(AssertionError::new);
			assertFalse("no task: nothing to pick", link.getParent().isVisible());
			panel.setTask("Blue dragons");
			assertTrue(link.getParent().isVisible());
			assertTrue(link.getText(), link.getText().contains("Blue dragons"));
			link.dispatchEvent(new MouseEvent(link, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
			JComboBox<?> list = all(panel, JComboBox.class).stream().filter(b -> b.getSelectedItem() instanceof Monster).findFirst()
				.orElseThrow(AssertionError::new);
			assertEquals("Blue dragon", ((Monster) list.getSelectedItem()).n);
			List<String> offered = new ArrayList<>();
			for (int i = 0; i < list.getItemCount(); i++)
			{
				offered.add(((Monster) list.getItemAt(i)).n);
			}
			assertTrue(offered.toString(), offered.contains("Vorkath") && !offered.contains("Sarachnis"));
			// any other way of picking a monster brings the whole list back
			panel.find(monster("Sarachnis"));
			assertEquals("Sarachnis", asked.get(0).monster.n);
			assertFalse("the task's message goes", all(panel, javax.swing.JLabel.class).stream().anyMatch(l -> String.valueOf(l.getText()).contains("count for your task")));
		});
	}
}
