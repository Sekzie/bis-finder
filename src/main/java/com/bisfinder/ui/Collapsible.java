package com.bisfinder.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Graphics;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import net.runelite.client.ui.FontManager;

/** A section with a header button that expands / collapses its content. */
class Collapsible extends JPanel
{
	private final Header header = new Header("");
	private final JComponent content;
	private final String title;
	private String note = "";
	/** Shown after the title only while collapsed (e.g. the picked monster). */
	private String closedNote = "";
	/** Shown after the title while expanded (e.g. "(none selected)"). */
	private String openNote = "";

	Collapsible(String title, JComponent content, boolean expanded)
	{
		this.title = title;
		this.content = content;
		setLayout(new BorderLayout(0, 4));
		header.setFont(FontManager.getRunescapeSmallFont());
		header.setSelected(expanded);
		header.addActionListener(e -> refresh());
		content.setBorder(BorderFactory.createEmptyBorder(0, 2, 2, 2));
		add(header, BorderLayout.NORTH);
		add(content, BorderLayout.CENTER);
		refresh();
	}

	/** Extra text shown after the title, e.g. "(active)" so a collapsed section still says it's in use. */
	void setNote(String note)
	{
		this.note = note == null ? "" : note;
		refresh();
	}

	/** Summary shown as "Title: note" while the section is collapsed. */
	void setClosedNote(String note)
	{
		this.closedNote = note == null ? "" : note;
		refresh();
	}

	/** Shown as "Title: note" while the section is open (empty for just the title). */
	void setOpenNote(String note)
	{
		this.openNote = note == null ? "" : note;
		refresh();
	}

	private static final Color OPEN_COLOR = new Color(38, 115, 52);

	/**
	 * Section header button. RuneLite's look and feel ignores background colours on toggle buttons,
	 * so an open section's green bar is painted here directly.
	 */
	static final class Header extends JToggleButton
	{
		Header(String text)
		{
			super(text);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			if (!isSelected())
			{
				super.paintComponent(g);
				return;
			}
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setColor(getModel().isRollover() ? OPEN_COLOR.brighter() : OPEN_COLOR);
			g2.fillRect(0, 0, getWidth(), getHeight());
			g2.setFont(getFont());
			g2.setColor(Color.WHITE);
			FontMetrics fm = g2.getFontMetrics();
			String text = getText();
			int x = Math.max(2, (getWidth() - fm.stringWidth(text)) / 2);
			int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
			g2.drawString(text, x, y);
			g2.dispose();
		}
	}

	/** Updates the header text and arrow for the open / closed state. */
	private void refresh()
	{
		boolean open = header.isSelected();
		// collapsed with a summary: "Monster: Zulrah (Serpentine)"; otherwise the title plus any note
		String text = !open && !closedNote.isEmpty() ? title + ": " + closedNote
			: open && !openNote.isEmpty() ? title + ": " + openNote
			: title + (note.isEmpty() ? "" : "  " + note);
		header.setText(text + "  " + (open ? "▾" : "▸"));
		content.setVisible(open);
		revalidate();
		repaint();
	}
}
