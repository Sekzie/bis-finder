package com.bisfinder.ui;

import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Slots;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.ui.FontManager;

/**
 * "Overrides (prayer, ammo, darts)": lets the player fix chosen slots to an item they own
 * (e.g. Proselyte hauberk + cuisse) while the rest of the setup is optimized for DPS.
 * Items with a prayer bonus are listed first in each slot. The Ammo choice only applies to weapons that can fire it,
 * and Darts picks what a blowpipe is loaded with (handy for ironmen saving rare ammo).
 */
class SlotOverridePanel extends JPanel
{
	/** Each row: slot, label, tooltip (null for none). */
	private static final Object[][] SLOTS = {
		{Slots.HEAD, "Head", null}, {Slots.CAPE, "Cape", null}, {Slots.NECK, "Neck", null},
		{Slots.AMMO, "Ammo", "Arrows or bolts to fire: used by every weapon that can fire them, others keep their best ammo"},
		{Slots.FREE_AMMO, "Free/Charged ammo", "What to wear in the ammo slot when your weapon doesn't fire ammo (Bowfa, "
			+ "Craw's bow, blowpipe, thrown, melee and magic weapons), e.g. a blessing. Auto picks what helps most."},
		{Slots.DARTS, "Darts", "Darts loaded in a blowpipe (Auto uses your best owned darts)"},
		{Slots.WEAPON, "Weapon", null}, {Slots.BODY, "Body", null}, {Slots.SHIELD, "Shield", null}, {Slots.LEGS, "Legs", null},
		{Slots.HANDS, "Hands", null}, {Slots.FEET, "Feet", null}, {Slots.RING, "Ring", null},
	};

	/** A dropdown entry: an owned item, or null for "let the plugin pick". */
	private static final class Option
	{
		final Gear gear;

		Option(Gear gear)
		{
			this.gear = gear;
		}

		@Override
		public String toString()
		{
			if (gear == null)
			{
				return "Auto (best DPS)";
			}
			int pray = gear.stats.prayer();
			return pray > 0 ? gear.displayName + "  (+" + pray + " pray)" : gear.displayName;
		}
	}

	private final Map<Integer, JComboBox<Option>> boxes = new LinkedHashMap<>();
	private final JPanel body = new JPanel();
	/** Section title: says what can be fixed here, so the ammo and dart choices are easy to find. */
	static final String TITLE = "Overrides (prayer, ammo, darts)";
	private final Collapsible.Header header = new Collapsible.Header(TITLE + "  ▸");
	/** Saved choices (slot -> item id) waiting for the item list to load. */
	private Map<Integer, Integer> pending = new HashMap<>();
	private Runnable onChange = () -> { };
	private final JLabel hint = new JLabel("<html>Open your bank (or click Find BIS Setup) to list your items.</html>");

	SlotOverridePanel()
	{
		setLayout(new BorderLayout(0, 4));
		header.setFont(FontManager.getRunescapeSmallFont());
		header.setToolTipText("Fix some slots to an item you choose; everything else is optimized around it");
		header.addActionListener(e -> toggle());

		hint.setFont(FontManager.getRunescapeSmallFont());
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.add(fit(hint));
		for (Object[] s : SLOTS)
		{
			int slot = (int) s[0];
			JComboBox<Option> box = new JComboBox<>(new DefaultComboBoxModel<>(new Option[]{new Option(null)}));
			box.setFont(FontManager.getRunescapeSmallFont());
			box.setPrototypeDisplayValue(new Option(null));
			boxes.put(slot, box);
			box.addActionListener(e ->
			{
				pending.remove(slot);
				onChange.run();
			});
			JPanel row = new JPanel(new BorderLayout(4, 0));
			JLabel label = new JLabel((String) s[1]);
			label.setFont(FontManager.getRunescapeSmallFont());
			if (s[2] != null)
			{
				label.setToolTipText((String) s[2]);
				box.setToolTipText((String) s[2]);
			}
			if (((String) s[1]).length() > 8)
			{
				// long label: on its own line above the dropdown, so the other rows keep their width
				row.add(label, BorderLayout.NORTH);
			}
			else
			{
				label.setPreferredSize(new Dimension(44, label.getPreferredSize().height));
				row.add(label, BorderLayout.WEST);
			}
			row.add(box, BorderLayout.CENTER);
			row.setBorder(BorderFactory.createEmptyBorder(1, 0, 1, 0));
			body.add(fit(row));
		}

		JPanel buttons = new JPanel(new GridLayout(2, 1, 0, 4));
		JButton prayer = new JButton("Fill with best prayer gear");
		prayer.setFont(FontManager.getRunescapeSmallFont());
		prayer.setToolTipText("<html>Pick your highest-prayer item for head, cape, neck, body, legs, hands, feet and ring,<br>"
			+ "and for the ammo slot when the weapon fires no ammo (e.g. a blessing)</html>");
		prayer.addActionListener(e -> fillPrayer());
		JButton clear = new JButton("Clear all overrides");
		clear.setFont(FontManager.getRunescapeSmallFont());
		clear.addActionListener(e -> reset());
		buttons.add(prayer);
		buttons.add(clear);
		buttons.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
		body.add(fit(buttons));

		body.setBorder(BorderFactory.createEmptyBorder(0, 2, 2, 2));
		body.setVisible(false);
		add(header, BorderLayout.NORTH);
		add(body, BorderLayout.CENTER);
	}

	/** Lets a row stretch across the panel but stay at its natural height. */
	private static Component fit(JComponent c)
	{
		c.setAlignmentX(LEFT_ALIGNMENT);
		c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
		return c;
	}

	/** Opens or closes the section and updates the arrow. */
	private void toggle()
	{
		body.setVisible(header.isSelected());
		header.setText(TITLE + "  " + (header.isSelected() ? "▾" : "▸"));
		revalidate();
		repaint();
	}

	/** Refreshes the dropdowns with the player's items, keeping current choices where possible. */
	void setOwned(List<Gear> owned)
	{
		hint.setVisible(owned.isEmpty());
		Map<Integer, List<Gear>> bySlot = new HashMap<>();
		for (Gear g : owned)
		{
			bySlot.computeIfAbsent(g.slot, k -> new ArrayList<>()).add(g);
			if (g.slot == Slots.WEAPON && g.name().endsWith(" dart"))
			{
				bySlot.computeIfAbsent(Slots.DARTS, k -> new ArrayList<>()).add(g);
			}
			if (g.slot == Slots.AMMO && !g.stats.firedAmmo())
			{
				// only things worn for their own bonus (blessings, ...): fired ammo does nothing in a free ammo slot
				bySlot.computeIfAbsent(Slots.FREE_AMMO, k -> new ArrayList<>()).add(g);
			}
		}
		for (Map.Entry<Integer, JComboBox<Option>> e : boxes.entrySet())
		{
			JComboBox<Option> box = e.getValue();
			Option current = (Option) box.getSelectedItem();
			int keepId = current == null || current.gear == null ? pending.getOrDefault(e.getKey(), -1) : current.gear.stats.id;

			List<Gear> items = bySlot.getOrDefault(e.getKey(), new ArrayList<>());
			if (e.getKey() == Slots.DARTS)
			{
				// strongest darts first
				items.sort(Comparator.comparingInt((Gear g) -> -g.stats.rangedStr()).thenComparing(g -> g.displayName));
			}
			else
			{
				// prayer gear first, for the prayer saver
				items.sort(Comparator.comparingInt((Gear g) -> -g.stats.prayer()).thenComparing(g -> g.displayName));
			}
			DefaultComboBoxModel<Option> model = new DefaultComboBoxModel<>();
			model.addElement(new Option(null));
			Option select = null;
			for (Gear g : items)
			{
				Option o = new Option(g);
				model.addElement(o);
				if (g.stats.id == keepId)
				{
					select = o;
				}
			}
			box.setModel(model);
			if (select != null)
			{
				box.setSelectedItem(select);
			}
		}
	}

	/** Called whenever a choice changes (used to remember them). */
	void setOnChange(Runnable onChange)
	{
		this.onChange = onChange;
	}

	/** Current choices as slot -> item id. */
	Map<Integer, Integer> lockIds()
	{
		Map<Integer, Integer> out = new HashMap<>();
		locks().forEach((slot, g) -> out.put(slot, g.stats.id));
		// keep saved choices that haven't been matched to an item yet
		pending.forEach(out::putIfAbsent);
		return out;
	}

	/** Restores saved choices; they're applied once the item list is loaded. */
	void setPendingLocks(Map<Integer, Integer> ids)
	{
		pending = new HashMap<>(ids);
	}

	/** Back to "Auto" in every slot. */
	void reset()
	{
		pending.clear();
		boxes.values().forEach(b -> b.setSelectedIndex(0));
	}

	/** Prayer saver: fixes each armour slot (and the free ammo slot) to the owned item with the highest prayer bonus. */
	private void fillPrayer()
	{
		int[] armour = {Slots.HEAD, Slots.CAPE, Slots.NECK, Slots.BODY, Slots.LEGS, Slots.HANDS, Slots.FEET, Slots.RING,
			Slots.FREE_AMMO};
		for (int slot : armour)
		{
			JComboBox<Option> box = boxes.get(slot);
			// entry 1 is the highest-prayer item (list is sorted by prayer bonus)
			if (box.getItemCount() > 1 && box.getItemAt(1).gear.stats.prayer() > 0)
			{
				box.setSelectedIndex(1);
			}
		}
		if (!header.isSelected())
		{
			header.setSelected(true);
			toggle();
		}
	}

	/** The slots the player fixed. */
	Map<Integer, Gear> locks()
	{
		Map<Integer, Gear> out = new HashMap<>();
		for (Map.Entry<Integer, JComboBox<Option>> e : boxes.entrySet())
		{
			Option o = (Option) e.getValue().getSelectedItem();
			if (o != null && o.gear != null)
			{
				out.put(e.getKey(), o.gear);
			}
		}
		return out;
	}
}
