package akru.villagers.player;

import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Project;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.world.Relation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class QuestBoardTest {
	static Economy hungry() {
		Economy e = new Economy();
		e.treasury = 40;
		e.demand.put(Good.GRAIN, 4.0);
		e.demand.put(Good.WOOD, 1.0);
		e.add(Good.GRAIN, 8); // two days' grain
		e.add(Good.WOOD, 100);
		return e;
	}

	static QuestBoard.Input in(Economy e, Project p, int sinceAttack, List<QuestBoard.Neighbour> n) {
		return new QuestBoard.Input("Ashby", e, p, sinceAttack, n, 100, "4Sp10");
	}

	@Test
	void aVillageShortOfGrainAsksForIt() {
		List<Quest> open = new ArrayList<>();
		List<Quest> q = QuestBoard.plan(open, in(hungry(), null, 999, List.of()), new Random(1), 1);
		assertEquals(1, q.size());
		Quest g = q.get(0);
		assertEquals(Quest.Kind.SUPPLY, g.kind);
		assertEquals(Good.GRAIN, g.good);
		assertEquals(48, g.count, "two weeks' grain less what's in store");
		assertTrue(g.reward >= 1 && g.reward <= QuestBoard.MAX_REWARD);
		assertEquals(130, g.expires);
		open.addAll(q);
		assertTrue(QuestBoard.plan(open, in(hungry(), null, 999, List.of()), new Random(1), 2).isEmpty(), "not asked twice");
	}

	@Test
	void aWellStockedContentVillageAsksNothing() {
		Economy e = hungry();
		e.add(Good.GRAIN, 500);
		assertTrue(QuestBoard.plan(new ArrayList<>(), in(e, null, 999, List.of()), new Random(1), 1).isEmpty());
	}

	@Test
	void buildingsHuntsAndLetters() {
		Economy e = hungry();
		e.take(Good.WOOD, 100);
		Project dock = Project.of(BuildingKind.DOCK, "x", "4Sp1");
		var neighbours = List.of(new QuestBoard.Neighbour(7, "Grimhold", Relation.Status.TENSION, -30, false, false, 3),
				new QuestBoard.Neighbour(8, "Kettlebrook", Relation.Status.PEACE, 60, true, true, 2),
				new QuestBoard.Neighbour(9, "Warring", Relation.Status.WAR, -90, false, false, 1));
		List<Quest> q = QuestBoard.plan(new ArrayList<>(), in(e, dock, 5, neighbours), new Random(1), 1);
		assertEquals(QuestBoard.MAX_OPEN, q.size(), q.stream().map(x -> x.title).toList().toString());
		Quest build = q.stream().filter(x -> x.kind == Quest.Kind.BUILD).findFirst().orElseThrow();
		assertEquals(Good.WOOD, build.good);
		assertTrue(build.title.contains("dock"));
		assertTrue(q.stream().anyMatch(x -> x.kind == Quest.Kind.HUNT), "after an attack");
		Quest letter = q.stream().filter(x -> x.kind == Quest.Kind.LETTER).findFirst().orElseThrow();
		assertEquals(7, letter.to, "peace with the neighbour it's at odds with, not the one at war");
		assertTrue(letter.peace);
		assertTrue(q.stream().mapToInt(x -> x.reward).sum() <= e.treasury * 0.5, "never promises more than half the treasury");
		assertEquals(4, q.stream().map(x -> x.id).distinct().count(), "each its own id");
	}

	@Test
	void aPoorVillageStillAsksButCantPay() {
		Economy e = hungry();
		e.treasury = 0;
		Quest q = QuestBoard.plan(new ArrayList<>(), in(e, null, 999, List.of()), new Random(1), 1).get(0);
		assertEquals(0, q.reward);
		assertTrue(q.progress().contains("remembered"));
	}

	@Test
	void requestsComeDownWhenDoneStaleOrNoLongerNeeded() {
		Economy e = hungry();
		List<Quest> open = new ArrayList<>(QuestBoard.plan(new ArrayList<>(), in(e, null, 999, List.of()), new Random(1), 1));
		assertTrue(QuestBoard.close(open, in(e, null, 999, List.of())).isEmpty(), "still needed");
		e.add(Good.GRAIN, 200);
		assertEquals(1, QuestBoard.close(open, in(e, null, 999, List.of())).size(), "the stores filled up some other way");
		assertTrue(open.isEmpty());
		open.addAll(QuestBoard.plan(new ArrayList<>(), in(hungry(), null, 999, List.of()), new Random(1), 1));
		var later = new QuestBoard.Input("Ashby", hungry(), null, 999, List.of(), 1000, "9Sp1");
		assertEquals(1, QuestBoard.close(open, later).size(), "expired");
	}

	@Test
	void deliveriesArePaidAsTheyComeAndShared() {
		Quest q = new Quest();
		q.kind = Quest.Kind.SUPPLY;
		q.good = Good.GRAIN;
		q.count = 40;
		q.reward = 10;
		var a = q.deliver("alex", 10, 100);
		assertEquals(10, a.taken());
		assertEquals(2, a.emeralds(), "a quarter of 10, rounded down");
		var b = q.deliver("sam", 64, 100);
		assertEquals(30, b.taken(), "only what's still wanted");
		assertEquals(8, b.emeralds(), "the rest, so the whole pays exactly 10");
		assertTrue(q.complete());
		assertEquals(10, q.paid);
		assertEquals(Reputation.REQUEST_DONE, a.standing() + b.standing(), 1e-5);
		assertEquals(10, q.helpers.get("alex"));
		assertEquals(Quest.Delivery.NONE, q.deliver("alex", 5, 100), "nothing more once done");
		Quest poor = new Quest();
		poor.kind = Quest.Kind.SUPPLY;
		poor.count = 10;
		poor.reward = 10;
		assertEquals(3, poor.deliver("alex", 10, 3.7).emeralds(), "an empty treasury pays what it can");
	}

	@Test
	void heldItemsFindTheirRequest() {
		Quest s = new Quest();
		s.kind = Quest.Kind.SUPPLY;
		s.good = Good.WOOD;
		s.count = 10;
		Quest b = new Quest();
		b.kind = Quest.Kind.BUILD;
		b.good = Good.WOOD;
		b.count = 10;
		assertSame(b, QuestBoard.forGood(List.of(s, b), Good.WOOD), "materials first");
		assertNull(QuestBoard.forGood(List.of(s, b), Good.FISH));
		assertNull(QuestBoard.forGood(List.of(s, b), null));
	}

	@Test
	void afterADisasterTheVillageAsksForReliefAndPaysMore() {
		Economy e = new Economy();
		e.treasury = 40;
		e.demand.put(Good.WOOD, 2.0);
		e.demand.put(Good.GRAIN, 1.0);
		e.add(Good.WOOD, 10); // five days
		e.add(Good.GRAIN, 100);
		var in = new QuestBoard.Input("Ashby", e, null, 999, List.of(), 100, "4Sp10", "the fire", List.of(Good.WOOD, Good.TOOLS));
		List<Quest> q = QuestBoard.plan(new ArrayList<>(), in, new Random(1), 1);
		Quest relief = q.stream().filter(x -> x.relief).findFirst().orElseThrow();
		assertEquals(Good.WOOD, relief.good);
		assertTrue(relief.title.contains("after the fire"), relief.title);
		var plain = QuestBoard.plan(new ArrayList<>(), new QuestBoard.Input("Ashby", e, null, 999, List.of(), 100, "4Sp10"), new Random(1), 1);
		Quest usual = plain.stream().filter(x -> x.good == Good.WOOD).findFirst().orElseThrow();
		assertTrue(!usual.relief && relief.reward > usual.reward, "relief pays more: " + relief.reward + " vs " + usual.reward);
		assertTrue(relief.deliver("p", relief.count, 100).standing() > usual.deliver("p", usual.count, 100).standing(), "and earns more standing");
		assertTrue(QuestBoard.plan(q, in, new Random(1), 9).stream().noneMatch(x -> x.relief), "no second while the first is up");
	}
}
