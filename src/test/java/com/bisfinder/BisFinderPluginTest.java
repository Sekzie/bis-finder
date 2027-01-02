package com.bisfinder;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Run this main() from IntelliJ to launch RuneLite with the plugin loaded, and the made-up accounts to test it with. */
public class BisFinderPluginTest
{
	@SuppressWarnings("unchecked") // loadBuiltin takes a generic varargs array of plugin classes
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(BisFinderPlugin.class, TestAccountPlugin.class);
		RuneLite.main(args);
	}
}
