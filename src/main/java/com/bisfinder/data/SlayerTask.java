package com.bisfinder.data;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Which monsters count for a Slayer task, as named by RuneLite's Slayer plugin ("Blue dragons", "The Abyssal Sire"). */
public final class SlayerTask
{
	/** Tasks whose name is neither one of the wiki's Slayer categories nor a monster: the monsters or category they mean. */
	private static final Map<String, Set<String>> ALSO = new HashMap<>();

	static
	{
		also("Barrows Brothers", "Ahrim the Blighted", "Dharok the Wretched", "Guthan the Infested", "Karil the Tainted",
			"Torag the Corrupted", "Verac the Defiled");
		also("Dagannoth Kings", "Dagannoth Prime", "Dagannoth Rex", "Dagannoth Supreme");
		also("The Grotesque Guardians", "Dusk", "Dawn");
		also("The Cave Kraken Boss", "Kraken");
		also("Aviansies", "Aviansie");
		also("Fleshcrawlers", "Flesh Crawlers");
	}

	private static void also(String task, String... names)
	{
		ALSO.put(plain(task), Arrays.stream(names).map(SlayerTask::plain).collect(Collectors.toCollection(HashSet::new)));
	}

	private SlayerTask()
	{
	}

	/** Whether killing this monster counts for the task. */
	public static boolean covers(String task, Monster m)
	{
		if (!m.sl || task == null || task.trim().isEmpty())
		{
			return false;
		}
		String wanted = plain(task);
		Set<String> names = ALSO.getOrDefault(wanted, Collections.singleton(wanted));
		if (names.contains(plain(m.n)))
		{
			return true;
		}
		if (m.tk == null)
		{
			// the wiki gives it no task: go by its name
			return plain(m.n).contains(wanted);
		}
		return Arrays.stream(m.tk).anyMatch(t -> names.contains(plain(t)));
	}

	/**
	 * The one to start on when several monsters count for a task: the one it's named after, or else the first regular
	 * monster. Null for an empty list.
	 */
	public static Monster first(String task, List<Monster> covered)
	{
		String wanted = plain(task);
		Monster regular = null;
		for (Monster m : covered)
		{
			if (plain(m.n).equals(wanted))
			{
				return m;
			}
			if (regular == null && !m.bo)
			{
				regular = m;
			}
		}
		return regular != null || covered.isEmpty() ? regular : covered.get(0);
	}

	/** A name to compare by: lower case, without "the" in front or a plural ending. */
	private static String plain(String s)
	{
		String t = s.trim().toLowerCase(Locale.ROOT);
		if (t.startsWith("the "))
		{
			t = t.substring(4);
		}
		if (t.endsWith("ies"))
		{
			return t.substring(0, t.length() - 3) + "y";
		}
		return t.endsWith("s") && !t.endsWith("ss") ? t.substring(0, t.length() - 1) : t;
	}
}
