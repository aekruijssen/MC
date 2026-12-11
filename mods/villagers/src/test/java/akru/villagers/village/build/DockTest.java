package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The dock: its plan, finding a stretch of shore for it, and when a village decides to build one. */
class DockTest {
	/** Ground at 64 (first free block) for z >= shoreZ, open water with its surface at 62 north of it. */
	static SiteFinder.Ground shore(int shoreZ, int landHeight, int waterHeight) {
		return new SiteFinder.Ground() {
			@Override
			public int height(int x, int z) {
				return z >= shoreZ ? landHeight : waterHeight;
			}

			@Override
			public boolean clear(int x, int z) {
				return z >= shoreZ;
			}

			@Override
			public boolean water(int x, int z) {
				return z < shoreZ;
			}
		};
	}

	static final SiteFinder.Ground ALL_LAND = new SiteFinder.Ground() {
		@Override
		public int height(int x, int z) {
			return 64;
		}

		@Override
		public boolean clear(int x, int z) {
			return true;
		}
	};

	@Test
	void theDockIsAPierOnPilesWithItsShoreEndNearestTheVillage() {
		Blueprint b = Blueprint.of(BuildingKind.DOCK);
		int w = BuildingKind.DOCK.width();
		int d = BuildingKind.DOCK.depth();
		for (int z = 0; z < d; z++) {
			for (int x = 0; x < w; x++) {
				int fx = x;
				int fz = z;
				assertTrue(b.blocks.stream().anyMatch(k -> k.y() == 0 && k.x() == fx && k.z() == fz
						&& (k.part() == Part.FLOOR || k.part() == Part.PILE)), "deck at " + x + "," + z);
			}
		}
		int pier = d - BuildingKind.DOCK_LAND_ROWS;
		assertTrue(b.blocks.stream().filter(k -> k.part() == Part.PILE).allMatch(k -> k.z() < pier), "piles only over the water");
		assertTrue(b.blocks.stream().anyMatch(k -> k.part() == Part.PILE && k.z() == 0), "the far end is held up");
		assertTrue(b.blocks.stream().anyMatch(k -> k.part() == Part.LIGHT && k.z() == 0), "a light at the far end");
		assertTrue(b.blocks.stream().anyMatch(k -> k.part() == Part.BARREL && k.z() >= pier), "barrels on the shore");
		assertFalse(b.blocks.stream().anyMatch(k -> k.y() == 1 && k.x() == 1 && k.z() >= pier), "the shore end is open to walk on");
	}

	@Test
	void aDockGoesOnTheShoreFacingTheVillage() {
		// the village sits 20 blocks inland from a shore along z = 0, with the sea to the north
		SiteFinder.Site s = SiteFinder.findShore(shore(0, 64, 63), 0, 20, BuildingKind.DOCK);
		assertNotNull(s);
		assertEquals("south", s.facing(), "its shore end faces the village");
		assertEquals(64, s.y());
		int landFrom = s.z() + s.depth() - BuildingKind.DOCK_LAND_ROWS;
		assertEquals(0, landFrom, "the last two rows are the first two of land");
		assertTrue(s.z() < 0, "and the rest is out over the water");
	}

	@Test
	void docksFaceTheVillageOnEverySideOfIt() {
		// sea to the east this time: x >= 0 is water
		SiteFinder.Ground east = new SiteFinder.Ground() {
			@Override
			public int height(int x, int z) {
				return x < 0 ? 64 : 63;
			}

			@Override
			public boolean clear(int x, int z) {
				return x < 0;
			}

			@Override
			public boolean water(int x, int z) {
				return x >= 0;
			}
		};
		SiteFinder.Site s = SiteFinder.findShore(east, -20, 0, BuildingKind.DOCK);
		assertNotNull(s);
		assertEquals("west", s.facing());
		assertEquals(BuildingKind.DOCK.depth(), s.width());
		assertEquals(-BuildingKind.DOCK_LAND_ROWS, s.x(), "the shore end on the last two columns of land");
	}

	@Test
	void noDockWithoutWaterOrAboveACliff() {
		assertNull(SiteFinder.findShore(ALL_LAND, 0, 0, BuildingKind.DOCK), "no water at all");
		assertNull(SiteFinder.findShore(shore(0, 70, 63), 0, 20, BuildingKind.DOCK), "the shore is a cliff high over the sea");
		assertNull(SiteFinder.findShore(shore(0, 64, 63), 0, 200, BuildingKind.DOCK), "the sea is too far away");
	}

	@Test
	void coastalVillagesBuildDocksForTheirVoyagesOrTheirFishermen() {
		var trade = Project.choose(10, 2, 30, 1000, 50, true, 50, 0, 50, true, 2, false);
		assertEquals(BuildingKind.DOCK, trade.getKey());
		assertTrue(trade.getValue().contains("by sea"));
		var fish = Project.choose(10, 2, 12, 1000, 50, true, 50, 0, 50, true, 0, false);
		assertEquals(BuildingKind.DOCK, fish.getKey());
		assertTrue(fish.getValue().contains("fish"));
		assertNull(Project.choose(10, 2, 30, 1000, 50, true, 50, 0, 50, true, 2, true), "unless they have one");
		assertNull(Project.choose(10, 2, 30, 1000, 50, true, 50, 0, 50, false, 2, false), "or they're inland");
		assertNull(Project.choose(4, 2, 30, 1000, 50, true, 50, 0, 50, true, 2, false), "or too small");
		assertEquals(BuildingKind.WATCHTOWER, Project.choose(10, 2, 30, 5, 50, false, 50, 0, 50, true, 2, false).getKey(), "safety first");
		assertTrue(Project.PROJECTS.contains(BuildingKind.DOCK));
	}

	@Test
	void aDockCostsMostlyWood() {
		Project p = Project.of(BuildingKind.DOCK, "test", "1Sp1");
		assertTrue(p.needs.get(akru.villagers.village.economy.Good.WOOD) > p.needs.getOrDefault(akru.villagers.village.economy.Good.STONE, 0.0));
		assertTrue(p.workNeeded > 0);
	}
}
