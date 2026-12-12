package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.ToIntBiFunction;

import static org.junit.jupiter.api.Assertions.*;

class PathFinderTest {
	static PathFinder.Terrain land(ToIntBiFunction<Integer, Integer> height, BiPredicate<Integer, Integer> water, BiPredicate<Integer, Integer> blocked,
			BiPredicate<Integer, Integer> road) {
		return new PathFinder.Terrain() {
			@Override
			public int height(int x, int z) {
				return height.applyAsInt(x, z);
			}

			@Override
			public boolean water(int x, int z) {
				return water.test(x, z);
			}

			@Override
			public boolean blocked(int x, int z) {
				return blocked.test(x, z);
			}

			@Override
			public boolean road(int x, int z) {
				return road.test(x, z);
			}
		};
	}

	static final PathFinder.Terrain FLAT = land((x, z) -> 64, (x, z) -> false, (x, z) -> false, (x, z) -> false);

	static void walkable(List<int[]> way) {
		for (int i = 1; i < way.size(); i++) {
			int[] a = way.get(i - 1);
			int[] b = way.get(i);
			assertEquals(1, Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]), "each step touches the last along a side");
		}
	}

	@Test
	void findsAWalkableWayAcrossOpenGround() {
		List<int[]> way = PathFinder.find(FLAT, 0, 0, 30, 10, false, PathFinder.Options.street(1));
		assertNotNull(way);
		walkable(way);
		assertArrayEquals(new int[]{0, 0}, way.get(0));
		assertArrayEquals(new int[]{30, 10}, way.get(way.size() - 1));
	}

	@Test
	void goesRoundAWallThroughItsGap() {
		// a wall along x = 10 with a gap at z = 15
		PathFinder.Terrain t = land((x, z) -> 64, (x, z) -> false, (x, z) -> x == 10 && z != 15, (x, z) -> false);
		List<int[]> way = PathFinder.find(t, 0, 0, 20, 0, false, PathFinder.Options.street(1));
		assertNotNull(way);
		walkable(way);
		for (int[] c : way) {
			assertFalse(t.blocked(c[0], c[1]), "never through the wall at " + c[0] + "," + c[1]);
		}
		assertTrue(way.stream().anyMatch(c -> c[0] == 10 && c[1] == 15), "through the gap");
	}

	@Test
	void keepsToTheLowGroundRoundAHillRatherThanOverIt() {
		// a round hill 12 high in the way, with gentle sides
		PathFinder.Terrain t = land((x, z) -> 64 + Math.max(0, 12 - (int) Math.round(Math.hypot(x - 20, z) * 1.0)), (x, z) -> false,
				(x, z) -> false, (x, z) -> false);
		List<int[]> way = PathFinder.find(t, 0, 0, 40, 0, false, PathFinder.Options.street(1));
		assertNotNull(way);
		int top = way.stream().mapToInt(c -> t.height(c[0], c[1])).max().orElseThrow();
		assertTrue(top < 64 + 6, "round the side of the hill, not over its top: climbed to " + top);
	}

	@Test
	void aLaneStopsWhereItMeetsARoad() {
		PathFinder.Terrain t = land((x, z) -> 64, (x, z) -> false, (x, z) -> false, (x, z) -> z == 10);
		List<int[]> way = PathFinder.find(t, 0, 0, 0, 40, true, PathFinder.Options.street(1));
		assertNotNull(way);
		assertEquals(10, way.get(way.size() - 1)[1], "ends on the road, not at the far point");
	}

	@Test
	void bridgesAriverOnlyWhereItMust() {
		// a river across the whole land: it has to be crossed, and straight across
		PathFinder.Terrain river = land((x, z) -> 64, (x, z) -> x >= 10 && x <= 13, (x, z) -> false, (x, z) -> false);
		List<int[]> way = PathFinder.find(river, 0, 0, 25, 0, false, PathFinder.Options.street(1));
		assertNotNull(way);
		assertTrue(way.stream().filter(c -> river.water(c[0], c[1])).count() <= 6, "the short way over");
		// a pond with land round it: go round
		PathFinder.Terrain pond = land((x, z) -> 64, (x, z) -> Math.hypot(x - 15, z) < 3, (x, z) -> false, (x, z) -> false);
		List<int[]> dry = PathFinder.find(pond, 0, 0, 30, 0, false, PathFinder.Options.street(1));
		assertNotNull(dry);
		assertTrue(dry.stream().noneMatch(c -> pond.water(c[0], c[1])), "round the pond");
	}

	@Test
	void aCliffCantBeClimbed() {
		PathFinder.Terrain t = land((x, z) -> x < 10 ? 64 : 70, (x, z) -> false, (x, z) -> false, (x, z) -> false);
		assertNull(PathFinder.find(t, 0, 0, 20, 0, false, PathFinder.Options.street(1)));
	}

	@Test
	void aLongTrailWindsButComesTheSameWayEachTime() {
		List<int[]> a = PathFinder.find(FLAT, 0, 0, 400, 0, false, PathFinder.Options.trail(42));
		assertNotNull(a);
		walkable(a);
		assertArrayEquals(new int[]{400, 0}, a.get(a.size() - 1));
		int off = a.stream().mapToInt(c -> Math.abs(c[1])).max().orElseThrow();
		assertTrue(off >= 3, "not ruler-straight, even on flat land: strays " + off);
		assertTrue(off <= 96, "but doesn't wander off: strays " + off);
		List<int[]> b = PathFinder.find(FLAT, 0, 0, 400, 0, false, PathFinder.Options.trail(42));
		assertEquals(a.size(), b.size());
		for (int i = 0; i < a.size(); i++) {
			assertArrayEquals(a.get(i), b.get(i));
		}
	}

	@Test
	void aTrailAsLongAsAnyIsFoundOverRollingHills() {
		PathFinder.Terrain hills = land((x, z) -> 64 + (int) Math.round(10 * Math.sin(x / 37.0) * Math.cos(z / 29.0)), (x, z) -> false, (x, z) -> false,
				(x, z) -> false);
		long t = System.nanoTime();
		List<int[]> way = PathFinder.find(hills, 0, 0, 640, 620, false, PathFinder.Options.trail(3));
		assertNotNull(way, "found");
		walkable(way);
		assertTrue(System.nanoTime() - t < 3_000_000_000L, "quickly");
	}

	@Test
	void aTrailFollowsAValleyRatherThanCrossingTheRidges() {
		// ridges running east-west except along a valley at z = 40
		PathFinder.Terrain t = land((x, z) -> 64 + (Math.abs(z - 40) < 6 ? 0 : Math.min(30, (int) (Math.abs(z - 40) * 1.5))), (x, z) -> false,
				(x, z) -> false, (x, z) -> false);
		List<int[]> way = PathFinder.find(t, 0, 40, 300, 40, false, PathFinder.Options.trail(7));
		assertNotNull(way);
		int high = way.stream().mapToInt(c -> t.height(c[0], c[1])).max().orElseThrow();
		assertTrue(high <= 64 + 9, "keeps to the valley floor: climbed to " + high);
	}
}
