package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.*;

class LayoutTest {
	/** Flat open land, but for the columns taken and the roads. */
	static SiteFinder.Ground ground(BiPredicate<Integer, Integer> taken, BiPredicate<Integer, Integer> road) {
		return new SiteFinder.Ground() {
			@Override
			public int height(int x, int z) {
				return 64;
			}

			@Override
			public boolean clear(int x, int z) {
				return !taken.test(x, z) && !road.test(x, z);
			}

			@Override
			public boolean road(int x, int z) {
				return road.test(x, z);
			}
		};
	}

	static final SiteFinder.Ground OPEN = ground((x, z) -> false, (x, z) -> false);

	static Building at(BuildingKind k, int cx, int cz, String facing) {
		Building b = new Building();
		b.kind = k;
		boolean turned = facing.equals("east") || facing.equals("west");
		b.width = turned ? k.depth() : k.width();
		b.depth = turned ? k.width() : k.depth();
		b.x = cx - b.width / 2;
		b.z = cz - b.depth / 2;
		b.y = 63;
		b.height = 6;
		b.facing = facing;
		return b;
	}

	static Building placed(SiteFinder.Site s, BuildingKind k) {
		Building b = new Building();
		b.kind = k;
		b.x = s.x();
		b.z = s.z();
		b.y = s.y() - 1;
		b.width = s.width();
		b.depth = s.depth();
		b.height = 6;
		b.facing = s.facing();
		return b;
	}

	static double from(SiteFinder.Site s, int x, int z) {
		return Math.hypot(s.x() + s.width() / 2.0 - x, s.z() + s.depth() / 2.0 - z);
	}

	@Test
	void neighboursThatBelongTogetherAndThoseThatDont() {
		for (BuildingKind a : BuildingKind.values()) {
			for (BuildingKind b : BuildingKind.values()) {
				assertEquals(Layout.fit(a, b), Layout.fit(b, a), "the same both ways: " + a + " " + b);
			}
		}
		assertTrue(Layout.fit(BuildingKind.SCHOOL, BuildingKind.TAVERN) < 0, "a school isn't next to a tavern");
		assertTrue(Layout.fit(BuildingKind.SCHOOL, BuildingKind.LIBRARY) > 0);
		assertTrue(Layout.fit(BuildingKind.SCHOOL, BuildingKind.HOUSE) > 0, "but near the houses");
		assertTrue(Layout.fit(BuildingKind.TOWN_HALL, BuildingKind.NOTICE_BOARD) >= 3);
		assertTrue(Layout.fit(BuildingKind.TOWN_HALL, BuildingKind.PLAZA) >= 3);
		assertTrue(Layout.fit(Layout.Zone.FARM, Layout.Zone.FARM) > 0, "the farmer near the butcher");
		assertTrue(Layout.fit(BuildingKind.WORKSHOP, BuildingKind.STOREHOUSE) > 0);
		assertTrue(Layout.ideal(BuildingKind.TOWN_HALL, 30) < Layout.ideal(BuildingKind.HOUSE, 30), "the town hall is central");
		assertTrue(Layout.ideal(BuildingKind.WATCHTOWER, 30) > 30, "the watchtower at the edge");
	}

	@Test
	void theNoticeBoardGoesUpBesideTheTownHall() {
		List<Building> have = new ArrayList<>(List.of(at(BuildingKind.TOWN_HALL, 14, -10, "west")));
		Layout.Context c = new Layout.Context(0, 0, have, List.of(), 5);
		SiteFinder.Site s = Layout.find(OPEN, c, BuildingKind.NOTICE_BOARD, 4, 40);
		assertNotNull(s);
		assertTrue(from(s, 14, -10) < 12, "near the town hall: " + s);
	}

	@Test
	void theSchoolGoesAmongTheHousesNotByTheTavern() {
		List<Building> have = new ArrayList<>();
		have.add(at(BuildingKind.TAVERN, 18, 0, "west"));
		have.add(at(BuildingKind.MARKET_STALL, 12, 8, "west"));
		have.add(at(BuildingKind.HOUSE, -16, -6, "east"));
		have.add(at(BuildingKind.HOUSE, -16, 6, "east"));
		have.add(at(BuildingKind.HOUSE, -24, 0, "east"));
		Layout.Context c = new Layout.Context(0, 0, have, List.of(), 9);
		SiteFinder.Site s = Layout.find(OPEN, c, BuildingKind.SCHOOL, 8, 40);
		assertNotNull(s);
		assertTrue(from(s, -18, 0) < from(s, 18, 0), "on the houses' side: " + s);
	}

	@Test
	void farmsAndWorkshopsFollowTheVillagesOwnJobSites() {
		// the village's farmers and butchers work to the south, its librarians to the north
		List<Layout.Anchor> jobs = List.of(new Layout.Anchor(0, 26, Layout.Zone.FARM), new Layout.Anchor(4, 28, Layout.Zone.FARM),
				new Layout.Anchor(0, -26, Layout.Zone.LEARNING));
		Layout.Context c = new Layout.Context(0, 0, List.of(), jobs, 3);
		SiteFinder.Site store = Layout.find(OPEN, c, BuildingKind.STOREHOUSE, 8, 40);
		assertNotNull(store);
		assertTrue(store.z() > 0, "the storehouse by the farms: " + store);
	}

	@Test
	void buildingsKeepTheirDistanceAndNeverBlockADoor() {
		List<Building> have = new ArrayList<>();
		Layout.Context c = new Layout.Context(0, 0, have, List.of(), 11);
		for (int i = 0; i < 10; i++) {
			SiteFinder.Site s = Layout.find(OPEN, c, BuildingKind.HOUSE, 8, 48);
			assertNotNull(s, "house " + i);
			assertFalse(Layout.crowds(c, s.x(), s.z(), s.width(), s.depth(), s.facing()));
			have.add(placed(s, BuildingKind.HOUSE));
		}
		for (Building a : have) {
			for (Building b : have) {
				if (a != b) {
					assertFalse(Layout.overlaps(a.x - Layout.GAP, a.z - Layout.GAP, a.x + a.width - 1 + Layout.GAP, a.z + a.depth - 1 + Layout.GAP,
							b.x, b.z, b.x + b.width - 1, b.z + b.depth - 1), "a lane between houses");
				}
			}
		}
		// they cluster rather than scatter
		double furthest = have.stream().mapToDouble(b -> Math.hypot(b.centre()[0], b.centre()[2])).max().orElseThrow();
		assertTrue(furthest < 40, "a village, not a scatter: " + furthest);
	}

	@Test
	void aHouseOpensOntoTheStreet() {
		// a street running east-west at z = 20
		SiteFinder.Ground g = ground((x, z) -> false, (x, z) -> z == 20);
		Layout.Context c = new Layout.Context(0, 0, List.of(), List.of(), 1);
		SiteFinder.Site s = Layout.find(g, c, BuildingKind.HOUSE, 8, 40);
		assertNotNull(s);
		int[] door = Layout.door(s.x(), s.z(), s.width(), s.depth(), s.facing());
		assertTrue(Layout.nearestRoad(g, door[0], door[1], 4) >= 0, "door by the street: " + s);
	}

	@Test
	void theSquareGoesInTheMiddleAndPavesRoundTheBell() {
		// the bell at 0,0
		SiteFinder.Ground g = ground((x, z) -> x == 0 && z == 0, (x, z) -> false);
		Layout.Context c = new Layout.Context(0, 0, List.of(), List.of(), 1);
		SiteFinder.Site s = Layout.findPlaza(g, c, 16);
		assertNotNull(s);
		assertTrue(from(s, 0, 0) <= 5, "as near the middle as it can: " + s);
		int mx = s.x() + s.width() / 2;
		int mz = s.z() + s.depth() / 2;
		assertTrue(Math.abs(mx) > 2 || Math.abs(mz) > 2, "the fountain isn't on the bell");
		// a village with no open land in the middle gets none
		assertNull(Layout.findPlaza(ground((x, z) -> true, (x, z) -> false), c, 16));
	}

	@Test
	void theSameVillageGrowsTheSameWay() {
		Layout.Context c = new Layout.Context(0, 0, List.of(), List.of(), 77);
		assertEquals(Layout.find(OPEN, c, BuildingKind.TAVERN, 8, 40), Layout.find(OPEN, c, BuildingKind.TAVERN, 8, 40));
	}
}
