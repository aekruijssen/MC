package akru.villagers.village.build;

import akru.villagers.village.economy.Good;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FarmsTest {
	static Map<Good, Double> plenty() {
		Map<Good, Double> m = new EnumMap<>(Good.class);
		for (Good g : Good.values()) {
			m.put(g, 100.0);
		}
		return m;
	}

	@Test
	void aVillageBuildsTheFarmItsShortOf() {
		Map<Good, Double> days = plenty();
		days.put(Good.GRAIN, 4.0);
		Farms.Plan p = Farms.wanted(8, Map.of(), List.of(), days, false, false, false);
		assertEquals(BuildingKind.CROP_FARM, p.kind());
		assertEquals("wheat", p.crop(), "wheat for bread when bread runs low");
		days = plenty();
		days.put(Good.PAPER, 2.0);
		p = Farms.wanted(8, Map.of(), List.of(), days, false, true, false);
		assertEquals("sugar_cane", p.crop(), "cane for the library's paper");
		assertNull(Farms.wanted(8, Map.of(), List.of(), days, false, false, false), "no library, no call for paper");
		days = plenty();
		days.put(Good.MEAT, 3.0);
		assertEquals(BuildingKind.COW_FARM, Farms.wanted(8, Map.of(), List.of(), days, false, false, false).kind());
		assertEquals(BuildingKind.BEE_FARM, Farms.wanted(8, Map.of(), List.of(), plenty(), true, false, false).kind(), "honey for the tavern");
		days = plenty();
		days.put(Good.FISH, 1.0);
		assertNull(Farms.wanted(8, Map.of(), List.of(), days, false, false, false), "no fish pond away from the water");
		assertEquals(BuildingKind.FISH_FARM, Farms.wanted(8, Map.of(), List.of(), days, false, false, true).kind());
	}

	@Test
	void farmsAreKeptInProportionToTheVillage() {
		Map<Good, Double> days = plenty();
		days.put(Good.GRAIN, 1.0);
		assertNull(Farms.wanted(2, Map.of(), List.of(), days, true, true, true), "a couple of people don't build farms");
		assertNull(Farms.wanted(6, Map.of(BuildingKind.CROP_FARM, 3), List.of("wheat", "wheat", "wheat"), days, false, false, false),
				"enough farms for six");
		days = plenty();
		days.put(Good.PRODUCE, 1.0);
		Farms.Plan p = Farms.wanted(20, Map.of(BuildingKind.CROP_FARM, 1), List.of("potatoes"), days, false, false, false);
		assertEquals("carrots", p.crop(), "a different crop from the field they have");
	}

	@Test
	void eachFarmHasItsTradeAndItsGoodsGoWhereTheyreWanted() {
		assertTrue(Farms.works("minecraft:shepherd", BuildingKind.SHEEP_FARM));
		assertTrue(Farms.works("minecraft:butcher", BuildingKind.COW_FARM) && Farms.works("minecraft:butcher", BuildingKind.POULTRY_FARM));
		assertTrue(Farms.works("minecraft:farmer", BuildingKind.BEE_FARM) && Farms.works("minecraft:farmer", BuildingKind.ORCHARD));
		assertFalse(Farms.works("minecraft:farmer", BuildingKind.HOUSE));
		assertEquals(BuildingKind.TAVERN, Farms.destination("minecraft:honey_bottle"));
		assertEquals(BuildingKind.TAVERN, Farms.destination("minecraft:milk_bucket"));
		assertEquals(BuildingKind.LIBRARY, Farms.destination("minecraft:sugar_cane"));
		assertNull(Farms.destination("minecraft:wheat"), "wheat goes to the stores");
		assertTrue(Farms.yield(BuildingKind.CROP_FARM, "wheat").containsKey(Good.GRAIN));
		assertTrue(Farms.yield(BuildingKind.CROP_FARM, "sugar_cane").containsKey(Good.PAPER));
		for (BuildingKind k : BuildingKind.values()) {
			if (Farms.farm(k)) {
				assertEquals(Layout.Zone.FARM, Layout.zone(k), k + " is out with the farms");
				assertFalse(Farms.yield(k, null).isEmpty(), k + " yields something");
			}
		}
	}

	@Test
	void farmsAreFencedWithAGateAndTheFieldsWatered() {
		for (BuildingKind k : BuildingKind.values()) {
			if (!Farms.farm(k)) {
				continue;
			}
			Blueprint b = Blueprint.of(k, 0);
			assertEquals(1, b.blocks.stream().filter(x -> x.part() == Part.GATE).count(), k + " has one gate");
			assertTrue(b.blocks.stream().filter(x -> x.part() == Part.FENCE).count() >= 2 * (k.width() + k.depth()) - 6, k + " is fenced round");
		}
		for (int v = 0; v < Farms.CROPS.size(); v++) {
			Blueprint b = Blueprint.of(BuildingKind.CROP_FARM, v);
			assertEquals(Farms.CROPS.get(v), b.crop);
			List<Blueprint.Block> water = b.blocks.stream().filter(x -> x.part() == Part.WATER).toList();
			assertFalse(water.isEmpty());
			for (Blueprint.Block x : b.blocks) {
				if (x.part() == Part.FARMLAND) {
					assertTrue(water.stream().anyMatch(w -> Math.abs(w.x() - x.x()) <= 4 && Math.abs(w.z() - x.z()) <= 4), "farmland in reach of water");
				}
				if (x.part() == Part.CANE && x.y() == 1) {
					assertTrue(water.stream().anyMatch(w -> Math.abs(w.x() - x.x()) + Math.abs(w.z() - x.z()) == 1), "cane right by water at " + x);
				}
			}
		}
		Blueprint pond = Blueprint.of(BuildingKind.FISH_FARM, 0);
		assertTrue(pond.blocks.stream().anyMatch(x -> x.part() == Part.WATER && x.y() == -1), "the pond is two deep");
		assertEquals(3, Blueprint.of(BuildingKind.BEE_FARM, 0).blocks.stream().filter(x -> x.part() == Part.BEEHIVE).count());
	}
}
