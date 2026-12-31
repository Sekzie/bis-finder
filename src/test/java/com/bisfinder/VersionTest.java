package com.bisfinder;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** The panel footer's version comes from a plain resource, so it also works in Plugin Hub builds. */
public class VersionTest
{
	@Test
	public void versionFileIsPackagedAndPlain() throws Exception
	{
		try (InputStream in = VersionTest.class.getResourceAsStream("/com/bisfinder/version.properties"))
		{
			assertNotNull("version.properties is missing", in);
			Properties pr = new Properties();
			pr.load(in);
			String v = pr.getProperty("version", "");
			assertTrue("not a plain version number: " + v, v.matches("\\d+\\.\\d+\\.\\d+"));
		}
	}

	/** The Plugin Hub list shows the version in runelite-plugin.properties (or the commit hash if it's blank). */
	@Test
	public void hubVersionMatchesTheFooter() throws Exception
	{
		Properties hub = new Properties();
		Properties footer = new Properties();
		try (InputStream h = new FileInputStream("runelite-plugin.properties");
			InputStream f = VersionTest.class.getResourceAsStream("/com/bisfinder/version.properties"))
		{
			hub.load(h);
			footer.load(f);
		}
		assertEquals("set the same version in runelite-plugin.properties and version.properties",
			footer.getProperty("version"), hub.getProperty("version"));
	}
}
