package akru.villagers.core;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SeededRandomTest {
	@Test
	void sameInputsSameSequence() {
		UUID id = UUID.randomUUID();
		assertEquals(SeededRandom.of(123, id, "name").nextLong(), SeededRandom.of(123, id, "name").nextLong());
		assertEquals(SeededRandom.of(123, 99L, "village").nextLong(), SeededRandom.of(123, 99L, "village").nextLong());
	}

	@Test
	void differentInputsDiffer() {
		UUID id = UUID.randomUUID();
		long base = SeededRandom.of(123, id, "name").nextLong();
		assertNotEquals(base, SeededRandom.of(124, id, "name").nextLong());
		assertNotEquals(base, SeededRandom.of(123, UUID.randomUUID(), "name").nextLong());
		assertNotEquals(base, SeededRandom.of(123, id, "traits").nextLong());
	}
}
