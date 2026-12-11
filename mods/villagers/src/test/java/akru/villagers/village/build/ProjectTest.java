package akru.villagers.village.build;

import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProjectTest {
	@Test
	void villagesBuildWhatTheyNeed() {
		assertEquals(BuildingKind.WATCHTOWER, Project.choose(10, 2, 20, 5, 50, false, 50, 0, 50).getKey(), "after an attack");
		assertNull(Project.choose(10, 2, 20, 5, 50, true, 50, 0, 50), "unless there's one already");
		assertEquals(BuildingKind.HOUSE, Project.choose(10, 0, 20, 1000, 50, true, 50, 0, 50).getKey(), "when the beds are full");
		assertNull(Project.choose(10, 0, 3, 1000, 50, true, 50, 0, 50), "not while hungry");
		assertNull(Project.choose(10, 0, 20, 1000, 50, true, 50, 0, 10), "not if the leaders won't build");
		assertEquals(BuildingKind.MARKET_STALL, Project.choose(16, 3, 20, 1000, 50, true, 80, 0, 50).getKey(), "a trading village");
		assertNull(Project.choose(16, 3, 20, 1000, 50, true, 80, 2, 50), "but not endless stalls");
		assertNull(Project.choose(5, 3, 20, 1000, 50, true, 50, 0, 50), "content villages build nothing");
	}

	@Test
	void projectsGatherMaterialsThenWork() {
		Project p = Project.of(BuildingKind.HOUSE, "test", "10Sp1");
		Economy e = new Economy();
		e.add(Good.WOOD, 100);
		e.add(Good.STONE, 100);
		e.add(Good.WOOL, 10);
		e.treasury = 20;
		p.day(e, 6, 50);
		assertTrue(e.stock(Good.WOOD) >= 50, "never takes more than half the stores at once");
		double last = p.progress();
		int days = 0;
		while (!p.ready() && days < 200) {
			p.day(e, 6, 50);
			assertTrue(p.progress() >= last - 1e-9);
			last = p.progress();
			days++;
		}
		assertTrue(p.ready(), "finished in " + days + " days");
		assertEquals(1.0, p.progress(), 1e-9);
		assertTrue(days > 5, "but it takes a while");
	}

	@Test
	void noWorkWithoutMaterialsAndAbandoningRefunds() {
		Project p = Project.of(BuildingKind.WATCHTOWER, "test", "10Sp1");
		Economy e = new Economy();
		e.add(Good.WOOD, 20);
		e.treasury = 10;
		for (int i = 0; i < 10; i++) {
			p.day(e, 10, 100);
		}
		assertEquals(0, p.work, 1e-9, "no stone, no tower");
		double woodNow = e.stock(Good.WOOD);
		double cash = e.treasury;
		p.refund(e);
		assertEquals(20, e.stock(Good.WOOD), 1e-6, "the wood comes back: " + woodNow);
		assertEquals(10, e.treasury, 1e-6, "and the money: " + cash);
	}

	@Test
	void moreHandsAndWillBuildFaster() {
		int slow = daysFor(2, 20);
		int fast = daysFor(10, 90);
		assertTrue(fast < slow, fast + " vs " + slow);
	}

	private static int daysFor(int builders, float policy) {
		Project p = Project.of(BuildingKind.MARKET_STALL, "test", "10Sp1");
		Economy e = new Economy();
		e.add(Good.WOOD, 1000);
		e.add(Good.WOOL, 1000);
		e.treasury = 100;
		int d = 0;
		while (!p.ready() && d < 1000) {
			p.day(e, builders, policy);
			d++;
		}
		return d;
	}
}
