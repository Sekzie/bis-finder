package com.bisfinder;

import lombok.AllArgsConstructor;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

/**
 * Plugin settings. The potions and prayers here are also shown (and kept in sync) in the side panel;
 * the panel's other choices are saved in the hidden {@code panelState} item.
 */
@ConfigGroup(BisFinderConfig.GROUP)
public interface BisFinderConfig extends Config
{
	String GROUP = "bisfinder";

	@AllArgsConstructor
	/** Attack boosting potions: boost = flat + level * pct / 100. */
	enum AttackPotion
	{
		NONE("None", 0, 0),
		ATTACK("Attack potion", 3, 10),
		SUPER_ATTACK("Super attack", 5, 15);

		private final String label;
		final int flat;
		final int pct;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@AllArgsConstructor
	/** Strength boosting potions: boost = flat + level * pct / 100. */
	enum StrengthPotion
	{
		NONE("None", 0, 0),
		STRENGTH("Strength potion", 3, 10),
		SUPER_STRENGTH("Super strength", 5, 15);

		private final String label;
		final int flat;
		final int pct;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@AllArgsConstructor
	/** Ranged boosting potions: boost = flat + level * pct / 100. */
	enum RangedPotion
	{
		NONE("None", 0, 0),
		RANGING("Ranging potion", 4, 10);

		private final String label;
		final int flat;
		final int pct;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@AllArgsConstructor
	/** Magic boosts: boost = flat + level * pct / 100. */
	enum MagicPotion
	{
		AUTO("Auto (best owned)", 0, 0),
		NONE("None", 0, 0),
		MAGIC_POTION("Magic potion", 4, 0),
		IMBUED_HEART("Imbued heart", 1, 10),
		SATURATED_HEART("Saturated heart", 4, 10);

		private final String label;
		final int flat;
		final int pct;

		/** Levels added at this Magic level. */
		int boost(int level)
		{
			return flat + level * pct / 100;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@AllArgsConstructor
	/** Melee prayers, as percentages of attack, strength and defence. */
	enum MeleePrayer
	{
		AUTO("Auto (best)", 100, 100, 100),
		NONE("None", 100, 100, 100),
		/** Ultimate Strength + Incredible Reflexes. A long label pushes the setting's name out of the settings window. */
		ULTIMATE("Ulti Str + Inc Reflex", 115, 115, 100),
		CHIVALRY("Chivalry", 115, 118, 120),
		PIETY("Piety", 120, 123, 125),
		ZEAL("Zeal", 125, 128, 125);

		private final String label;
		final int accuracy;
		final int strength;
		final int defence;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@AllArgsConstructor
	/** Ranged prayers, as percentages of ranged accuracy, ranged strength and defence. */
	enum RangedPrayer
	{
		AUTO("Auto (best)", 100, 100, 100),
		NONE("None", 100, 100, 100),
		EAGLE_EYE("Eagle Eye", 115, 115, 100),
		DEADEYE("Deadeye", 118, 118, 105),
		RIGOUR("Rigour", 120, 123, 125);

		private final String label;
		final int accuracy;
		final int strength;
		final int defence;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@AllArgsConstructor
	/** Magic prayers: magic accuracy %, magic damage bonus, defence % and magic defence %. */
	enum MagicPrayer
	{
		AUTO("Auto (best)", 100, 0, 100, 100),
		NONE("None", 100, 0, 100, 100),
		MYSTIC_MIGHT("Mystic Might", 115, 20, 100, 115),
		MYSTIC_VIGOUR("Mystic Vigour", 118, 30, 105, 118),
		AUGURY("Augury", 125, 40, 125, 125);

		private final String label;
		final int accuracy;
		/** Tenths of a percent. */
		final int damage;
		final int defence;
		final int magicDefence;

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigSection(name = "Boosts", description = "Potions and prayers to assume", position = 0)
	String boosts = "boosts";

	@ConfigSection(name = "Unlocks", description = "What your account has unlocked", position = 1)
	String unlocks = "unlocks";

	@ConfigItem(keyName = "superCombat", name = "Super combat", description = "Assume a super combat potion for melee",
		position = 1, section = boosts)
	default boolean superCombat()
	{
		return true;
	}

	@ConfigItem(keyName = "smellingSalts", name = "Smelling salts",
		description = "Assume smelling salts (+11 +16% to all combat stats; overrides other potions)", position = 2, section = boosts)
	default boolean smellingSalts()
	{
		return false;
	}

	@ConfigItem(keyName = "overload", name = "Overload (+)",
		description = "Assume an overload (+6 +16% to all combat stats; overrides other potions)", position = 3, section = boosts)
	default boolean overload()
	{
		return false;
	}

	@ConfigItem(keyName = "attackPotion", name = "Attack potion", description = "Attack boost when not using super combat",
		position = 4, section = boosts)
	default AttackPotion attackPotion()
	{
		return AttackPotion.NONE;
	}

	@ConfigItem(keyName = "strengthPotion", name = "Strength potion", description = "Strength boost when not using super combat",
		position = 5, section = boosts)
	default StrengthPotion strengthPotion()
	{
		return StrengthPotion.NONE;
	}

	@ConfigItem(keyName = "rangedPotion", name = "Ranged potion", description = "Ranged boost", position = 6, section = boosts)
	default RangedPotion rangedPotion()
	{
		return RangedPotion.RANGING;
	}

	@ConfigItem(keyName = "magicPotion", name = "Magic boost",
		description = "Magic boost. Auto uses your best heart, or a magic potion if you have none", position = 7, section = boosts)
	default MagicPotion magicPotion()
	{
		return MagicPotion.AUTO;
	}

	@ConfigItem(keyName = "meleePrayer", name = "Melee prayer",
		description = "Offensive melee prayer. Ulti Str + Inc Reflex is Ultimate Strength with Incredible Reflexes", position = 8, section = boosts)
	default MeleePrayer meleePrayer()
	{
		return MeleePrayer.AUTO;
	}

	@ConfigItem(keyName = "rangedPrayer", name = "Ranged prayer", description = "Offensive ranged prayer", position = 9, section = boosts)
	default RangedPrayer rangedPrayer()
	{
		return RangedPrayer.AUTO;
	}

	@ConfigItem(keyName = "magicPrayer", name = "Magic prayer", description = "Offensive magic prayer", position = 10, section = boosts)
	default MagicPrayer magicPrayer()
	{
		return MagicPrayer.AUTO;
	}

	@Range(min = 0, max = 5)
	@ConfigItem(keyName = "soulreaperStacks", name = "Soulreaper axe stacks",
		description = "Stacks to assume for the Soulreaper axe (+6% strength each)", position = 11, section = boosts)
	default int soulreaperStacks()
	{
		return 5;
	}

	@ConfigItem(keyName = "onlyWearable", name = "Only gear I can wear",
		description = "Skip items you don't have the levels or quests for yet", position = 12, section = unlocks)
	default boolean onlyWearable()
	{
		return true;
	}

	@ConfigItem(keyName = "ancients", name = "Ancient Magicks", description = "Use Ancient spells (Barrage, Blitz...) once you've done Desert Treasure I, which is checked for you", position = 13, section = unlocks)
	default boolean ancients()
	{
		return true;
	}

	@ConfigItem(keyName = "arceuus", name = "Arceuus spellbook", description = "Use Demonbane and Grasp spells. Most need A Kingdom Divided, which is checked for you", position = 14, section = unlocks)
	default boolean arceuus()
	{
		return true;
	}

	@ConfigItem(keyName = "assumeCharged", name = "Assume items are charged",
		description = "Treat uncharged and broken items (bowfa, scythe, trident, blowpipe, Barrows...) as charged or repaired", position = 16, section = unlocks)
	default boolean assumeCharged()
	{
		return true;
	}

	@ConfigItem(keyName = "storedGear", name = "Gear stored elsewhere",
		description = "<html>Count gear in your house, STASH units, grave and so on, and say where it is.<br>"
			+ "Needs the \"Dude, Where's My Stuff?\" plugin, which keeps track of it.</html>", position = 17, section = unlocks)
	default boolean storedGear()
	{
		return true;
	}

	@ConfigItem(keyName = "rightClickMonster", name = "Right-click option",
		description = "Add \"Find BIS setup\" when you right-click a monster", position = 18)
	default boolean rightClickMonster()
	{
		return true;
	}

	@ConfigItem(keyName = "confirmReset", name = "Ask before Reset All",
		description = "Show a warning before the panel's Reset All button clears everything", position = 19)
	default boolean confirmReset()
	{
		return true;
	}

	@ConfigItem(keyName = "explainMaxDps", name = "Explain Max DPS",
		description = "Show what the Max DPS goal leaves out when you pick it", position = 20)
	default boolean explainMaxDps()
	{
		return true;
	}

	/** Set once the boosts have been switched on for players from before they were on by default (0.3.43). */
	@ConfigItem(keyName = "boostsOnByDefault", name = "Boosts on by default", description = "Already applied", hidden = true)
	default boolean boostsOnByDefault()
	{
		return false;
	}

	/** Whether no potion or prayer at all is selected. */
	static boolean noBoosts(BisFinderConfig c)
	{
		return !c.superCombat() && !c.smellingSalts() && !c.overload() && c.attackPotion() == AttackPotion.NONE
			&& c.strengthPotion() == StrengthPotion.NONE && c.rangedPotion() == RangedPotion.NONE
			&& c.magicPotion() == MagicPotion.NONE && c.meleePrayer() == MeleePrayer.NONE
			&& c.rangedPrayer() == RangedPrayer.NONE && c.magicPrayer() == MagicPrayer.NONE;
	}

	/** Everything selected in the panel last time, so it opens the way you left it. */
	@ConfigItem(keyName = "panelState", name = "Panel state", description = "Last selections in the panel", hidden = true)
	default String panelState()
	{
		return "";
	}
}
