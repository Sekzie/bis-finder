package com.bisfinder;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

/** The developer client's "BIS Finder test accounts" settings. Not part of the released plugin. */
@ConfigGroup(TestAccountConfig.GROUP)
public interface TestAccountConfig extends Config
{
	String GROUP = "bisfindertestaccounts";

	/** The accounts to pretend to be. */
	enum Account
	{
		MINE("My account", null),
		EARLY("Early (60s)", "early.txt"),
		MID("Mid-game (80s)", "mid.txt"),
		LATE("Late-game (90s)", "late.txt"),
		MAXED("Maxed (99s)", "maxed.txt");

		private final String label;
		final String file;

		Account(String label, String file)
		{
			this.label = label;
			this.file = file;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(keyName = "account", name = "Account", position = 1,
		description = "BIS Finder uses this account's levels and bank instead of yours. Goes back to yours when the client restarts.")
	default Account account()
	{
		return Account.MINE;
	}
}
