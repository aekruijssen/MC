package akru.villagers.player;

import akru.villagers.world.Edge;
import akru.villagers.world.WorldState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReputationTest {
	static final UUID ALEX = UUID.randomUUID();

	@Test
	void deedsAddUpAndFadeOverYears() {
		Standing s = new Standing("Alex");
		s.add("1Sp1", 0, "Brought grain in the famine", 20, false);
		assertEquals(20, s.score(0), 1e-9);
		assertEquals(10, s.score((long) Standing.HALF_LIFE_DAYS), 1e-6, "half as much after the half-life");
		s.add("1Sp2", 1, "Killed Edda", Reputation.KILLED_VILLAGER, false);
		assertTrue(s.score(1) < 0);
		for (int i = 0; i < 20; i++) {
			s.add("1Sp2", 1, "Killed someone", -45, false);
		}
		assertEquals(-100, s.score(1), 1e-9, "never below -100");
	}

	@Test
	void everydayDeedsMergePerDayUpToACap() {
		Standing s = new Standing("Alex");
		for (int i = 0; i < 50; i++) {
			s.addMerged("1Sp1", 0, "Traded at the market", Reputation.TRADE, Reputation.TRADE_DAILY_CAP);
		}
		assertEquals(1, s.deeds.size(), "one deed for the day");
		assertEquals(Reputation.TRADE_DAILY_CAP, s.deeds.get(0).weight, 1e-6);
		assertEquals(0, s.addMerged("1Sp1", 0, "Traded at the market", Reputation.TRADE, Reputation.TRADE_DAILY_CAP), 1e-6, "nothing more today");
		s.addMerged("1Sp2", 1, "Traded at the market", Reputation.TRADE, Reputation.TRADE_DAILY_CAP);
		assertEquals(2, s.deeds.size(), "a new day, a new deed");
		s.addMerged("1Sp2", 1, "Hurt someone", -3, -6);
		s.addMerged("1Sp2", 1, "Hurt someone", -3, -6);
		s.addMerged("1Sp2", 1, "Hurt someone", -3, -6);
		assertEquals(-6, s.deeds.get(2).weight, 1e-6, "negative caps work too");
	}

	@Test
	void theListKeepsWhatMattersMost() {
		Standing s = new Standing("Alex");
		s.add("1Sp1", 0, "Killed Edda", -45, false);
		for (int i = 0; i < Standing.MAX_DEEDS + 10; i++) {
			s.add("1Sp1", 0, "small " + i, 0.1f, false);
		}
		assertEquals(Standing.MAX_DEEDS, s.deeds.size());
		assertTrue(s.deeds.stream().anyMatch(d -> d.text.equals("Killed Edda")), "the killing is not forgotten for a trade");
		assertEquals("Killed Edda", s.notable(0, 1).get(0).text);
	}

	@Test
	void tiersAndWhatTheyMean() {
		assertEquals(Reputation.Tier.STRANGER, Reputation.Tier.of(0));
		assertEquals(Reputation.Tier.HONOURED, Reputation.Tier.of(80));
		assertEquals(Reputation.Tier.FRIEND, Reputation.Tier.of(45));
		assertEquals(Reputation.Tier.HATED, Reputation.Tier.of(-61));
		assertEquals(Reputation.Tier.HATED, Reputation.Tier.of(-100));
		assertFalse(Reputation.Tier.HATED.trades());
		assertTrue(Reputation.Tier.DISTRUSTED.trades());
		assertTrue(Reputation.Tier.HONOURED.priceFactor() < 0 && Reputation.Tier.DISTRUSTED.priceFactor() > 0);
		assertFalse(Reputation.Tier.DISTRUSTED.trusted());
	}

	@Test
	void standingBlendsDeedsWithHowPeopleFeel() {
		Standing s = new Standing("Alex");
		s.add("1Sp1", 0, "Helped", 50, false);
		assertEquals(50, Reputation.score(s, 0, List.of()), 1e-9, "nobody knows them personally: deeds only");
		double few = Reputation.score(s, 0, List.of(-50f));
		double many = Reputation.score(s, 0, List.of(-50f, -50f, -50f, -50f, -50f, -50f));
		assertTrue(many < few && few < 50, "the more people dislike them, the more it counts: " + few + " " + many);
		assertEquals(50 * 0.6 - 50 * 0.4, many, 1e-6);
		assertEquals(30 * 0.4, Reputation.score(null, 0, List.of(30f, 30f, 30f, 30f, 30f)), 1e-6, "people alone, with no deeds");
	}

	static WorldState chain() {
		// 1 - 2 - 3 - 4, each a day or two apart, all known
		WorldState w = new WorldState();
		for (int i = 1; i <= 3; i++) {
			Edge e = new Edge();
			e.a = i;
			e.b = i + 1;
			e.distance = 300;
			e.cost = 300;
			e.passable = true;
			e.known = true;
			w.edges.add(e);
		}
		w.reindex();
		return w;
	}

	@Test
	void wordOfABigDeedTravelsAndFades() {
		WorldState w = chain();
		assertTrue(Reputation.spread(w, 1, ALEX, "Alex", "killed Edda", -5, 0, "1Sp1", 0).isEmpty(), "small deeds stay at home");
		List<Reputation.Word> pending = new ArrayList<>(Reputation.spread(w, 2, ALEX, "Alex", "killed Edda in Ashby", -45, 0, "1Sp1", 0));
		assertEquals(2, pending.size(), "both neighbours of 2");
		assertTrue(pending.stream().allMatch(x -> x.weight == -22.5f && x.arrives > 0));
		List<Reputation.Word> heard = new ArrayList<>();
		for (long day = 0; day < 30; day++) {
			heard.addAll(Reputation.arrive(w, pending, day, "d", (v, x) -> heard.stream().anyMatch(h -> h.village == v && h.text.equals(x.text))));
		}
		assertTrue(heard.stream().anyMatch(x -> x.village == 1 && x.weight == -22.5f));
		assertTrue(heard.stream().anyMatch(x -> x.village == 3 && x.weight == -22.5f));
		assertTrue(heard.stream().anyMatch(x -> x.village == 4 && Math.abs(x.weight + 11.25f) < 1e-4), "two villages on, a quarter");
		assertTrue(heard.stream().noneMatch(x -> x.village == 2), "not told back to where it happened");
		assertTrue(pending.isEmpty(), "and then it stops");
	}

	@Test
	void unknownWaysCarryNoWord() {
		WorldState w = chain();
		w.edges.forEach(e -> e.known = false);
		assertTrue(Reputation.spread(w, 2, ALEX, "Alex", "x", -45, 0, "1Sp1", 0).isEmpty());
	}
}
