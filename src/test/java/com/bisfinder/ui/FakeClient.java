package com.bisfinder.ui;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.concurrent.ScheduledExecutorService;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;

/** RuneLite's item and sprite managers without a game behind them: pictures never load, everything else works. */
final class FakeClient
{
	private FakeClient()
	{
	}

	static ItemManager items()
	{
		return make(ItemManager.class);
	}

	static SpriteManager sprites()
	{
		return make(SpriteManager.class);
	}

	/** An interface whose methods all return nothing (0, false or null). */
	private static <T> T empty(Class<T> type)
	{
		return type.cast(Proxy.newProxyInstance(FakeClient.class.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
		{
			Class<?> r = method.getReturnType();
			return r == boolean.class ? (Object) false : r == int.class ? (Object) 0 : r == long.class ? (Object) 0L
				: r == double.class ? (Object) 0.0 : null;
		}));
	}

	private static <T> T make(Class<T> type)
	{
		try
		{
			Constructor<?> c = type.getDeclaredConstructors()[0];
			c.setAccessible(true);
			Class<?>[] wanted = c.getParameterTypes();
			Object[] args = new Object[wanted.length];
			for (int i = 0; i < wanted.length; i++)
			{
				args[i] = wanted[i] == Client.class || wanted[i] == ScheduledExecutorService.class || wanted[i] == RuneLiteConfig.class
					? empty(wanted[i]) : wanted[i] == EventBus.class ? new EventBus() : wanted[i] == ClientThread.class
					? make(ClientThread.class) : null;
			}
			Object made = c.newInstance(args);
			for (Field f : type.getDeclaredFields())
			{
				if (f.getType() == Client.class)
				{
					f.setAccessible(true);
					f.set(made, empty(Client.class));
				}
			}
			return type.cast(made);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}
}
