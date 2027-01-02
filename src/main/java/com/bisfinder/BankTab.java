package com.bisfinder;

import net.runelite.client.plugins.banktags.BankTagsConfig;
import net.runelite.client.plugins.banktags.BankTagsService;

/**
 * The bank tab "Show in bank" opens. It's only there once: RuneLite reopens the last tab used whenever the bank opens, also
 * after a restart, so the player's own last tab is put back as soon as this one is open.
 */
final class BankTab
{
	static final String TAG = "bis finder";

	private final BankTagsService tags;
	/** RuneLite's Bank Tags settings, which hold the tab it reopens. */
	private final BankTagsConfig saved;
	/** The tab to go back to: what the player had open before. Empty for the normal bank. */
	private String before = "";

	BankTab(BankTagsService tags, BankTagsConfig saved)
	{
		this.tags = tags;
		this.saved = saved;
	}

	/** Shows the tab now, and not again until it's asked for. */
	void show()
	{
		String last = saved.tab();
		if (!TAG.equals(last))
		{
			before = last == null ? "" : last;
		}
		tags.openBankTag(TAG, BankTagsService.OPTION_NO_LAYOUT);
		forget();
	}

	/** Makes sure RuneLite doesn't reopen this tab by itself. */
	void forget()
	{
		if (TAG.equals(saved.tab()))
		{
			saved.tab(before);
		}
	}

	/** Goes back to the normal bank if this tab is open. */
	void close()
	{
		if (TAG.equals(tags.getActiveTag()))
		{
			tags.closeBankTag();
		}
		forget();
	}
}
