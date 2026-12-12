package akru.villagers.village.economy;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class KitchenTest {
	@Test
	void theCookMakesWhatThePantryAllowsAndVariesTheMenu() {
		Map<String, Integer> pantry = new HashMap<>(Map.of("minecraft:beetroot", 12, "minecraft:wheat", 6, "minecraft:beef", 1,
				"minecraft:bowl", 16));
		Map<String, Integer> made = Kitchen.cook(pantry, 4);
		assertTrue(made.containsKey("minecraft:beetroot_soup") && made.containsKey("minecraft:bread") && made.containsKey("minecraft:cooked_beef"),
				"soup, bread and a steak, not four of the same: " + made);
		assertEquals(16, pantry.get("minecraft:bowl"), "bowls are simply to hand");
		assertFalse(pantry.containsKey("minecraft:beef"), "the beef was cooked");
		// nothing to cook with, nothing made
		assertTrue(Kitchen.cook(new HashMap<>(Map.of("minecraft:beetroot", 5)), 3).isEmpty(), "five beetroot don't make a soup");
	}

	@Test
	void supperIsServedFromWhatsBeenMade() {
		Map<String, Integer> pantry = new HashMap<>(Map.of("minecraft:mushroom_stew", 1, "minecraft:beetroot", 6));
		assertEquals("minecraft:mushroom_stew", Kitchen.serve(pantry, new Random(1)));
		assertNull(Kitchen.serve(pantry, new Random(1)), "raw beetroot isn't supper");
		pantry.put("minecraft:honey_bottle", 1);
		assertEquals("minecraft:honey_bottle", Kitchen.serve(pantry, new Random(1)), "but a drink is");
	}

	@Test
	void theCookFetchesOnlyWhatTheVillageCanSpare() {
		Map<Good, Double> plenty = new EnumMap<>(Good.class);
		plenty.put(Good.PRODUCE, 80.0);
		plenty.put(Good.GRAIN, 80.0);
		plenty.put(Good.MEAT, 2.0);
		Map<String, Integer> list = Kitchen.shopping(plenty, new HashMap<>());
		assertTrue(list.containsKey("minecraft:beetroot") && list.containsKey("minecraft:wheat"));
		assertFalse(list.containsKey("minecraft:beef"), "two scraps of meat stay in the stores");
		Map<String, Integer> full = new HashMap<>(Map.of("minecraft:bread", 20));
		assertTrue(Kitchen.shopping(plenty, full).isEmpty(), "not while the pantry's full");
	}
}
