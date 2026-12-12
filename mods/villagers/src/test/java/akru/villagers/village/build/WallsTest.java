package akru.villagers.village.build;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Walls: a ring round what the village has built, towers along it, and which villages want one. */
class WallsTest {
	@Test
	void theWallRingsEverythingBuiltWithRoomToSpare() {
		Walls.Ring r = Walls.around(0, 0, List.of(new int[]{-30, -10, 20, 40}, new int[]{5, 5, 8, 8}));
		assertEquals(new Walls.Ring(-30 - Walls.MARGIN, -16 - Walls.MARGIN, 20 + Walls.MARGIN, 40 + Walls.MARGIN), r);
		assertTrue(r.inside(0, 0));
		assertFalse(r.inside(r.minX(), 0), "on the wall isn't inside it");
		Walls.Ring far = Walls.around(0, 0, List.of(new int[]{-500, -500, 500, 500}));
		assertEquals(new Walls.Ring(-Walls.MAX_HALF, -Walls.MAX_HALF, Walls.MAX_HALF, Walls.MAX_HALF), far, "never further than it can hold");
	}

	@Test
	void theWallGoesAllTheWayRoundOnceWithTowersAtTheCornersAndAlong() {
		Walls.Ring r = new Walls.Ring(0, 0, 30, 20);
		List<int[]> cs = Walls.columns(r);
		assertEquals(r.length(), cs.size());
		Set<Long> seen = new HashSet<>();
		for (int[] c : cs) {
			assertTrue(c[0] == r.minX() || c[0] == r.maxX() || c[1] == r.minZ() || c[1] == r.maxZ(), "on the ring");
			assertTrue(seen.add(((long) c[0] << 32) | (c[1] & 0xffffffffL)), "each stretch once");
		}
		for (int[] corner : new int[][]{{0, 0}, {30, 0}, {30, 20}, {0, 20}}) {
			assertTrue(Walls.tower(r, corner[0], corner[1]));
		}
		assertTrue(Walls.tower(r, Walls.TOWER_EVERY, 0));
		assertFalse(Walls.tower(r, 5, 0));
		for (int i = 1; i < cs.size(); i++) {
			int[] a = cs.get(i - 1), b = cs.get(i);
			assertEquals(1, Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]), "it goes up stretch by stretch, next to the last");
		}
	}

	@Test
	void townsAndRaidedVillagesWantAWallIfTheyHaveTheStone() {
		assertTrue(Walls.wanted(25, 100_000, 0.5f, 100), "a town");
		assertFalse(Walls.wanted(12, 100_000, 0.5f, 100), "a quiet village");
		assertTrue(Walls.wanted(12, 30, 0.5f, 100), "a village raided lately");
		assertFalse(Walls.wanted(25, 100_000, 0.5f, 5), "not without the stone");
		assertTrue(Walls.wanted(16, 100_000, 1f, 100), "a martial village sooner");
		assertFalse(Walls.wanted(16, 100_000, 0f, 100), "a peaceable one later");
		assertTrue(Walls.palisade("taiga"));
		assertFalse(Walls.palisade("plains"));
	}
}
