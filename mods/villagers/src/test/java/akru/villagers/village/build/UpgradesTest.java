package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Houses in two plans, and buildings done up as the village does well. */
class UpgradesTest {
	static Building b(BuildingKind k, int level) {
		Building b = new Building();
		b.kind = k;
		b.level = level;
		b.width = k.width();
		b.depth = k.depth();
		return b;
	}

	static long count(Blueprint p, Part part) {
		return p.blocks.stream().filter(x -> x.part() == part).count();
	}

	@Test
	void theTallerHouseHasALoftWithASecondBedAndALadderUp() {
		Blueprint cottage = Blueprint.of(BuildingKind.HOUSE, 0);
		Blueprint tall = Blueprint.of(BuildingKind.HOUSE, 1);
		assertEquals(1, count(cottage, Part.BED_HEAD));
		assertEquals(2, count(tall, Part.BED_HEAD), "a second bed in the loft");
		assertEquals(3, count(tall, Part.LADDER));
		assertTrue(tall.height > cottage.height);
		assertEquals(count(cottage, Part.BED_HEAD), count(Blueprint.of(BuildingKind.HOUSE, 2), Part.BED_HEAD), "the plans take turns");
	}

	@Test
	void doingABuildingUpOnlyAddsToIt() {
		Blueprint plain = Blueprint.of(BuildingKind.TAVERN, 0, 0);
		Blueprint kept = Blueprint.of(BuildingKind.TAVERN, 0, 1);
		Blueprint fine = Blueprint.of(BuildingKind.TAVERN, 0, 2);
		assertEquals(0, count(plain, Part.POTTED));
		assertTrue(count(kept, Part.POTTED) >= 2, "flowers along the front");
		assertTrue(count(fine, Part.POTTED) > count(kept, Part.POTTED), "and round the back");
		assertTrue(count(fine, Part.ROOF_SLAB) > count(kept, Part.ROOF_SLAB), "a canopy over the door");
		for (Blueprint.Block k : plain.blocks) {
			assertTrue(fine.blocks.stream().anyMatch(x -> x.x() == k.x() && x.y() == k.y() && x.z() == k.z() && x.part() == k.part()),
					"nothing of the building is changed: " + k);
		}
		assertEquals(0, count(Blueprint.of(BuildingKind.WELL, 0, 2), Part.POTTED), "a well isn't done up");
	}

	@Test
	void theLeastDoneUpIsNextHallsBeforeHomesIfTheVillageCanSpareIt() {
		Building home = b(BuildingKind.HOUSE, 0);
		Building hall = b(BuildingKind.TOWN_HALL, 0);
		Building tavern = b(BuildingKind.TAVERN, 1);
		Building well = b(BuildingKind.WELL, 0);
		List<Building> all = List.of(home, tavern, hall, well);
		assertSame(hall, Upgrades.next(all, 100, 10));
		assertNull(Upgrades.next(all, Upgrades.COST[1] + Upgrades.RESERVE - 1, 10), "not out of the last of the treasury");
		assertNull(Upgrades.next(all, 100, 2), "not while food is short");
		hall.level = 1;
		assertSame(home, Upgrades.next(all, 100, 10));
		home.level = hall.level = tavern.level = Upgrades.MAX_LEVEL;
		assertNull(Upgrades.next(all, 1000, 10), "all done");
		assertTrue(Upgrades.done(hall).contains("canopy"));
	}
}
