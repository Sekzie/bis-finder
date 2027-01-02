package com.bisfinder.ui;

import com.bisfinder.calc.CombatStyle;
import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Loadout;
import com.bisfinder.calc.Optimizer;
import com.bisfinder.calc.Slots;
import com.bisfinder.calc.SpecPlanner;
import com.bisfinder.calc.Target;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Shows one combat style's best loadout: stats, the equipment grid, special attacks and active effects. */
class ResultView extends JPanel
{
	/** The Inventory Setups button's label, and the short one used when the panel is too narrow for it. */
	private static final String SETUPS_LABEL = "Inventory Setups";
	private static final String SETUPS_SHORT = "Inv. Setups";

	private static final Color GOOD = new Color(0x4c, 0xd1, 0x37);
	private static final Color MUTED = new Color(0xa5, 0xa5, 0xa5);
	private static final Color WARNING = new Color(0xff, 0xd0, 0x40);

	/**
	 * @param locks      the items the player fixed, by slot ({@link Slots#DARTS} for blowpipe darts)
	 * @param showInBank opens a bank tab with this setup's items
	 * @param export     copies this setup for the Inventory Setups plugin
	 * @param showGoal   finds the setup for another goal (the trade-off line)
	 * @param neverUse   leaves an item out of every setup (right-click)
	 */
	ResultView(Optimizer.Result r, String assumptions, Map<Integer, Gear> locks, int specUsed, String specUsedBy,
		ItemManager itemManager, SpriteManager spriteManager, Consumer<Optimizer.Result> showInBank,
		Consumer<Optimizer.Result> export, Consumer<Optimizer.Goal> showGoal,
		Consumer<Gear> neverUse)
	{
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBackground(ColorScheme.DARKER_GRAY_COLOR);
		setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

		CombatStyle style = r.loadout.style;
		String styleText = style.name + " (" + style.type.name().toLowerCase() + ")";
		if (r.loadout.spell != null)
		{
			styleText = r.loadout.spell.displayName + " (autocast)";
		}
		if (r.loadout.loadedDart() != null)
		{
			styleText += " · " + r.loadout.loadedDart().displayName + " loaded";
		}
		// results table, laid out like the OSRS Wiki DPS calculator's
		JPanel table = new JPanel(new GridLayout(0, 2, 1, 1));
		table.setBackground(ColorScheme.BORDER_COLOR);
		table.setBorder(BorderFactory.createLineBorder(ColorScheme.BORDER_COLOR));
		SpecPlanner.Plan specs = r.specPlan == null ? null : r.specPlan.best;
		addRow(table, "DPS", String.format("%.3f", r.eval.dps), GOOD, true,
			"Average damage per second");
		if (specs != null && specs.afterDps > 0)
		{
			addRow(table, "DPS after specs", String.format("%.3f", specs.afterDps), GOOD, false,
				"<html>This setup's DPS once every defence spec at the start of the plan has landed<br>"
					+ "(for a BGS, averaged over how hard it hits)</html>");
		}
		Target target = r.target;
		boolean phase = target.partOfKill();
		String kill = phase ? "phase" : "kill";
		if (phase)
		{
			addRow(table, "Phase HP", target.hp + (target.hp < target.fullHp ? " of " + target.fullHp : ""), Color.WHITE, false,
				"<html>The HP you deal in this phase. The times, damage taken and spec plan below are for this phase only,<br>"
					+ "starting it with the spec energy set in the Goal section.</html>");
		}
		if (!target.base.nk)
		{
			addRow(table, phase ? "Phase time" : "Avg. TTK", time(r.ttkSeconds), Color.WHITE, true,
				phase ? "Average time to get through this phase with no specs, accounting for overkill"
					: "Average time to kill from full HP with no specs, accounting for overkill (same method as the wiki calculator)");
		}
		if (specs != null)
		{
			addRow(table, phase ? "Time with specs" : "TTK with specs", time(specs.ttk), Color.WHITE, false,
				"<html>Average time to finish the " + kill + " using the recommended spec plan: spec time, the chance each spec misses,<br>"
					+ "and the rest of the " + kill + " at whatever Defence is left</html>");
		}
		addRow(table, "Max hit", String.valueOf(r.eval.maxHit), ColorScheme.LIGHT_GRAY_COLOR, false, null);
		addRow(table, "Accuracy", String.format("%.2f%%", r.eval.accuracy * 100), ColorScheme.LIGHT_GRAY_COLOR, false, null);
		addRow(table, "Attack speed", trim(r.eval.speed) + " ticks", ColorScheme.LIGHT_GRAY_COLOR, false, null);
		if (locks.keySet().stream().anyMatch(slot -> slot >= 0 && slot != Slots.AMMO))
		{
			// only matters when you've fixed worn items in Overrides (mostly ironmen saving prayer)
			int prayer = 0;
			for (int slot = 0; slot < Slots.COUNT; slot++)
			{
				if (r.loadout.get(slot) != null)
				{
					prayer += r.loadout.get(slot).stats.prayer();
				}
			}
			addRow(table, "Prayer bonus", (prayer >= 0 ? "+" : "") + prayer, ColorScheme.LIGHT_GRAY_COLOR, false, null);
		}
		table.setAlignmentX(Component.LEFT_ALIGNMENT);
		table.setMaximumSize(new Dimension(Integer.MAX_VALUE, table.getPreferredSize().height));
		add(table);
		add(gap(4));
		add(left(small(styleText)));
		if (target.base.nt != null)
		{
			JLabel about = small("<html>" + target.base.nt + "</html>");
			about.setForeground(WARNING);
			add(left(about));
		}
		if (r.protectionMissing != null)
		{
			JLabel need = small("<html>Warning: " + r.protectionMissing + "</html>");
			need.setForeground(WARNING);
			add(left(need));
		}
		if (r.incoming != null && r.incoming.modelled)
		{
			double most = r.incoming.perKill(r.ttkSeconds);
			double least = most * (r.incoming.dps > 0 ? r.incoming.least / r.incoming.dps : 1);
			String amount = Math.round(least) < Math.round(most) ? String.format("%.0f to %.0f per %s", least, most, kill)
				: String.format("%.3f/s · ~%.0f per %s", r.incoming.dps, most, kill);
			JLabel taken = new JLabel(String.format("<html>Damage taken %s<br><font color='#a5a5a5'>%s</font></html>", amount, r.incoming.prayer));
			taken.setFont(FontManager.getRunescapeSmallFont());
			taken.setForeground(new Color(0xff, 0x9a, 0x6a));
			taken.setToolTipText("<html>From attacks you can't dodge. Active effects says what's counted.<br>"
				+ "Two numbers mean the wiki doesn't say how often it uses each attack.</html>");
			add(left(taken));
			if (r.trade != null)
			{
				boolean tankier = r.trade.damage < 0;
				JLabel trade = small("<html>" + (tankier
					? String.format("Tankier gear: %.0f less damage per %s, %s", -r.trade.damage, kill, r.trade.seconds < 0.05 ? "no slower"
						: seconds(r.trade.seconds) + " slower")
					: String.format("Faster gear: %s faster, %.0f more damage per %s", seconds(-r.trade.seconds), r.trade.damage, kill))
					+ "<br><u>Show that setup</u></html>");
				trade.setForeground(WARNING);
				trade.setToolTipText("<html>With the same weapon. Click to set the goal to " + (tankier ? "Balanced" : "Max DPS") + " and see it.</html>");
				trade.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
				trade.addMouseListener(new MouseAdapter()
				{
					@Override
					public void mousePressed(MouseEvent e)
					{
						showGoal.accept(tankier ? Optimizer.Goal.BALANCED : Optimizer.Goal.MAX_DPS);
					}
				});
				add(left(trade));
			}
			if (r.incoming.prayerWarning != null)
			{
				JLabel warn = new JLabel("<html>Warning: " + r.incoming.prayerWarning + "</html>");
				warn.setFont(FontManager.getRunescapeSmallFont());
				warn.setForeground(WARNING);
				warn.setToolTipText("Change the protection prayer in the Goal section (Auto picks the one that blocks the most)");
				add(left(warn));
			}
		}
		else if (r.incoming != null)
		{
			add(left(small("<html>" + (target.base.pa ? "It doesn't attack you" : "Damage taken: the wiki has no numbers for this monster") + "</html>")));
		}
		JLabel assumed = new JLabel("<html>Assumes: " + assumptions + "</html>");
		assumed.setFont(FontManager.getRunescapeSmallFont());
		assumed.setForeground(MUTED);
		assumed.setToolTipText("Change these in the sections above the Find BIS Setup button");
		add(left(assumed));
		if (r.switchAmmo != null)
		{
			JLabel ammo = small("<html>Ammo slot: " + r.switchAmmo.displayName + ", for your " + r.switchAmmoFor.displayName + "</html>");
			ammo.setForeground(MUTED);
			ammo.setToolTipText("The Colosseum needs a ranged switch, so its ammo goes in the ammo slot instead of a blessing");
			add(left(ammo));
		}
		if (r.prayerAmmo != null)
		{
			JLabel blessing = new JLabel("<html>Ammo slot: " + r.prayerAmmo.displayName + " (+" + r.prayerAmmo.stats.prayer()
				+ " prayer, no DPS lost)</html>");
			blessing.setFont(FontManager.getRunescapeSmallFont());
			blessing.setForeground(MUTED);
			blessing.setToolTipText("Prayers are on and this weapon fires nothing from the ammo slot, so your best "
				+ "prayer item goes there");
			add(left(blessing));
		}

		add(gap(6));
		EquipmentGrid grid = new EquipmentGrid(r.loadout, locks, itemManager, spriteManager, neverUse);
		JPanel gridRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
		gridRow.setOpaque(false);
		gridRow.add(grid);
		gridRow.setAlignmentX(Component.LEFT_ALIGNMENT);
		// keep the grid's row at its own height, or the layout hands it any spare space as a blank gap
		gridRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, gridRow.getPreferredSize().height));
		add(gridRow);

		if (r.weaponSwitch != null)
		{
			Optimizer.WeaponSwitch sw = r.weaponSwitch;
			Gear fired = sw.ammo != null ? sw.ammo : sw.dart;
			String what = sw.weapon.displayName + (fired != null ? " + " + fired.displayName : "")
				+ (sw.spell != null ? " (" + sw.spell.displayName + ")" : "");
			JLabel row = new JLabel(String.format("<html>%s switch: %s<br><font color='#a5a5a5'>%s (%s) · %.2f DPS in this armour"
				+ "</font></html>", sw.group.label, what, sw.style.name, sw.style.type.name().toLowerCase(), sw.eval.dps));
			row.setFont(FontManager.getRunescapeSmallFont());
			row.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			row.setToolTipText("The best " + sw.group.label.toLowerCase() + " weapon to swap to while wearing the setup above");
			itemManager.getImage(sw.weapon.displayId).addTo(row);
			row.setIconTextGap(6);
			EquipmentGrid.offerNeverUse(row, neverUse, Collections.singletonList(sw.weapon));
			add(gap(4));
			add(left(row));
		}

		List<Gear> elsewhere = r.allItems().stream().filter(g -> g.storedAt != null).collect(Collectors.toList());
		if (!elsewhere.isEmpty())
		{
			JLabel fetch = small("<html>Not in your bank:<br>" + elsewhere.stream().map(g -> g.displayName + " (" + g.storedAt + ")")
				.collect(Collectors.joining("<br>")) + "</html>");
			fetch.setForeground(WARNING);
			fetch.setToolTipText("From the \"Dude, Where's My Stuff?\" plugin. Turn off \"Gear stored elsewhere\" in the settings to leave it out.");
			add(gap(4));
			add(left(fetch));
		}

		// take the setup to the bank or to the Inventory Setups plugin
		JPanel actions = new JPanel(new GridLayout(1, 2, 4, 0));
		actions.setOpaque(false);
		JButton bank = new JButton("Show in bank");
		bank.setToolTipText("<html>Opens a bank tab with just this setup's items (worn, darts, spec weapons and switch).<br>"
			+ "If your bank is closed, it opens the next time you open it.</html>");
		bank.addActionListener(e -> showInBank.accept(r));
		JButton setups = new JButton(SETUPS_LABEL);
		setups.setToolTipText("<html>Copies this setup for the Inventory Setups plugin:<br>"
			+ "in Inventory Setups, click Import and paste (Ctrl+V)</html>");
		setups.addActionListener(e -> export.accept(r));
		for (JButton b : new JButton[]{bank, setups})
		{
			b.setFont(FontManager.getRunescapeSmallFont());
			b.setFocusPainted(false);
			// slim inner margins, so the labels fit two buttons side by side in the narrow panel
			b.setMargin(new Insets(2, 2, 2, 2));
			actions.add(b);
		}
		// if the full name still doesn't fit the button's width, use the short one (the tooltip keeps the full name)
		setups.addComponentListener(new ComponentAdapter()
		{
			@Override
			public void componentResized(ComponentEvent e)
			{
				Insets in = setups.getInsets();
				int room = setups.getWidth() - in.left - in.right;
				int full = setups.getFontMetrics(setups.getFont()).stringWidth(SETUPS_LABEL);
				setups.setText(full <= room ? SETUPS_LABEL : SETUPS_SHORT);
			}
		});
		actions.setAlignmentX(Component.LEFT_ALIGNMENT);
		actions.setMaximumSize(new Dimension(Integer.MAX_VALUE, actions.getPreferredSize().height));
		add(gap(6));
		add(actions);

		SpecPlanner.Recommendation plan = r.specPlan;
		if (specUsed > 0 || plan != null)
		{
			add(gap(6));
			add(left(header("Special attack")));
		}
		String reductions = specUsed > 0
			? "Your defence reductions use " + Math.min(100, specUsed) + "% of the bar (" + specUsedBy + ")." : null;
		if (plan == null)
		{
			if (reductions != null)
			{
				add(left(small("<html>" + reductions + "</html>")));
			}
		}
		else
		{
			String tip = "<html>Every way to spend your spec energy, compared by the time it saves on an average " + kill + ".<br>"
				+ "Each defence spec can miss: misses are counted with their chance.<br>"
				+ "\"If that lands\" is what the next spec adds after a hit. After a miss it saves about as much as the first.<br>"
				+ "Starts with the energy set in the Goal section. 10% comes back every 30 seconds (15 with a Lightbearer):<br>"
				+ "later specs are used as soon as you can, and a % after the time is how many " + kill + "s last that long.<br>"
				+ "Your main armour stays on while speccing.<br>"
				+ "With Max DPS, the setup is picked together with the plan: one setup for the whole " + kill + "."
				+ notWorthIt(plan) + "</html>";
			JLabel top;
			if (plan.best != null)
			{
				StringBuilder details = new StringBuilder("<font color='#ffffff'>" + reduction(plan, plan.best, phase) + "</font>"
					+ (plan.savesPerSpec(plan.best) > 0 ? "" : steps(plan.best)) + later(plan.best)
					+ "<br>Style: " + styles(plan.best, r.loadout) + "<br>" + lands(plan.best) + extras(plan.best));
				if (target.base.specTip != null && plan.best.damageOnly && !plan.best.opening.isEmpty())
				{
					details.append("<br><font color='#ffd040'>").append(target.base.specTip).append("</font>");
				}
				// DPS after each way the defence specs can land (one simple outcome is already the table's row)
				List<SpecPlanner.Outcome> outcomes = plan.best.outcomes;
				if (outcomes.size() > 1 || (outcomes.size() == 1 && outcomes.get(0).bgs))
				{
					for (SpecPlanner.Outcome o : outcomes)
					{
						String dps = o.bgs && o.maxDps - o.minDps >= 0.005
							? String.format("%.2f-%.2f DPS (%.2f avg)", o.minDps, o.maxDps, o.avgDps)
							: String.format("%.2f DPS", o.avgDps);
						details.append(String.format("<br>If %s %s (%.0f%%): %s", o.landed,
							o.bgs && !o.several ? "hits" : o.several ? "land" : "lands", o.chance * 100, dps));
					}
				}
				if (r.lightbearerSaves > 0)
				{
					details.append("<br><font color='#ffd040'>Lightbearer: ").append(seconds(r.lightbearerSaves)).append(" faster than ")
						.append(r.lightbearerReplaces == null ? "no ring" : "your " + r.lightbearerReplaces.displayName)
						.append(", as your spec energy comes back twice as fast.</font>");
				}
				else if (r.pickedForSpecs)
				{
					details.append("<br><font color='#ffd040'>Your setup above is picked for this plan: it gives the fastest "
						+ "average " + kill + ", misses included.</font>");
				}
				top = planRow(plan.best, "<font color='#4cd137'>Best:</font> ", details.toString(), itemManager);
			}
			else
			{
				top = small("<html>No spec speeds this " + kill + " up (avg " + kill + " " + clock(plan.noSpecTtk) + " either way).</html>");
			}
			top.setToolTipText(tip);
			if (plan.best != null)
			{
				offerNeverUse(top, neverUse, plan.best);
			}
			add(left(top));
			if (reductions != null)
			{
				JLabel used = small("<html>" + reductions + "</html>");
				used.setForeground(MUTED);
				add(left(used));
			}
			if (!plan.others.isEmpty())
			{
				add(gap(4));
				add(separator());
				add(gap(4));
			}
			for (SpecPlanner.Plan other : plan.others)
			{
				int more = other.opening.isEmpty() ? 0 : other.later.size();
				JLabel row = planRow(other, other == plan.others.get(0) ? "2nd best: " : "3rd best: ", reduction(plan, other, phase)
					+ (plan.best != null && Math.abs(other.ttk - plan.best.ttk) <= SpecPlanner.NEAR_TIE ? " (about the same)" : "")
					+ "<br>Style: " + styles(other, r.loadout) + (more > 0 ? " · " + more + " more later" : ""), itemManager);
				row.setToolTipText(tip);
				offerNeverUse(row, neverUse, other);
				add(left(row));
			}
		}

		List<String> allNotes = new ArrayList<>(r.eval.notes);
		if (r.incoming != null)
		{
			allNotes.addAll(r.incoming.notes);
		}
		if (!allNotes.isEmpty())
		{
			add(gap(6));
			add(left(header("Active effects")));
			for (String n : allNotes)
			{
				JLabel l = new JLabel("<html>• " + n + "</html>");
				l.setFont(FontManager.getRunescapeSmallFont());
				l.setForeground(MUTED);
				add(left(l));
			}
		}
		// the tabs share the tallest tab's height: leave a shorter tab's spare room at the bottom, not between sections
		add(Box.createVerticalGlue());
	}

	/** One label / value row of the stats table. */
	private static void addRow(JPanel table, String label, String value, Color valueColor, boolean bold, String tip)
	{
		JLabel l = new JLabel(label);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		JLabel v = new JLabel(value);
		v.setFont(bold ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont());
		v.setForeground(valueColor);
		for (JLabel c : new JLabel[]{l, v})
		{
			c.setOpaque(true);
			c.setBackground(ColorScheme.DARK_GRAY_COLOR);
			c.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 5));
			if (tip != null)
			{
				c.setToolTipText(tip);
			}
		}
		table.add(l);
		table.add(v);
	}

	/** A number without decimals when it's whole ("5", "4.67"). */
	private static String trim(double v)
	{
		return Math.abs(v - Math.round(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format("%.2f", v);
	}

	/** Right-clicking a spec plan offers to never use its weapons. */
	private static void offerNeverUse(JLabel row, Consumer<Gear> neverUse, SpecPlanner.Plan plan)
	{
		EquipmentGrid.offerNeverUse(row, neverUse, plan.specs.stream().map(o -> o.weapon).collect(Collectors.toList()));
	}

	/** "TTK reduction per spec: 2.2s", or the whole plan's when its specs don't all save the same. */
	private static String reduction(SpecPlanner.Recommendation r, SpecPlanner.Plan plan, boolean phase)
	{
		double each = r.savesPerSpec(plan);
		return (phase ? "Time" : "TTK") + " reduction" + (each > 0 && plan.opening.size() > 1 ? " per spec: " : ": ")
			+ seconds(each > 0 ? each : r.saves(plan)) + (plan.laterPhases < 0.05 ? ""
				: " (" + seconds(plan.laterPhases) + " of it in later phases)");
	}

	/** For the tooltip: the defence specs left out of the list, as they're slower than the ones shown or save no time. */
	private static String notWorthIt(SpecPlanner.Recommendation plan)
	{
		return plan.skipped.isEmpty() ? "" : "<br>Checked and not worth bringing: "
			+ plan.skipped.stream().map(s -> s.spec.weapon.displayName).collect(Collectors.joining(", "));
	}

	/** A spec plan with the first weapon's icon: "Best: Elder maul ×2, then Burning claws (100%)" over grey details. */
	private static JLabel planRow(SpecPlanner.Plan plan, String prefix, String details, ItemManager itemManager)
	{
		JLabel row = new JLabel("<html>" + prefix + plan.describe() + (plan.opening.isEmpty() ? "" : " (" + plan.cost + "%)") + "<br><font color='#a5a5a5'>"
			+ details + "</font></html>");
		row.setFont(FontManager.getRunescapeSmallFont());
		row.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		itemManager.getImage(plan.specs.get(0).weapon.displayId).addTo(row);
		row.setIconTextGap(6);
		return row;
	}

	/**
	 * The attack style for each weapon in the plan, in order: "Pound (crush), then Slash (slash)". Names the ammo too when
	 * it isn't what the main setup already wears.
	 */
	private static String styles(SpecPlanner.Plan plan, Loadout main)
	{
		List<String> parts = new ArrayList<>();
		Optimizer.SpecOption last = null;
		for (Optimizer.SpecOption o : plan.specs)
		{
			if (o != last)
			{
				CombatStyle st = o.style();
				Gear fired = o.ammo() != null ? o.ammo() : o.dart();
				boolean swapped = fired != null && fired != main.get(Slots.AMMO) && fired != main.loadedDart();
				parts.add(st.name + " (" + st.type.name().toLowerCase() + ")" + (swapped ? " with " + fired.displayName : ""));
				last = o;
			}
		}
		return String.join(", then ", parts);
	}

	/** How to use a spec, where the name doesn't say. */
	private static String extras(SpecPlanner.Plan plan)
	{
		StringBuilder out = new StringBuilder();
		for (Optimizer.SpecOption o : new LinkedHashSet<>(plan.specs))
		{
			String how = howToUse(o.weapon.name());
			if (how != null)
			{
				out.append("<br>").append(o.weapon.displayName).append(": ").append(how);
			}
		}
		return out.toString();
	}

	private static String howToUse(String weapon)
	{
		switch (weapon)
		{
			case "Zorya's tome":
				return "cast 3 more times after each one that lands (boosted and faster)";
			case "Granite maul":
			case "Granite maul (ornate handle)":
				return "use it right after one of your attacks, it takes no time";
			case "Dragon thrownaxe":
				return "throw it right after one of your attacks";
			case "Bone dagger":
			case "Dorgeshuun crossbow":
				return "only as the first hit of the fight, then it can't miss";
			default:
				return null;
		}
	}

	/** A thin divider line across the panel. */
	private static JPanel separator()
	{
		JPanel line = new JPanel();
		line.setBackground(ColorScheme.MEDIUM_GRAY_COLOR);
		line.setPreferredSize(new Dimension(1, 1));
		line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
		line.setAlignmentX(Component.LEFT_ALIGNMENT);
		return line;
	}

	/** "Lands 64%, 79%, 98%": each opening spec's chance to deal damage (the first later one's if there's no opening). */
	private static String lands(SpecPlanner.Plan plan)
	{
		List<String> parts = new ArrayList<>();
		for (int i = 0; i < Math.max(1, plan.opening.size()); i++)
		{
			parts.add(String.format("%.0f%%", plan.landChance[i] * 100));
		}
		return "Lands " + String.join(", ", parts);
	}

	/**
	 * What each opening spec of a plan adds, one line per spec: "1st: 8.5s", "2nd: 4.4s more if that lands". Repeats of a damage
	 * spec save the same each time, so they share a line. Empty for a single spec (the plan's total says it all).
	 */
	private static String steps(SpecPlanner.Plan plan)
	{
		if (plan.steps.size() < 2)
		{
			return "";
		}
		boolean oneWeapon = plan.opening.stream().allMatch(o -> o == plan.opening.get(0));
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < plan.steps.size(); )
		{
			SpecPlanner.Step s = plan.steps.get(i);
			int j = i + 1;
			while (j < plan.steps.size() && plan.steps.get(j).spec == s.spec && Math.abs(plan.steps.get(j).saves - s.saves) < 0.15)
			{
				j++;
			}
			boolean repeats = j - i > 1;
			String who = !oneWeapon ? s.spec.weapon.displayName : repeats ? "Each" : ORDINALS[i];
			out.append("<br>").append(who).append(": ").append(s.saves >= 0.05 ? seconds(s.saves) : "no time saved");
			if (repeats && !oneWeapon)
			{
				out.append(" each");
			}
			if (s.saves >= 0.05 && i > 0)
			{
				out.append(" more").append(!s.afterLanding ? "" : i == 1 ? " if that lands" : " if those land");
			}
			i = j;
		}
		return out.toString();
	}

	/**
	 * The specs from energy that comes back, one line per weapon: "Later: Dragon claws at 1:17, 2:31 (76%): 8.0s more". The
	 * % is how many kills last that long, left out when nearly all do.
	 */
	private static String later(SpecPlanner.Plan plan)
	{
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < plan.later.size(); )
		{
			SpecPlanner.Step first = plan.later.get(i);
			List<String> times = new ArrayList<>();
			double saves = 0;
			int j = i;
			for (; j < plan.later.size() && plan.later.get(j).spec == first.spec; j++)
			{
				SpecPlanner.Step s = plan.later.get(j);
				times.add(clock(s.at) + (s.chance < 0.95 ? String.format(" (%.0f%%)", s.chance * 100) : ""));
				saves += s.saves;
			}
			String at = times.size() > 4 ? String.join(", ", times.subList(0, 3)) + " and " + (times.size() - 3) + " more"
				: String.join(", ", times);
			out.append("<br>").append(plan.opening.isEmpty() && i == 0 ? "Once you have the energy: " : "Later: ")
				.append(first.spec.weapon.displayName).append(" at ").append(at).append(": ").append(seconds(saves))
				.append(plan.opening.isEmpty() && i == 0 ? "" : " more");
			i = j;
		}
		return out.toString();
	}

	private static final String[] ORDINALS = {"1st", "2nd", "3rd", "4th"};

	/** "8.2s". */
	private static String seconds(double s)
	{
		return String.format("%.1fs", s);
	}

	/** "1:21". */
	private static String clock(double seconds)
	{
		long whole = Math.round(seconds);
		return String.format("%d:%02d", whole / 60, whole % 60);
	}

	/** "93.3s (1:33)", or "-" for no time. From 10 minutes on without the decimal, so it fits. */
	private static String time(double seconds)
	{
		if (seconds <= 0)
		{
			return "-";
		}
		long whole = Math.round(seconds);
		return String.format(seconds < 600 ? "%.1fs (%d:%02d)" : "%.0fs (%d:%02d)", seconds, whole / 60, whole % 60);
	}

	/** A light grey label in RuneLite's small font. */
	private static JLabel small(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return l;
	}

	/** A white bold section heading. */
	private static JLabel header(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeBoldFont());
		l.setForeground(Color.WHITE);
		return l;
	}

	/** Wraps a component to fill the width at the left (room is left for wrapped HTML labels to grow). */
	private static JPanel left(Component c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(c, BorderLayout.CENTER);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height + 40));
		return p;
	}

	/** Empty vertical space. */
	private static Component gap(int h)
	{
		JPanel p = new JPanel();
		p.setOpaque(false);
		p.setPreferredSize(new Dimension(1, h));
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}
}
