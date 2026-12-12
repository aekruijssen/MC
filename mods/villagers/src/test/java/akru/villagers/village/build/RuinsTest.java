package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Ruins: what falls and what weathers, a lost village's fate, the diary and the graves. */
class RuinsTest {
	static double gone(int y, int height, double severity) {
		Random r = new Random(1);
		int n = 0;
		for (int i = 0; i < 4000; i++) {
			n += Ruins.fate(y, height, severity, r) == Ruins.Fate.GONE ? 1 : 0;
		}
		return n / 4000.0;
	}

	@Test
	void roofsFallFirstAndOldRuinsHaveLessLeft() {
		assertEquals(0, gone(5, 6, 0), "nothing falls in a building left whole");
		assertTrue(gone(5, 6, 0.5) > 2 * gone(0, 6, 0.5), "the roof goes before the ground floor");
		assertTrue(gone(3, 6, 0.8) > gone(3, 6, 0.35), "an old ruin has less standing");
		assertTrue(Ruins.severity(150) > Ruins.severity(20));
		assertTrue(Ruins.severity(10000) < 1, "something's always left");
	}

	@Test
	void glassDoorsAndFurnishingsGoAndStoneWeathers() {
		for (String id : List.of("minecraft:glass_pane", "minecraft:oak_door", "minecraft:red_bed", "minecraft:lantern", "minecraft:wall_torch",
				"minecraft:barrel", "minecraft:lectern", "minecraft:white_carpet", "minecraft:oak_wall_sign")) {
			assertTrue(Ruins.fragile(id), id);
		}
		for (String id : List.of("minecraft:cobblestone", "minecraft:oak_planks", "minecraft:oak_log", "minecraft:stone_bricks")) {
			assertFalse(Ruins.fragile(id), id);
		}
		Random r = new Random(2);
		assertEquals("minecraft:mossy_cobblestone", Ruins.weathered("minecraft:cobblestone", r));
		assertTrue(List.of("minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks").contains(Ruins.weathered("minecraft:stone_bricks", r)));
		assertEquals("minecraft:coarse_dirt", Ruins.weathered("minecraft:dirt_path", r));
		assertNull(Ruins.weathered("minecraft:oak_planks", r));
	}

	@Test
	void aLostVillageMetAnEndItsNeighboursRemember() {
		Random r = new Random(3);
		boolean enemy = false;
		boolean heirs = false;
		for (int i = 0; i < 200; i++) {
			String f = Ruins.fate(r, "Brook", "Ashford");
			enemy |= f.contains("Brook");
			heirs |= f.contains("Ashford");
			assertFalse(f.isBlank());
		}
		assertTrue(enemy && heirs, "raiders from a real village, or its people went to one");
		for (int i = 0; i < 50; i++) {
			String f = Ruins.fate(r, null, null);
			assertFalse(f.contains("null"), f);
		}
		for (int i = 0; i < 50; i++) {
			int[] at = Ruins.whereLost(r);
			double d = Math.hypot(at[0], at[1]);
			assertTrue(d >= 88 && d <= 182, "some way off: " + d);
		}
	}

	@Test
	void theDiaryIsPagedAndTheGravesSayWhoLiesThere() {
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < 40; i++) {
			lines.add("12 Spring, Year " + i + "  Something happened in the village that day, and it was written down.");
		}
		List<String> pages = Ruins.diary("The last days of Ashford.", lines);
		assertTrue(pages.size() > 5);
		assertTrue(pages.get(0).startsWith("The last days of Ashford."));
		assertTrue(pages.stream().allMatch(p -> p.length() <= Ruins.PAGE), "every page fits");
		assertTrue(String.join("", pages).contains("Year 39"), "nothing lost");
		assertEquals(List.of("Here lies", "Hilda", "Moss", "3 Summer, Year 2"), Ruins.epitaph("Hilda", "Moss", "3 Summer, Year 2"));
		assertEquals(List.of("c", "d"), Ruins.lastLines(List.of("a", "b", "c", "d"), 2));
	}
}
