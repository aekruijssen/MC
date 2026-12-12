package akru.villagers;

import akru.villagers.content.NameGenerator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class NameGeneratorTest {
	@Test
	void joinsSuffixesAndAvoidsTakenNames() {
		Random r = new Random(1);
		String a = NameGenerator.settlementName(List.of("Ash"), List.of("Ford"), r, Set.of());
		assertEquals("Ashford", a);
		String b = NameGenerator.settlementName(List.of("Kestrel"), List.of(" Ford"), r, Set.of());
		assertEquals("Kestrel Ford", b);
		String c = NameGenerator.settlementName(List.of("Ash"), List.of("ford"), r, Set.of("Ashford"));
		assertNotEquals("Ashford", c);
		assertTrue(c.startsWith("Ashford "));
	}

	@Test
	void fallsBackOnEmptyLists() {
		assertEquals("X", NameGenerator.pick(List.of(), new Random(), "X"));
	}

	@Test
	void whenEveryNameIsTakenEachNewVillageStillGetsItsOwn() {
		Random r = new Random(3);
		java.util.Set<String> taken = new java.util.HashSet<>();
		for (int i = 0; i < 30; i++) {
			String name = NameGenerator.settlementName(List.of("Bjorn"), List.of("skog"), r, taken);
			assertTrue(taken.add(name), "a second " + name);
		}
		assertTrue(taken.contains("Bjornskog South"));
		assertTrue(taken.contains("Bjornskog II"));
	}
}
