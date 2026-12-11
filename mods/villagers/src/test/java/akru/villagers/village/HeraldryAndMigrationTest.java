package akru.villagers.village;

import akru.villagers.village.society.CultureValue;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class HeraldryAndMigrationTest {
	@Test
	void armsAreReproducibleAndShowWhatTheVillageValues() {
		Heraldry a = Heraldry.generate("plains", CultureValue.PIETY, false, new Random(5));
		Heraldry b = Heraldry.generate("plains", CultureValue.PIETY, false, new Random(5));
		assertEquals(a.blazon, b.blazon);
		assertEquals(a.layers, b.layers);
		assertTrue(a.blazon.contains("a cross"), a.blazon);
		assertTrue(a.layers.stream().anyMatch(l -> l.pattern().equals("straight_cross")));
		assertTrue(Heraldry.generate("desert", CultureValue.MARTIAL, false, new Random(1)).blazon.contains("saltire"));
	}

	@RepeatedTest(50)
	void chargesStandOutFromTheField() {
		Random r = new Random();
		String[] styles = {"plains", "desert", "savanna", "taiga", "snow", "jungle", "swamp", "generic", "unknown"};
		CultureValue v = CultureValue.values()[r.nextInt(CultureValue.values().length)];
		Heraldry h = Heraldry.generate(styles[r.nextInt(styles.length)], v, r.nextBoolean(), new Random(r.nextLong()));
		assertFalse(h.blazon.isBlank());
		assertTrue(Character.isUpperCase(h.blazon.charAt(0)));
		assertFalse(h.layers.isEmpty());
		for (Heraldry.Layer l : h.layers) {
			assertNotEquals(h.field, l.colour(), "a layer the same colour as the field vanishes: " + h.blazon);
		}
	}

	@Test
	void waterVillagesGetWaves() {
		Heraldry h = Heraldry.generate("plains", CultureValue.COMMUNITY, true, new Random(3));
		assertTrue(h.blazon.contains("waves"));
		assertEquals("triangles_bottom", h.layers.get(h.layers.size() - 1).pattern());
	}

	@Test
	void styleComesFromTheVillageOrItsCulture() {
		assertEquals("snow", Heraldry.style("minecraft:village_snowy", List.of()));
		assertEquals("desert", Heraldry.style(null, List.of("minecraft:desert")));
		assertEquals("generic", Heraldry.style("othermod:castle", List.of("othermod:knight")));
	}

	@Test
	void thrivingVillagesDrawNewcomers() {
		double good = Migration.attractiveness(80, 80, 80, 40, 80, 0.8f);
		double bad = Migration.attractiveness(20, 25, 30, 2, 80, 0.8f);
		double closed = Migration.attractiveness(80, 80, 80, 40, 0, 0.1f);
		assertTrue(good > bad && good > closed);
		assertTrue(Migration.arrivalChance(good, 3, 10) > 0);
		assertEquals(0, Migration.arrivalChance(good, 0, 10), "no free bed, no newcomer");
		assertEquals(0, Migration.arrivalChance(bad, 5, 10));
		assertTrue(Migration.arrivalChance(good, 3, 80) < Migration.arrivalChance(good, 3, 10), "big villages grow more slowly");
	}

	@Test
	void unhappinessDrivesPeopleAwayUnlessSomethingHoldsThem() {
		assertEquals(0, Migration.leaveChance(5, 0, 0, false, false), "a bad week isn't enough");
		double alone = Migration.leaveChance(30, 0, 0, false, false);
		assertTrue(alone > 0);
		assertTrue(Migration.leaveChance(30, 2, 0, false, false) < alone, "family holds them");
		assertTrue(Migration.leaveChance(30, 0, 4, false, false) < alone, "so do friends");
		assertTrue(Migration.leaveChance(30, 0, 0, true, false) < alone, "and office");
		assertEquals(0, Migration.leaveChance(60, 0, 0, false, true), "children don't leave alone");
		assertTrue(Migration.leaveChance(1000, 0, 0, false, false) <= 0.25);
	}
}
