package com.bisfinder.ui;

import com.bisfinder.calc.Gear;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * "Never use": items the player owns but doesn't want suggested, like something too expensive to degrade or to lose. They
 * are remembered by name, so every version of an item (charged or not, recoloured) is left out.
 */
class NeverUsePanel extends JPanel
{
	private static final String ADD = "Add an item...";

	private final Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	private final Set<String> owned = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	private final JComboBox<String> add = new JComboBox<>(new String[]{ADD});
	private final JPanel list = new JPanel();
	/** True while the dropdown is being refilled by code. */
	private boolean filling;
	private Runnable onChange = () -> { };

	NeverUsePanel()
	{
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		JLabel hint = small("<html>These are left out of every setup. You can also right-click an item in your results.</html>");
		hint.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		add(fit(hint, 24));
		add.setFont(FontManager.getRunescapeSmallFont());
		add.setPrototypeDisplayValue(ADD);
		add.addActionListener(e ->
		{
			if (!filling && add.getSelectedIndex() > 0)
			{
				add((String) add.getSelectedItem());
			}
		});
		add(fit(add, 0));
		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		list.setAlignmentX(LEFT_ALIGNMENT);
		add(list);
	}

	/** Called whenever the list changes. */
	void setOnChange(Runnable onChange)
	{
		this.onChange = onChange;
	}

	/** Offers the player's items in the dropdown. */
	void setOwned(List<Gear> gear)
	{
		owned.clear();
		gear.forEach(g -> owned.add(g.name()));
		refresh();
	}

	/** Leaves an item out of every setup from now on. */
	void add(String name)
	{
		if (names.add(name))
		{
			changed();
		}
	}

	/** The items left out, by {@link Gear#name()}. */
	Set<String> names()
	{
		return new TreeSet<>(names);
	}

	/** Replaces the whole list (a saved one, or an empty one). */
	void setNames(Collection<String> wanted)
	{
		names.clear();
		wanted.stream().map(String::trim).filter(n -> !n.isEmpty()).forEach(names::add);
		changed();
	}

	private void changed()
	{
		refresh();
		onChange.run();
	}

	/** Redraws the list and leaves what's on it out of the dropdown. */
	private void refresh()
	{
		filling = true;
		DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
		model.addElement(ADD);
		new ArrayList<>(owned).stream().filter(n -> !names.contains(n)).forEach(model::addElement);
		add.setModel(model);
		filling = false;
		list.removeAll();
		for (String name : names)
		{
			JPanel row = new JPanel(new BorderLayout(4, 0));
			row.setBorder(BorderFactory.createEmptyBorder(3, 2, 0, 2));
			JLabel label = small(name);
			label.setToolTipText(name);
			JLabel remove = small("Remove");
			remove.setForeground(ColorScheme.BRAND_ORANGE);
			remove.setToolTipText("Let " + name + " be suggested again");
			remove.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			remove.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mousePressed(MouseEvent e)
				{
					names.remove(name);
					changed();
				}
			});
			row.add(label, BorderLayout.CENTER);
			row.add(remove, BorderLayout.EAST);
			list.add(fit(row, 0));
		}
		revalidate();
		repaint();
	}

	private static JLabel small(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeSmallFont());
		return l;
	}

	/** Lets a row stretch across the panel but stay at its natural height, plus room for text that wraps. */
	private static JComponent fit(JComponent c, int room)
	{
		c.setAlignmentX(LEFT_ALIGNMENT);
		c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + room));
		return c;
	}
}
