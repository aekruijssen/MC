package akru.villagers.village.build;

import akru.villagers.village.economy.Good;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/** The port: its plan with the moored ship, finding a shore for it, when a village builds one, and the ship's cargo. */
class PortTest {
	/** A shore along z = shoreZ that wiggles: every fourth column the land runs two rows further out. */
	static SiteFinder.Ground wiggly(int shoreZ) {
		return new SiteFinder.Ground() {
			boolean land(int x, int z) {
				return z >= shoreZ - (Math.floorMod(x, 4) == 0 ? 2 : 0);
			}

			@Override
			public int height(int x, int z) {
				return land(x, z) ? 64 : 63;
			}

			@Override
			public boolean clear(int x, int z) {
				return land(x, z);
			}

			@Override
			public boolean water(int x, int z) {
				return !land(x, z);
			}
		};
	}

	@Test
	void thePortHasAWharfAPierAndAShipWithAHold() {
		Blueprint b = Blueprint.of(BuildingKind.PORT);
		int w = BuildingKind.PORT.width();
		int d = BuildingKind.PORT.depth();
		assertTrue(b.blocks.stream().allMatch(k -> k.x() >= 0 && k.x() < w && k.z() >= 0 && k.z() < d), "all inside the footprint");
		int wharf = d - BuildingKind.DOCK_LAND_ROWS - SiteFinder.WHARF_ROWS;
		for (int x = 0; x < w; x++) {
			int fx = x;
			assertTrue(b.blocks.stream().anyMatch(k -> k.y() == 0 && k.x() == fx && k.z() == wharf), "the wharf runs the width at " + x);
		}
		for (int z = 0; z < wharf; z++) {
			int fz = z;
			assertTrue(b.blocks.stream().anyMatch(k -> k.y() == 0 && k.x() == 6 && k.z() == fz), "the pier runs out at " + z);
		}
		for (int[] h : Blueprint.PORT_HOLD) {
			assertTrue(b.blocks.stream().anyMatch(k -> k.part() == Part.CHEST && k.x() == h[0] && k.z() == h[1] && k.y() == 1), "a chest in the hold");
		}
		assertTrue(b.blocks.stream().filter(k -> k.part() == Part.MAST).count() >= 14, "two tall masts");
		assertTrue(b.blocks.stream().anyMatch(k -> k.part() == Part.SAIL), "sails");
		assertTrue(b.blocks.stream().anyMatch(k -> k.part() == Part.HULL && k.y() < 0), "the hull sits down in the water");
		int[] ship = Blueprint.PORT_SHIP;
		assertTrue(ship[1] < 5, "the ship lies beside the pier, not on it");
		// the boats' berths and the landing are open water off the pier
		for (int[] berth : new int[][]{Blueprint.PORT_BERTHS[0], Blueprint.PORT_BERTHS[1], Blueprint.PORT_LANDING}) {
			assertFalse(b.blocks.stream().anyMatch(k -> k.x() == berth[0] && k.z() == berth[1]), "a berth is clear water");
			assertFalse(b.blocks.stream().anyMatch(k -> k.part() == Part.FENCE && k.x() == 7 && k.z() == berth[1]), "no rail in the way of a berth");
		}
	}

	@Test
	void aPortFindsRoomOnAShoreThatIsNotStraight() {
		SiteFinder.Site s = SiteFinder.findShore(wiggly(0), 0, 20, BuildingKind.PORT);
		assertNotNull(s, "a port goes on a wiggly shore");
		assertEquals("south", s.facing(), "facing the village inland");
		assertEquals(64, s.y());
		// a dock still wants a straight shore under its land end, but finds one between the wiggles
		assertNotNull(SiteFinder.findShore(DockTest.shore(0, 64, 63), 0, 20, BuildingKind.PORT));
	}

	@Test
	void noPortOnLandOrAtACliff() {
		assertNull(SiteFinder.findShore(DockTest.ALL_LAND, 0, 0, BuildingKind.PORT));
		assertNull(SiteFinder.findShore(DockTest.shore(0, 70, 63), 0, 20, BuildingKind.PORT));
	}

	@Test
	void aBusyTradingVillageWithADockBuildsAPort() {
		assertTrue(Ports.wanted(20, true, false, 3, 60));
		assertFalse(Ports.wanted(20, false, false, 3, 60), "a dock first");
		assertFalse(Ports.wanted(20, true, true, 3, 60), "only one port");
		assertFalse(Ports.wanted(8, true, false, 3, 60), "too small");
		assertFalse(Ports.wanted(20, true, false, 1, 60), "too few sea routes");
		assertFalse(Ports.wanted(20, true, false, 3, 20), "not keen on trade");
		var choice = Project.choose(20, 3, 20, 999, 10, false, 60, 3, 50, true, 3, true, false);
		assertNotNull(choice);
		assertEquals(BuildingKind.PORT, choice.getKey());
		var none = Project.choose(20, 3, 20, 999, 10, false, 60, 3, 50, true, 3, true, true);
		assertTrue(none == null || none.getKey() != BuildingKind.PORT);
		assertTrue(Project.PROJECTS.contains(BuildingKind.PORT));
		assertTrue(Project.of(BuildingKind.PORT, "", "").needs.get(Good.WOOD) > Project.of(BuildingKind.DOCK, "", "").needs.get(Good.WOOD));
	}

	@Test
	void shipsBringWhatTheirVillageHasMostOfAndTheHoldHasALimit() {
		Map<Good, Double> stock = new TreeMap<>();
		stock.put(Good.FISH, 200.0);
		stock.put(Good.WOOL, 40.0);
		stock.put(Good.STONE, 5.0);
		stock.put(Good.ARMS, 500.0);
		Map<String, Integer> cargo = Ports.cargo(stock);
		assertEquals(Map.of("minecraft:cod", Ports.LOAD, "minecraft:white_wool", 10), cargo, "the two goods it has most of, no weapons");
		assertTrue(Ports.cargo(Map.of(Good.FISH, 2.0)).isEmpty(), "nothing to spare");
		Map<String, Integer> fitted = Ports.fit(cargo, Ports.HOLD_CAP - 20);
		assertEquals(20, fitted.values().stream().mapToInt(Integer::intValue).sum(), "only what the hold has room for");
		assertTrue(Ports.fit(cargo, Ports.HOLD_CAP).isEmpty());
		Map<String, Integer> out = Ports.outgoing(Map.of("minecraft:cod", 40, "minecraft:wheat", 5, "minecraft:leather", 9));
		assertEquals(Map.of("minecraft:cod", Ports.LOAD, "minecraft:leather", 9), out);
	}

	@Test
	void thePlanTurnsWithThePort() {
		int w = BuildingKind.PORT.width();
		int d = BuildingKind.PORT.depth();
		assertArrayEquals(new int[]{1, 6}, Ports.at("south", 1, 6));
		assertArrayEquals(new int[]{w - 2, d - 7}, Ports.at("north", 1, 6));
	}
}
