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
				assertTrue(x.y() >= 0, k + " y " + x);
				assertTrue(seen.add(x.x() + "," + x.y() + "," + x.z()), "one block per position: " + x);
			}
			assertTrue(b.height > 2);
		}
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
