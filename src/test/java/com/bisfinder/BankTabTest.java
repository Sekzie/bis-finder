package com.bisfinder;

import net.runelite.client.plugins.banktags.BankTag;
import net.runelite.client.plugins.banktags.BankTagsConfig;
import net.runelite.client.plugins.banktags.BankTagsService;
import net.runelite.client.plugins.banktags.tabs.Layout;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** "Show in bank" shows its tab once, and only when asked. */
public class BankTabTest
{
	/** Does what RuneLite's Bank Tags plugin does: a tab that's opened is saved, and reopened with the bank. */
	private static final class Bank implements BankTagsService, BankTagsConfig
	{
		private String saved = "";
		private String showing;

		/** The player opens the bank: shows the saved tab, if there is one. */
		String open()
		{
			showing = null;
			if (!saved.isEmpty())
			{
				openBankTag(saved, 0);
			}
			return showing;
		}

		@Override
		public void openBankTag(String name, int options)
		{
			showing = name;
			saved = name;
		}

		@Override
		public void closeBankTag()
		{
			showing = null;
			saved = "";
		}

		@Override
		public String getActiveTag()
		{
			return showing;
		}

		@Override
		public BankTag getActiveBankTag()
		{
			return null;
		}

		@Override
		public Layout getActiveLayout()
		{
			return null;
		}

		@Override
		public void position(int idx)
		{
		}

		@Override
		public String tab()
		{
			return saved;
		}

		@Override
		public void tab(String tab)
		{
			saved = tab;
		}
	}

	@Test
	public void showsOnceAndOnlyWhenAsked()
	{
		Bank bank = new Bank();
		BankTab tab = new BankTab(bank, bank);
		assertEquals("never by itself", null, bank.open());
		tab.show();
		assertEquals(BankTab.TAG, bank.showing);
		assertEquals("gone the next time, also when the client stopped with the bank open", null, bank.open());
		tab.show();
		tab.show();
		tab.forget();
		assertEquals("pressed twice", null, bank.open());
	}

	@Test
	public void yourOwnLastTabComesBack()
	{
		Bank bank = new Bank();
		BankTab tab = new BankTab(bank, bank);
		bank.openBankTag("herbs", 0);
		tab.show();
		assertEquals(BankTab.TAG, bank.showing);
		assertEquals("herbs", bank.open());
		// RuneLite opens the tab on show again when its tags are edited, which saves it once more
		tab.show();
		bank.openBankTag(BankTab.TAG, 0);
		tab.show();
		bank.openBankTag(BankTab.TAG, 0);
		tab.forget();
		assertEquals("herbs", bank.open());
		// picking another tab yourself is left alone
		tab.show();
		bank.openBankTag("runes", 0);
		tab.forget();
		assertEquals("runes", bank.open());
	}

	@Test
	public void aTabSavedByAnOlderVersionIsForgotten()
	{
		Bank bank = new Bank();
		bank.saved = BankTab.TAG;
		new BankTab(bank, bank).forget();
		assertEquals(null, bank.open());
		// turning the plugin off closes its tab, and nobody else's
		BankTab tab = new BankTab(bank, bank);
		tab.show();
		tab.close();
		assertEquals(null, bank.showing);
		bank.openBankTag("herbs", 0);
		tab.close();
		assertEquals("herbs", bank.showing);
	}
}
