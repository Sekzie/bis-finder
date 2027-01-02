package com.bisfinder.ui;

import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Loadout;
import com.bisfinder.calc.Slots;
import com.bisfinder.data.Equip;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.AsyncBufferedImage;

/** The loadout drawn like the in-game Worn Equipment tab: slot tiles, connecting lines and item icons. */
public class EquipmentGrid extends JPanel
{
	private static final int CELL = 36;
	/** The smaller "loaded" tile for ammo carried inside the weapon (blowpipe darts). */
	private static final int LOADED_CELL = 26;
	private static final int[] COL_X = {24, 84, 144};
	private static final int ROW_GAP = 40;
	private static final Color LINE = new Color(0x4b, 0x43, 0x36);

	/** slot, column, row, placeholder sprite */
	private static final int[][] LAYOUT = {
		{Slots.HEAD, 1, 0, SpriteID.Wornicons.HEAD},
		{Slots.CAPE, 0, 1, SpriteID.Wornicons.CAPE},
		{Slots.NECK, 1, 1, SpriteID.Wornicons.NECK},
		{Slots.AMMO, 2, 1, SpriteID.Wornicons.AMMUNITION},
		{Slots.WEAPON, 0, 2, SpriteID.Wornicons.WEAPON},
		{Slots.BODY, 1, 2, SpriteID.Wornicons.TORSO},
		{Slots.SHIELD, 2, 2, SpriteID.Wornicons.SHIELD},
		{Slots.LEGS, 1, 3, SpriteID.Wornicons.LEGS},
		{Slots.HANDS, 0, 4, SpriteID.Wornicons.HANDS},
		{Slots.FEET, 1, 4, SpriteID.Wornicons.FEET},
		{Slots.RING, 2, 4, SpriteID.Wornicons.RING},
	};

	/** The grid for one loadout, just to look at. */
	public EquipmentGrid(Loadout loadout, Map<Integer, Gear> locks, ItemManager itemManager, SpriteManager spriteManager)
	{
		this(loadout, locks, itemManager, spriteManager, null);
	}

	/**
	 * The grid for one loadout. Items the player fixed get an orange outline. A blowpipe's darts get a smaller "loaded"
	 * tile on the line between the weapon and the gloves, since they're inside the weapon rather than worn. Right-clicking
	 * an item the player didn't fix offers it to {@code neverUse} (null for no such option).
	 */
	public EquipmentGrid(Loadout loadout, Map<Integer, Gear> locks, ItemManager itemManager, SpriteManager spriteManager,
		Consumer<Gear> neverUse)
	{
		setLayout(null);
		setOpaque(false);
		int width = COL_X[2] + CELL + COL_X[0];
		Dimension size = new Dimension(width, ROW_GAP * 4 + CELL + 4);
		setPreferredSize(size);
		setMinimumSize(size);
		setMaximumSize(size);

		for (int[] spec : LAYOUT)
		{
			Gear g = loadout.get(spec[0]);
			// outlined only when the slot really holds what the player fixed (fixed ammo isn't used by every weapon)
			Gear fixed = locks.get(spec[0]);
			boolean locked = fixed != null && g != null && fixed.displayId == g.displayId;
			// a two-handed weapon blocks the shield slot
			boolean blocked = spec[0] == Slots.SHIELD && loadout.weapon() != null && loadout.weapon().stats.twoHanded();
			SlotView v = new SlotView(g, blocked, locked, false, spec[3], itemManager, spriteManager);
			v.setBounds(COL_X[spec[1]], 2 + spec[2] * ROW_GAP, CELL, CELL);
			if (g != null && !locked)
			{
				offerNeverUse(v, neverUse, Collections.singletonList(g));
			}
			add(v);
		}
		Gear dart = loadout.loadedDart();
		if (dart != null)
		{
			Gear fixed = locks.get(Slots.DARTS);
			SlotView v = new SlotView(dart, false, fixed != null && fixed.displayId == dart.displayId, true,
				SpriteID.Wornicons.AMMUNITION, itemManager, spriteManager);
			// centred on the line from the weapon (column 0, row 2) down to the gloves (row 4)
			int cx = COL_X[0] + CELL / 2;
			int cy = 2 + 3 * ROW_GAP + CELL / 2;
			v.setBounds(cx - LOADED_CELL / 2, cy - LOADED_CELL / 2, LOADED_CELL, LOADED_CELL);
			if (fixed == null)
			{
				offerNeverUse(v, neverUse, Collections.singletonList(dart));
			}
			add(v);
		}
	}

	/** Right-clicking the component offers to leave these items out of every setup, which its tooltip mentions. */
	static void offerNeverUse(JComponent c, Consumer<Gear> neverUse, Collection<Gear> items)
	{
		if (neverUse == null)
		{
			return;
		}
		JPopupMenu menu = new JPopupMenu();
		Set<String> offered = new HashSet<>();
		for (Gear g : items)
		{
			if (offered.add(g.name()))
			{
				JMenuItem never = new JMenuItem("Never use " + g.name());
				never.addActionListener(e -> neverUse.accept(g));
				menu.add(never);
			}
		}
		c.setComponentPopupMenu(menu);
		String tip = c.getToolTipText() == null ? "<html></html>" : c.getToolTipText();
		c.setToolTipText((tip.startsWith("<html>") ? tip : "<html>" + tip + "</html>").replace("</html>",
			"<br><i>Right-click to never use it</i></html>"));
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		super.paintComponent(g);
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setColor(LINE);
		g2.setStroke(new BasicStroke(3));
		int half = CELL / 2;
		int x0 = COL_X[0] + half, x1 = COL_X[1] + half, x2 = COL_X[2] + half;
		int y0 = 2 + half, y1 = y0 + ROW_GAP, y2 = y1 + ROW_GAP, y4 = y0 + 4 * ROW_GAP;
		g2.drawLine(x1, y0, x1, y4);
		g2.drawLine(x0, y1, x2, y1);
		g2.drawLine(x0, y2, x2, y2);
		g2.drawLine(x0, y2, x0, y4);
		g2.drawLine(x2, y2, x2, y4);
		g2.dispose();
	}

	/** One equipment slot. */
	private static final class SlotView extends JComponent
	{
		private BufferedImage tile;
		private BufferedImage placeholder;
		private BufferedImage icon;
		private final boolean blocked;
		private final boolean locked;
		/** The item is loaded in the weapon (blowpipe darts), not worn: a smaller, darker tile with the icon scaled down. */
		private final boolean loaded;

		SlotView(Gear gear, boolean blocked, boolean locked, boolean loaded, int placeholderSprite, ItemManager itemManager,
			SpriteManager spriteManager)
		{
			this.blocked = blocked;
			this.locked = locked;
			this.loaded = loaded;
			spriteManager.getSpriteAsync(SpriteID.Miscgraphics.EQUIPMENT_SLOT_TILE, 0, img ->
			{
				tile = img;
				repaint();
			});
			if (gear == null)
			{
				spriteManager.getSpriteAsync(placeholderSprite, 0, img ->
				{
					placeholder = img;
					repaint();
				});
				setToolTipText(blocked ? "Blocked by two-handed weapon" : "Empty");
			}
			else
			{
				AsyncBufferedImage img = itemManager.getImage(gear.displayId);
				icon = img;
				img.onLoaded(this::repaint);
				String tip = tooltip(gear);
				if (loaded)
				{
					tip = tip.replace("<html>", "<html><i>Loaded in the blowpipe</i><br>");
				}
				setToolTipText(locked ? tip.replace("<html>", "<html><i>Fixed by you</i><br>") : tip);
			}
		}

		/** The item's name and bonuses, shown when hovering its slot. */
		private static String tooltip(Gear g)
		{
			Equip s = g.stats;
			StringBuilder sb = new StringBuilder("<html><b>").append(g.displayName).append("</b>");
			if (!g.displayName.equals(s.n) && s.v != null && !s.v.isEmpty())
			{
				sb.append("<br>Calculated as: ").append(s.n).append(" (").append(s.v).append(")");
			}
			sb.append("<br>Stab ").append(s.stab()).append(" / Slash ").append(s.slash()).append(" / Crush ").append(s.crush());
			sb.append("<br>Magic ").append(s.magic()).append(" / Ranged ").append(s.ranged());
			sb.append("<br>Str ").append(s.str()).append(" / Ranged str ").append(s.rangedStr())
				.append(" / Magic dmg ").append(s.magicDmg() / 10.0).append('%');
			if (s.sp > 0)
			{
				sb.append("<br>Speed ").append(s.sp).append(" ticks");
			}
			if (g.storedAt != null)
			{
				sb.append("<br>Stored in ").append(g.storedAt);
			}
			return sb.append("</html>").toString();
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			int w = getWidth(), h = getHeight();
			if (tile != null)
			{
				g2.drawImage(tile, 0, 0, w, h, null);
			}
			else
			{
				// plain stand-in until the tile sprite has loaded
				g2.setColor(new Color(0x3e, 0x35, 0x29));
				g2.fillRoundRect(0, 0, w, h, 6, 6);
			}
			if (loaded)
			{
				// darker, so it reads as part of the weapon rather than a slot of its own
				g2.setColor(new Color(0, 0, 0, 70));
				g2.fillRoundRect(0, 0, w, h, 6, 6);
			}
			BufferedImage img = icon != null ? icon : placeholder;
			if (img != null)
			{
				if (icon == null)
				{
					// empty-slot silhouettes are drawn faded
					g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, blocked ? 0.25f : 0.6f));
				}
				if (loaded)
				{
					// shrink the 36x32 icon to fit the smaller tile
					g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
					int iw = img.getWidth() * (w - 2) / CELL;
					int ih = img.getHeight() * (w - 2) / CELL;
					g2.drawImage(img, (w - iw) / 2, (h - ih) / 2, iw, ih, null);
				}
				else
				{
					// centred in the slot; item icons sit 1px right of centre, as in the game's Worn Equipment tab
					int nudge = icon != null ? 1 : 0;
					g2.drawImage(img, (w - img.getWidth()) / 2 + nudge, (h - img.getHeight()) / 2, null);
				}
			}
			if (locked)
			{
				g2.setComposite(AlphaComposite.SrcOver);
				g2.setColor(new Color(0xff, 0x98, 0x1f));
				g2.setStroke(new BasicStroke(2));
				g2.drawRoundRect(1, 1, w - 3, h - 3, 6, 6);
			}
			g2.dispose();
		}
	}
}
