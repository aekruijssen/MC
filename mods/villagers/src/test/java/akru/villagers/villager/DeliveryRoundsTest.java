package akru.villagers.villager;

import akru.villagers.village.Village;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DeliveryRoundsTest {
	static Village with(BuildingKind... kinds) {
		Village v = new Village(1);
		for (BuildingKind k : kinds) {
			Building b = new Building();
			b.kind = k;
			v.buildings.add(b);
		}
		return v;
	}

	@Test
	void theStoresFirstThenTheTavernsHoneyAndMilk() {
		Map<String, Integer> load = new LinkedHashMap<>();
		load.put("minecraft:honey_bottle", 2);
		load.put("minecraft:wheat", 10);
		load.put("minecraft:milk_bucket", 1);
		var rounds = DutyLife.rounds(with(BuildingKind.STOREHOUSE, BuildingKind.TAVERN), load);
		assertEquals(List.of(BuildingKind.STOREHOUSE, BuildingKind.TAVERN), List.copyOf(rounds.keySet()), "the stores first");
		assertEquals(Map.of("minecraft:wheat", 10), rounds.get(BuildingKind.STOREHOUSE));
		assertEquals(Map.of("minecraft:honey_bottle", 2, "minecraft:milk_bucket", 1), rounds.get(BuildingKind.TAVERN));
	}

	@Test
	void withNoTavernTheHoneyGoesToTheStores() {
		var rounds = DutyLife.rounds(with(BuildingKind.STOREHOUSE), Map.of("minecraft:honey_bottle", 2, "minecraft:sugar_cane", 5));
		assertEquals(List.of(BuildingKind.STOREHOUSE), List.copyOf(rounds.keySet()));
		assertTrue(DutyLife.rounds(with(BuildingKind.LIBRARY), Map.of("minecraft:wheat", 3)).isEmpty(), "nowhere to take wheat with no stores");
		assertEquals(List.of(BuildingKind.LIBRARY), List.copyOf(DutyLife.rounds(with(BuildingKind.LIBRARY), Map.of("minecraft:sugar_cane", 3)).keySet()),
				"but the library takes its cane");
	}

	@Test
	void theHealerTakesHerbsAndWax() {
		var rounds = DutyLife.rounds(with(BuildingKind.STOREHOUSE, BuildingKind.HEALER), Map.of("minecraft:honeycomb", 1, "minecraft:fern", 3));
		assertEquals(List.of(BuildingKind.HEALER), List.copyOf(rounds.keySet()));
		assertEquals(Map.of("minecraft:honeycomb", 1, "minecraft:fern", 3), rounds.get(BuildingKind.HEALER));
		assertEquals(List.of(BuildingKind.STOREHOUSE), List.copyOf(DutyLife.rounds(with(BuildingKind.STOREHOUSE), Map.of("minecraft:fern", 3)).keySet()),
				"with no healer, the stores");
	}
}
