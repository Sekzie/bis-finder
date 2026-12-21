package com.bisfinder.ui;

import com.bisfinder.calc.CombatStyle;
import com.bisfinder.calc.Optimizer;
import com.bisfinder.calc.Slots;
import com.bisfinder.calc.SpecPlanner;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Shows one combat style's best loadout: stats, the equipment grid, special attacks and active effects. */
class ResultView extends JPanel
{
	private static final Color GOOD = new Color(0x4c, 0xd1, 0x37);
	private static final Color MUTED = new Color(0xa5, 0xa5, 0xa5);
	private static final Color WARNING = new Color(0xff, 0xd0, 0x40);

	ResultView(Optimizer.Result r, String assumptions, Set<Integer> lockedSlots, int specUsed, String specUsedBy,
		ItemManager itemManager, SpriteManager spriteManager)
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
		int prayer = 0;
		for (int slot = 0; slot < Slots.COUNT; slot++)
		{
			if (r.loadout.get(slot) != null)
			{
				prayer += r.loadout.get(slot).stats.prayer();
			}
		}

		// results table, laid out like the OSRS Wiki DPS calculator's
		JPanel table = new JPanel(new GridLayout(0, 2, 1, 1));
		table.setBackground(ColorScheme.BORDER_COLOR);
		table.setBorder(BorderFactory.createLineBorder(ColorScheme.BORDER_COLOR));
		addRow(table, "DPS", String.format("%.3f", r.eval.dps), GOOD, true,
			"Average damage per second");
		addRow(table, "Avg. TTK", time(r.ttkSeconds), Color.WHITE, true,
			"Average time to kill from full HP, accounting for overkill (same method as the wiki calculator)");
		addRow(table, "Max hit", String.valueOf(r.eval.maxHit), ColorScheme.LIGHT_GRAY_COLOR, false, null);
		addRow(table, "Accuracy", String.format("%.2f%%", r.eval.accuracy * 100), ColorScheme.LIGHT_GRAY_COLOR, false, null);
		addRow(table, "Attack speed", trim(r.eval.speed) + " ticks", ColorScheme.LIGHT_GRAY_COLOR, false, null);
		addRow(table, "Prayer bonus", (prayer >= 0 ? "+" : "") + prayer, ColorScheme.LIGHT_GRAY_COLOR, false, null);
		table.setAlignmentX(Component.LEFT_ALIGNMENT);
		table.setMaximumSize(new Dimension(Integer.MAX_VALUE, table.getPreferredSize().height));
		add(table);
		add(gap(4));
		add(left(small(styleText)));
		if (r.incoming != null && r.incoming.modelled)
		{
			double perKill = r.incoming.dps * r.ttkSeconds;
			JLabel taken = new JLabel(String.format("<html>Damage taken %.3f/s · ~%.0f per kill<br><font color='#a5a5a5'>%s</font></html>",
				r.incoming.dps, perKill, r.incoming.prayer));
			taken.setFont(FontManager.getRunescapeSmallFont());
			taken.setForeground(new Color(0xff, 0x9a, 0x6a));
			taken.setToolTipText("From the monster's regular attacks only, assuming it uses each attack style equally");
			add(left(taken));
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
			add(left(small("Damage taken: not modelled for this monster")));
		}
		JLabel assumed = new JLabel("<html>Assumes: " + assumptions + "</html>");
		assumed.setFont(FontManager.getRunescapeSmallFont());
		assumed.setForeground(MUTED);
		assumed.setToolTipText("Change potions/prayers in the plugin's settings (wrench icon)");
		add(left(assumed));

		add(gap(6));
		EquipmentGrid grid = new EquipmentGrid(r.loadout, lockedSlots, itemManager, spriteManager);
		JPanel gridRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
		gridRow.setOpaque(false);
		gridRow.add(grid);
		gridRow.setAlignmentX(Component.LEFT_ALIGNMENT);
		add(gridRow);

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
			String tip = "<html>Every spec plan that fits in your bar, compared by average kill time.<br>"
				+ "Each defence spec can miss: misses are counted with their chance.<br>"
				+ "Assumes a full bar at the start of the kill and your main armour while speccing.<br>"
				+ "Once a defence spec lands, the kill time counts switching to the best gear for the lower Defence.</html>";
			JLabel top;
			if (plan.best != null)
			{
				StringBuilder details = new StringBuilder("Style: " + styles(plan.best) + "<br>" + lands(plan.best)
					+ " · avg kill " + clock(plan.best.ttk) + " (" + clock(plan.noSpecTtk) + " with no spec)");
				for (SpecPlanner.Switch w : plan.best.switches)
				{
					details.append(String.format("<br><font color='#ffd040'>If %s %s (%.0f%%): switch to %s (%.2f DPS)</font>",
						w.landed, w.count == 1 ? "lands" : "land", w.chance * 100, w.weapon.displayName, w.dps));
				}
				top = planRow(plan.best, "<font color='#4cd137'>Best:</font> ", details.toString(), itemManager);
			}
			else
			{
				top = small("<html>No spec speeds this kill up (avg kill " + clock(plan.noSpecTtk) + " either way).</html>");
			}
			top.setToolTipText(tip);
			add(left(top));
			if (reductions != null)
			{
				JLabel used = small("<html>" + reductions + "</html>");
				used.setForeground(MUTED);
				add(left(used));
			}
			if (!plan.others.isEmpty() || !plan.skipped.isEmpty())
			{
				add(gap(4));
				add(separator());
				add(gap(4));
			}
			for (SpecPlanner.Plan other : plan.others)
			{
				JLabel row = planRow(other, "Also: ", styles(other) + " · avg kill " + clock(other.ttk), itemManager);
				row.setToolTipText(tip);
				add(left(row));
			}
			for (Map.Entry<Optimizer.SpecOption, Double> e : plan.skipped.entrySet())
			{
				JLabel skip = new JLabel(String.format("<html>%s (%s): %.0f%% to land here, slower overall</html>",
					e.getKey().weapon.displayName, e.getKey().eval.attackType, e.getValue() * 100));
				skip.setFont(FontManager.getRunescapeSmallFont());
				skip.setForeground(MUTED);
				itemManager.getImage(e.getKey().weapon.displayId).addTo(skip);
				skip.setIconTextGap(6);
				add(left(skip));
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
	}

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

	private static String trim(double v)
	{
		return Math.abs(v - Math.round(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format("%.2f", v);
	}

	/** A spec plan with the first weapon's icon: "Best: Elder maul ×2, then Burning claws (100%)" over grey details. */
	private static JLabel planRow(SpecPlanner.Plan plan, String prefix, String details, ItemManager itemManager)
	{
		JLabel row = new JLabel("<html>" + prefix + plan.describe() + " (" + plan.cost + "%)<br><font color='#a5a5a5'>"
			+ details + "</font></html>");
		row.setFont(FontManager.getRunescapeSmallFont());
		row.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		itemManager.getImage(plan.specs.get(0).weapon.displayId).addTo(row);
		row.setIconTextGap(6);
		return row;
	}

	/** The attack style for each weapon in the plan, in order: "Pound (crush), then Slash (slash)". */
	private static String styles(SpecPlanner.Plan plan)
	{
		List<String> parts = new ArrayList<>();
		Optimizer.SpecOption last = null;
		for (Optimizer.SpecOption o : plan.specs)
		{
			if (o != last)
			{
				CombatStyle st = o.style();
				parts.add(st.name + " (" + st.type.name().toLowerCase() + ")");
				last = o;
			}
		}
		return String.join(", then ", parts);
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

	/** "Lands 64%, 79%, 98%": each spec's chance to deal damage. */
	private static String lands(SpecPlanner.Plan plan)
	{
		List<String> parts = new ArrayList<>();
		for (double c : plan.landChance)
		{
			parts.add(String.format("%.0f%%", c * 100));
		}
		return "Lands " + String.join(", ", parts);
	}

	/** "1:21". */
	private static String clock(double seconds)
	{
		long whole = Math.round(seconds);
		return String.format("%d:%02d", whole / 60, whole % 60);
	}

	private static String time(double seconds)
	{
		if (seconds <= 0)
		{
			return "-";
		}
		long whole = Math.round(seconds);
		return String.format("%.1fs (%d:%02d)", seconds, whole / 60, whole % 60);
	}

	private static JLabel small(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return l;
	}

	private static JLabel header(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeBoldFont());
		l.setForeground(Color.WHITE);
		return l;
	}

	private static JPanel left(Component c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(c, BorderLayout.CENTER);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height + 40));
		return p;
	}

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
