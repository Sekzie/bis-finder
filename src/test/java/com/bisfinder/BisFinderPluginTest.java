package com.bisfinder;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Run this main() from IntelliJ to launch RuneLite with the plugin loaded. */
public class BisFinderPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(BisFinderPlugin.class);
		RuneLite.main(args);
	}
}
