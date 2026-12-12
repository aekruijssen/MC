package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BuildingPlansTest {
	@Test
	void plansStayWithinTheirFootprintAndMargin() {
		for (BuildingKind k : BuildingKind.values()) {
			Blueprint b = Blueprint.of(k);
			assertFalse(b.blocks.isEmpty());
			Set<String> seen = new HashSet<>();
			for (Blueprint.Block x : b.blocks) {
				assertTrue(x.x() >= -1 && x.x() <= k.width(), k + " x " + x);
				assertTrue(x.z() >= -1 && x.z() <= k.depth(), k + " z " + x);
				// (only the fish pond is dug below the ground, and only the port's ship sits down in the water)
				assertTrue(x.y() >= (k == BuildingKind.FISH_FARM ? -1 : k == BuildingKind.PORT ? -3 : 0), k + " y " + x);
				assertTrue(seen.add(x.x() + "," + x.y() + "," + x.z()), "one block per position: " + x);
			}
			assertTrue(b.height > 2);
		}
	}

	@Test
	void everySquareIsPavedEdgeToEdgeWithBenchesAndLamps() {
		int n = BuildingKind.PLAZA.width();
		for (int v = 0; v < Blueprint.PLAZA_VARIANTS; v++) {
			Blueprint b = Blueprint.of(BuildingKind.PLAZA, v);
			Set<String> seen = new HashSet<>();
			for (Blueprint.Block x : b.blocks) {
				assertTrue(x.x() >= 0 && x.x() < n && x.z() >= 0 && x.z() < n, "inside the square: " + x);
				assertTrue(seen.add(x.x() + "," + x.y() + "," + x.z()));
			}
			long ground = b.blocks.stream().filter(x -> x.y() == 0).count();
			assertEquals(n * n, ground, "every column paved (or planted)");
			assertEquals(4 * n - 4, b.blocks.stream().filter(x -> x.part() == Part.PAVE_EDGE).count(), "edged all round");
			assertEquals(16, b.blocks.stream().filter(x -> x.part() == Part.SEAT).count(), "benches on all four sides");
			assertTrue(b.blocks.stream().filter(x -> x.part() == Part.LIGHT).count() >= 4);
			// each side keeps its middle open to walk in
			int c = n / 2;
			for (int[] q : new int[][]{{c, 0}, {c, n - 1}, {0, c}, {n - 1, c}, {c, 1}, {1, c}}) {
				assertTrue(b.blocks.stream().noneMatch(x -> x.y() == 1 && x.x() == q[0] && x.z() == q[1]), "a way in at " + q[0] + "," + q[1]);
			}
		}
		assertTrue(Blueprint.of(BuildingKind.PLAZA, 0).blocks.stream().anyMatch(x -> x.part() == Part.WATER), "a fountain");
		assertTrue(Blueprint.of(BuildingKind.PLAZA, 1).blocks.stream().anyMatch(x -> x.part() == Part.TRUNK), "a tree");
		assertTrue(Blueprint.of(BuildingKind.PLAZA, 2).blocks.stream().filter(x -> x.part() == Part.FLOWER).count() >= 12, "flower beds");
	}

	@Test
	void housesHaveEavesAPlinthPorchLampsAndASmokingChimney() {
		Blueprint home = Blueprint.of(BuildingKind.HOUSE);
		int w = BuildingKind.HOUSE.width();
		int d = BuildingKind.HOUSE.depth();
		assertTrue(home.blocks.stream().anyMatch(x -> x.part() == Part.ROOF_STAIRS && x.x() == -1), "the roof hangs out past the walls");
		assertTrue(home.blocks.stream().anyMatch(x -> x.part() == Part.ROOF_STAIRS && x.x() == w));
		assertTrue(home.blocks.stream().anyMatch(x -> x.part() == Part.STONE && x.y() == 1 && x.z() == 0), "a stone plinth");
		assertEquals(2, home.blocks.stream().filter(x -> x.part() == Part.LIGHT && x.z() == d).count(), "lamps by the door");
		var top = home.blocks.stream().filter(x -> x.part() == Part.CHIMNEY_TOP).findFirst().orElseThrow();
		int ridge = home.blocks.stream().filter(x -> x.part() == Part.ROOF_STAIRS || x.part() == Part.ROOF_SLAB).mapToInt(Blueprint.Block::y).max().orElseThrow();
		assertTrue(top.y() > ridge, "the chimney tops the roof");
		assertFalse(Blueprint.of(BuildingKind.LIBRARY).blocks.stream().anyMatch(x -> x.part() == Part.CHIMNEY_TOP), "no fire among the books");
		// windows face the street on the wider buildings
		assertTrue(Blueprint.of(BuildingKind.TAVERN).blocks.stream().anyMatch(x -> x.part() == Part.WINDOW && x.z() == BuildingKind.TAVERN.depth() - 1
				&& x.y() == 2));
	}

	@Test
	void housesHaveADoorAtTheFrontAndTheRightFurniture() {
		Blueprint store = Blueprint.of(BuildingKind.STOREHOUSE);
		assertTrue(store.blocks.stream().anyMatch(b -> b.part() == Part.DOOR_LOWER && b.z() == BuildingKind.STOREHOUSE.depth() - 1));
		assertTrue(store.blocks.stream().filter(b -> b.part() == Part.BARREL).count() >= 3);
		Blueprint hall = Blueprint.of(BuildingKind.TOWN_HALL);
		assertTrue(hall.blocks.stream().anyMatch(b -> b.part() == Part.LECTERN));
		assertTrue(hall.blocks.stream().anyMatch(b -> b.part() == Part.BANNER));
		assertTrue(hall.blocks.stream().anyMatch(b -> b.part() == Part.ROOF_STAIRS));
		Blueprint board = Blueprint.of(BuildingKind.NOTICE_BOARD);
		assertEquals(6, board.blocks.stream().filter(b -> b.part() == Part.SIGN).count());
	}

	@Test
	void housesSleepTowersClimbAndStallsShade() {
		Blueprint house = Blueprint.of(BuildingKind.HOUSE);
		var head = house.blocks.stream().filter(b -> b.part() == Part.BED_HEAD).findFirst().orElseThrow();
		var foot = house.blocks.stream().filter(b -> b.part() == Part.BED_FOOT).findFirst().orElseThrow();
		assertEquals(1, Math.abs(head.z() - foot.z()) + Math.abs(head.x() - foot.x()), "the bed's two halves touch");
		assertEquals(head.z() + 1, foot.z(), "head to the north, as it faces");
		Blueprint tower = Blueprint.of(BuildingKind.WATCHTOWER);
		int ladderTop = tower.blocks.stream().filter(b -> b.part() == Part.LADDER).mapToInt(Blueprint.Block::y).max().orElse(-1);
		int lookout = tower.blocks.stream().filter(b -> b.part() == Part.FLOOR).mapToInt(Blueprint.Block::y).max().orElse(-1);
		assertEquals(lookout, ladderTop, "the ladder reaches the lookout");
		assertEquals(tower.blocks.stream().filter(b -> b.part() == Part.LADDER).count(), ladderTop + 1, "with no gaps");
		assertTrue(tower.height >= 9, "tall enough to see over houses");
		assertEquals(9, Blueprint.of(BuildingKind.MARKET_STALL).blocks.stream().filter(b -> b.part() == Part.AWNING).count());
	}

		@Test
	void turningKeepsBlocksInsideTheTurnedFootprint() {
		int w = 7;
		int d = 9;
		for (String facing : new String[]{"south", "north", "east", "west"}) {
			boolean turned = facing.equals("east") || facing.equals("west");
			int tw = turned ? d : w;
			int td = turned ? w : d;
			Set<String> seen = new HashSet<>();
			for (int x = 0; x < w; x++) {
				for (int z = 0; z < d; z++) {
					int[] r = SiteFinder.rotate(x, z, facing, w, d);
					assertTrue(r[0] >= 0 && r[0] < tw && r[1] >= 0 && r[1] < td, facing + " " + x + "," + z);
					assertTrue(seen.add(r[0] + "," + r[1]));
				}
			}
			// the front row (z = d-1) ends up on the side the building faces
			int[] front = SiteFinder.rotate(w / 2, d - 1, facing, w, d);
			switch (facing) {
				case "south" -> assertEquals(td - 1, front[1]);
				case "north" -> assertEquals(0, front[1]);
				case "east" -> assertEquals(tw - 1, front[0]);
				case "west" -> assertEquals(0, front[0]);
				default -> fail();
			}
			assertEquals(facing, SiteFinder.turn("south", facing));
		}
	}

	/** Flat land with a house in the middle of the village. */
	static SiteFinder.Ground flatWithHouse(int houseX, int houseZ, int size) {
		return new SiteFinder.Ground() {
			@Override
			public int height(int x, int z) {
				return 64;
			}

			@Override
			public boolean clear(int x, int z) {
				return Math.abs(x - houseX) > size || Math.abs(z - houseZ) > size;
			}
		};
	}

	@Test
	void sitesAreFreeFlatAndFaceTheCentre() {
		SiteFinder.Site s = SiteFinder.find(flatWithHouse(0, 0, 12), 0, 0, BuildingKind.TOWN_HALL);
		assertNotNull(s);
		assertEquals(64, s.y());
		SiteFinder.Ground g = flatWithHouse(0, 0, 12);
		for (int x = s.x() - 1; x <= s.x() + s.width(); x++) {
			for (int z = s.z() - 1; z <= s.z() + s.depth(); z++) {
				assertTrue(g.clear(x, z), "never over the house");
			}
		}
		int cx = s.x() + s.width() / 2;
		int cz = s.z() + s.depth() / 2;
		assertEquals(SiteFinder.facing(cx, cz, 0, 0), s.facing(), "faces the centre");
		assertTrue(Math.max(Math.abs(cx), Math.abs(cz)) >= SiteFinder.MIN_DISTANCE);
	}

	@Test
	void noSiteOnSteepOrCrowdedLand() {
		SiteFinder.Ground steep = new SiteFinder.Ground() {
			@Override
			public int height(int x, int z) {
				return 64 + x * 2;
			}

			@Override
			public boolean clear(int x, int z) {
				return true;
			}
		};
		assertNull(SiteFinder.find(steep, 0, 0, BuildingKind.STOREHOUSE));
		assertNull(SiteFinder.find(flatWithHouse(0, 0, 100), 0, 0, BuildingKind.NOTICE_BOARD));
	}

	@Test
	void buildingsKnowWhatTheyContain() {
		Building b = new Building();
		b.x = 10;
		b.y = 64;
		b.z = 20;
		b.width = 3;
		b.depth = 2;
		b.height = 4;
		assertTrue(b.contains(11, 65, 21));
		assertTrue(b.contains(12, 66, 22), "the margin holds the signs");
		assertFalse(b.contains(20, 65, 21));
	}
}
