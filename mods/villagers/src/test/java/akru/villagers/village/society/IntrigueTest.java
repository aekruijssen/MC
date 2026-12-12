package akru.villagers.village.society;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Intrigue: plots against a leader losing trust, rivalries hardening into feuds, and marriages ending them. */
public class IntrigueTest {
	/** A Random whose rolls are set: each nextDouble returns the next of these, then the last again. */
	public static Random rolls(double... d) {
		return new Random() {
			int i;

			@Override
			public double nextDouble() {
				return d[Math.min(i++, d.length - 1)];
			}

			@Override
			public int nextInt(int bound) {
				return 0;
			}
		};
	}

	final Ref ada = new Ref("a", "Ada Fenn");
	final Ref bo = new Ref("b", "Bo Hale");
	final Ref cy = new Ref("c", "Cy Marsh");

	Society uneasy() {
		Society s = new Society();
		s.governance.leader = ada;
		s.governance.legitimacy = 20;
		s.governance.council.add(ada);
		s.governance.council.add(bo);
		return s;
	}

	List<Intrigue.Plotter> people() {
		return List.of(new Intrigue.Plotter(bo, 0.8f, "Hale"), new Intrigue.Plotter(cy, -0.2f, "Marsh"));
	}

	@Test
	void noOnePlotsAgainstALeaderTheyTrust() {
		assertEquals(0, Intrigue.plotChance(Intrigue.UNEASY));
		assertEquals(0, Intrigue.plotChance(90));
		assertTrue(Intrigue.plotChance(10) > Intrigue.plotChance(40), "the less trust, the likelier");
		Society s = uneasy();
		s.governance.legitimacy = 80;
		assertTrue(Intrigue.season(s, people(), "Fenn", rolls(0), "d1").isEmpty());
		assertSame(ada, s.governance.leader);
	}

	@Test
	void aPlotThatSucceedsPutsTheBoldestInTheLeadersPlace() {
		Society s = uneasy();
		var out = Intrigue.season(s, people(), "Fenn", rolls(0, 0), "d10");
		assertEquals(1, out.size());
		assertEquals(HistoricalEvent.Kind.COUP, out.get(0).kind());
		assertTrue(out.get(0).line().contains("Bo Hale"), out.get(0).line());
		assertTrue(s.governance.leader.is("b"), "the boldest was the ringleader");
		assertEquals(35, s.governance.legitimacy);
		assertTrue(s.governance.council.stream().noneMatch(c -> c.is("a")), "the old leader is out of the council");
		assertEquals("d10", s.governance.since);
	}

	@Test
	void aPlotFoundOutStrengthensTheLeaderAndMakesTheFamiliesRivals() {
		Society s = uneasy();
		var out = Intrigue.season(s, people(), "Fenn", rolls(0, 0.99), "d10");
		assertEquals(1, out.size());
		assertTrue(out.get(0).line().contains("found out"), out.get(0).line());
		assertTrue(s.governance.leader.is("a"));
		assertEquals(28, s.governance.legitimacy, 1e-6);
		assertTrue(s.governance.council.stream().noneMatch(c -> c.is("b")), "the plotter lost their seat");
		assertEquals(1, s.ties.size());
		Tie t = s.ties.get(0);
		assertEquals(Tie.Kind.RIVALRY, t.kind);
		assertEquals(List.of("Fenn", "Hale"), List.of(t.aName, t.bName));
	}

	@Test
	void rivalriesHardenIntoFeudsThatFlareAndAMarriageEndsThem() {
		Society s = new Society();
		Intrigue.rivals(s, "Fenn", "Hale", "a cow", "d1");
		Intrigue.rivals(s, "Hale", "Fenn", "a cow", "d2");
		Tie t = s.ties.get(0);
		assertEquals(1, s.ties.size(), "the same rivalry, deeper");
		assertEquals(75, t.strength, 1e-6);
		var out = Intrigue.season(s, List.of(), null, rolls(0), "d30");
		assertEquals(Tie.Kind.FEUD, t.kind);
		assertTrue(out.get(0).line().contains("hardened into a feud"));
		out = Intrigue.season(s, List.of(), null, rolls(0), "d60");
		assertEquals(1, out.size());
		assertEquals(85, t.strength, 1e-6, "a flare deepens it");
		assertNull(Intrigue.wed(s, "Fenn", "Marsh", "d70"), "no feud between those two");
		assertNotNull(Intrigue.wed(s, "Hale", "Fenn", "d70"));
		assertTrue(s.ties.isEmpty());
	}
}
