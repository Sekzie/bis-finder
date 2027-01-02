package com.bisfinder.calc;

import java.util.List;
import java.util.stream.Collectors;

/** The Arceuus spells the search would try, by name. */
public final class SpellsForTest
{
	private SpellsForTest()
	{
	}

	public static List<String> arceuus(int level, boolean kingdomDivided)
	{
		return Spell.candidates(level, false, true, kingdomDivided).stream().filter(s -> s.book == Spell.Book.ARCEUUS)
			.map(s -> s.displayName).collect(Collectors.toList());
	}
}
