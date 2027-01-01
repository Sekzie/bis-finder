package com.bisfinder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.ui.FontManager;
import org.junit.Test;

/** New installs start with boosts on. */
public class BisFinderConfigTest
{
	@Test
	public void boostsAreOnByDefault()
	{
		BisFinderConfig fresh = new BisFinderConfig()
		{
		};
		assertTrue(fresh.superCombat());
		assertEquals(BisFinderConfig.RangedPotion.RANGING, fresh.rangedPotion());
		assertEquals(BisFinderConfig.MagicPotion.AUTO, fresh.magicPotion());
		assertEquals(BisFinderConfig.MeleePrayer.AUTO, fresh.meleePrayer());
		assertEquals(BisFinderConfig.RangedPrayer.AUTO, fresh.rangedPrayer());
		assertEquals(BisFinderConfig.MagicPrayer.AUTO, fresh.magicPrayer());
		assertFalse(BisFinderConfig.noBoosts(fresh));
	}

	/** The settings a player from before 0.3.43 has saved if they never picked a boost, except for one. */
	private static class Old implements BisFinderConfig
	{
		private final MeleePrayer prayer;

		Old(MeleePrayer prayer)
		{
			this.prayer = prayer;
		}

		@Override
		public boolean superCombat()
		{
			return false;
		}

		@Override
		public RangedPotion rangedPotion()
		{
			return RangedPotion.NONE;
		}

		@Override
		public MagicPotion magicPotion()
		{
			return MagicPotion.NONE;
		}

		@Override
		public MeleePrayer meleePrayer()
		{
			return prayer;
		}

		@Override
		public RangedPrayer rangedPrayer()
		{
			return RangedPrayer.NONE;
		}

		@Override
		public MagicPrayer magicPrayer()
		{
			return MagicPrayer.NONE;
		}
	}

	@Test
	public void onlyUntouchedBoostsAreSwitchedOn()
	{
		assertTrue(BisFinderConfig.noBoosts(new Old(BisFinderConfig.MeleePrayer.NONE)));
		assertFalse("they picked a prayer, so leave their choices alone",
			BisFinderConfig.noBoosts(new Old(BisFinderConfig.MeleePrayer.PIETY)));
	}

	/** RuneLite gives the dropdown its full width first, so a long option hides the setting's name. */
	@Test
	public void dropdownOptionsLeaveRoomForTheName()
	{
		FontMetrics font = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics()
			.getFontMetrics(FontManager.getRunescapeFont());
		for (Method m : BisFinderConfig.class.getMethods())
		{
			if (!m.getReturnType().isEnum())
			{
				continue;
			}
			for (Object option : m.getReturnType().getEnumConstants())
			{
				// a settings row is about 222 pixels wide, and the dropdown adds about 34 around its text
				int width = font.stringWidth(m.getAnnotation(ConfigItem.class).name()) + font.stringWidth(option.toString()) + 34;
				assertTrue(m.getName() + ": " + option + " is " + width + " wide", width <= 222);
			}
		}
	}

	@Test
	public void heartsBeatMagicPotionsAtHighLevels()
	{
		assertEquals(4, BisFinderConfig.MagicPotion.MAGIC_POTION.boost(99));
		assertEquals(10, BisFinderConfig.MagicPotion.IMBUED_HEART.boost(99));
		assertEquals(13, BisFinderConfig.MagicPotion.SATURATED_HEART.boost(99));
	}
}
