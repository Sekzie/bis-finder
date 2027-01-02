package com.bisfinder;

import com.bisfinder.calc.Gear;
import com.bisfinder.data.GameData;
import com.bisfinder.ui.BisFinderPanel;
import com.google.inject.Provides;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;

/**
 * Lets the developer client try BIS Finder as another account: it answers BIS Finder's questions about levels, prayers and
 * the bank for a made-up one. Nothing else in the client sees it, and the bank saved for the real account stays the real one.
 * Lives with the tests, so it's never part of the released plugin.
 */
@PluginDescriptor(name = "BIS Finder test accounts", description = "Developer client only: try BIS Finder with a made-up account")
public class TestAccountPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ConfigManager configManager;

	@Inject
	private TestAccountConfig config;

	@Inject
	private PluginManager pluginManager;

	private BisFinderPlugin plugin;

	/** The made-up account in use, or null for the real one (client thread only). */
	private TestAccount account;

	@Provides
	TestAccountConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(TestAccountConfig.class);
	}

	@Override
	protected void startUp()
	{
		plugin = (BisFinderPlugin) pluginManager.getPlugins().stream().filter(p -> p instanceof BisFinderPlugin).findFirst()
			.orElseThrow(IllegalStateException::new);
		// always start as yourself, so a forgotten test account can't be mistaken for real results
		configManager.setConfiguration(TestAccountConfig.GROUP, "account", TestAccountConfig.Account.MINE);
	}

	@Override
	protected void shutDown()
	{
		clientThread.invokeLater(() -> use(null));
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (TestAccountConfig.GROUP.equals(event.getGroup()))
		{
			String file = config.account().file;
			clientThread.invokeLater(() -> use(file == null ? null : TestAccount.read(file, (GameData) get(plugin, "data"))));
		}
	}

	/** Runs after BIS Finder has saved the real bank, and puts the made-up one back. */
	@Subscribe(priority = -1)
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == InventoryID.BANK)
		{
			fillBank();
		}
	}

	@Subscribe(priority = -1)
	public void onGameStateChanged(GameStateChanged event)
	{
		clientThread.invokeLater(this::fillBank);
	}

	@Subscribe(priority = -1)
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		clientThread.invokeLater(this::fillBank);
	}

	/** Switches BIS Finder to this account (null: the real one). */
	private void use(TestAccount next)
	{
		if (next == account)
		{
			return;
		}
		account = next;
		BisFinderConfig real = configManager.getConfig(BisFinderConfig.class);
		set(plugin, "client", next == null ? client : pretend(client, next));
		set(plugin, "config", next == null ? real : withoutStoredGear(real));
		bank(plugin).clear();
		if (next == null)
		{
			call(plugin, "refreshFromSavedBank");
		}
		fillBank();
	}

	/** Puts the made-up bank back if BIS Finder has read the real one since. */
	@SuppressWarnings("unchecked")
	private void fillBank()
	{
		if (account == null || bank(plugin).equals(account.items))
		{
			return;
		}
		fill(plugin, account);
		int count = account.items.size();
		List<Gear> owned = (List<Gear>) call(plugin, "collectOwnedGear");
		BisFinderPanel panel = (BisFinderPanel) get(plugin, "panel");
		SwingUtilities.invokeLater(() ->
		{
			panel.setStatus("Bank loaded: " + count + " items.");
			panel.setOwnedItems(owned);
		});
	}

	static void fill(BisFinderPlugin plugin, TestAccount account)
	{
		bank(plugin).clear();
		bank(plugin).addAll(account.items);
	}

	@SuppressWarnings("unchecked")
	static Set<Integer> bank(BisFinderPlugin plugin)
	{
		return (Set<Integer>) get(plugin, "bankIds");
	}

	/** The game client, except that it describes this account: its levels and prayers, and nothing carried or worn. */
	static Client pretend(Client real, TestAccount a)
	{
		Player me = answer(Player.class, () -> real.getLocalPlayer(), Map.of("getCombatLevel", args -> a.combatLevel()));
		// a quest's state is asked for with a script, which leaves the answer on the stack: 2 for done, 1 for not started
		int[] quest = {1};
		return answer(Client.class, () -> real, Map.of(
			"runScript", args -> quest[0] = a.quests.contains(((Object[]) args[0])[1]) ? 2 : 1,
			"getIntStack", args -> quest.clone(),
			"getRealSkillLevel", args -> a.level((Skill) args[0]),
			"getItemContainer", args -> null,
			"getVarpValue", args -> 0,
			"getVarbitValue", args -> a.varbits.containsKey(args[0]) ? a.varbits.get(args[0]) : real.getVarbitValue((int) args[0]),
			"getLocalPlayer", args -> me));
	}

	/** The plugin's settings, leaving out gear the real account has stored elsewhere. */
	static BisFinderConfig withoutStoredGear(BisFinderConfig real)
	{
		return answer(BisFinderConfig.class, () -> real, Map.of("storedGear", args -> false));
	}

	private interface Source
	{
		Object get();
	}

	/** An object that answers some methods itself and passes the rest on. */
	private static <T> T answer(Class<T> type, Source real, Map<String, Function<Object[], Object>> answers)
	{
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
		{
			Function<Object[], Object> own = answers.get(method.getName());
			if (own != null)
			{
				return own.apply(args);
			}
			try
			{
				return method.invoke(real.get(), args);
			}
			catch (InvocationTargetException e)
			{
				throw e.getCause();
			}
		}));
	}

	static Object get(Object from, String field)
	{
		try
		{
			return field(field).get(from);
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}

	static void set(Object on, String field, Object value)
	{
		try
		{
			field(field).set(on, value);
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}

	private static Field field(String name) throws ReflectiveOperationException
	{
		Field f = BisFinderPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}

	static Object call(BisFinderPlugin plugin, String method)
	{
		try
		{
			Method m = BisFinderPlugin.class.getDeclaredMethod(method);
			m.setAccessible(true);
			return m.invoke(plugin);
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}
}
