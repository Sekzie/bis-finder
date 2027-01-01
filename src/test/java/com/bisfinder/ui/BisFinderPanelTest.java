package com.bisfinder.ui;

import com.bisfinder.data.GameData;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class BisFinderPanelTest
{
	/** A number box that's too narrow cuts digits off: Max specs once showed 10 as "1". */
	@Test
	public void numberBoxesFitEveryValue() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			RuneLiteLAF.setup();
			BisFinderPanel panel = new BisFinderPanel(new GameData(new Gson()).getMonsters(), null, null, m -> false, m -> false, r ->
			{
			});
			List<JSpinner> boxes = new ArrayList<>();
			showAll(panel, boxes);
			assertTrue("number boxes found: " + boxes.size(), boxes.size() >= 10);
			for (JSpinner box : boxes)
			{
				box.setEnabled(true);
				box.setValue(((SpinnerNumberModel) box.getModel()).getMaximum());
			}
			showAll(panel, new ArrayList<>()); // entering a number refreshes its section, which hides it again if closed
			panel.setSize(PluginPanel.PANEL_WIDTH, 4000);
			layOut(panel);
			for (JSpinner box : boxes)
			{
				SpinnerNumberModel range = (SpinnerNumberModel) box.getModel();
				int min = ((Number) range.getMinimum()).intValue();
				int max = ((Number) range.getMaximum()).intValue();
				int width = box.getWidth();
				List<Integer> drawn = new ArrayList<>();
				for (int v = min; v <= max; v++)
				{
					box.setValue(v);
					drawn.add(textPixels(box));
				}
				box.setSize(150, box.getHeight());
				layOut(box);
				for (int v = min; v <= max; v++)
				{
					box.setValue(v);
					assertEquals(v + " is cut off in a box " + width + " wide", textPixels(box), (int) drawn.get(v - min));
				}
			}
		});
	}

	/** Shows everything, closed sections included, and collects the number boxes. */
	private static void showAll(Container c, List<JSpinner> boxes)
	{
		for (Component child : c.getComponents())
		{
			child.setVisible(true);
			if (child instanceof JSpinner)
			{
				boxes.add((JSpinner) child);
			}
			else if (child instanceof Container)
			{
				showAll((Container) child, boxes);
			}
		}
	}

	private static void layOut(Container c)
	{
		c.doLayout();
		for (Component child : c.getComponents())
		{
			if (child instanceof Container)
			{
				layOut((Container) child);
			}
		}
	}

	/** How many pixels of the number itself are drawn. */
	private static int textPixels(JSpinner box)
	{
		Dimension size = box.getEditor().getSize();
		assertTrue("not laid out", size.width > 0 && size.height > 0);
		BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
		box.getEditor().printAll(image.createGraphics());
		int count = 0;
		for (int x = 0; x < size.width; x++)
		{
			for (int y = 0; y < size.height; y++)
			{
				if ((image.getRGB(x, y) >> 8 & 0xff) > 120)
				{
					count++;
				}
			}
		}
		assertTrue("nothing drawn", count > 0);
		return count;
	}
}
