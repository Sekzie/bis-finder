package com.bisfinder.data;

import com.google.gson.Gson;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SlayerTaskTest
{
	private final GameData data = new GameData(new Gson());

	private List<Monster> covered(String task)
	{
		return data.getMonsters().stream().filter(m -> SlayerTask.covers(task, m)).collect(Collectors.toList());
	}

	private Set<String> names(String task)
	{
		return covered(task).stream().map(m -> m.n).collect(Collectors.toSet());
	}

	@Test
	public void tasksCoverTheMonstersThatCount()
	{
		assertTrue(names("Blue dragons").contains("Vorkath"));
		assertTrue(names("Black demons").contains("Demonic gorilla"));
		assertTrue(names("Spiders").contains("Sarachnis"));
		assertTrue(names("Aviansies").contains("Kree'arra"));
		assertEquals(6, names("Barrows Brothers").size());
		assertEquals(3, names("Dagannoth Kings").size());
		assertEquals(2, names("The Grotesque Guardians").size());
		assertEquals(Set.of("Kraken"), names("The Cave Kraken Boss"));
		assertEquals(Set.of("Abyssal Sire"), names("The Abyssal Sire"));
		assertEquals(Set.of("Zulrah"), names("Zulrah"));
		// a name inside another name isn't enough
		assertFalse(names("Rats").contains("Pirate"));
		assertFalse(names("Bats").stream().anyMatch(n -> n.contains("Combat")));
		assertTrue(covered("").isEmpty());
		assertTrue(covered(null).isEmpty());
	}

	@Test
	public void picksTheMonsterTheTaskIsNamedAfter()
	{
		assertEquals("Abyssal demon", SlayerTask.first("Abyssal demons", covered("Abyssal demons")).n);
		assertEquals("Blue dragon", SlayerTask.first("Blue dragons", covered("Blue dragons")).n);
		assertEquals("Cerberus", SlayerTask.first("Cerberus", covered("Cerberus")).n);
		assertFalse("a regular spider before Sarachnis", SlayerTask.first("Spiders", covered("Spiders")).bo);
	}

	@Test
	public void monstersSeenInTheGameAreFound()
	{
		assertEquals("Sarachnis", data.forNpc(8713, "Sarachnis", 318).n);
		// an id the data doesn't have: by name and level
		Monster demon = data.forNpc(-5, "Abyssal demon", 124);
		assertEquals("Abyssal demon", demon.n);
		assertEquals(124, demon.lvl);
		Monster goblin = data.forNpc(-5, "Goblin", 5);
		assertEquals(5, goblin.lvl);
		assertNull(data.forNpc(-5, "Banker", 0));
	}
}
