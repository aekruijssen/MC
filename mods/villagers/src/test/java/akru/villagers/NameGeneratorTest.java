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
}
