package akru.villagers.player;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BallotTest {

	private static Ballot ballot(Ballot.Candidate... cs) {
		Ballot b = new Ballot();
		b.date = "1 Su Y12";
		b.candidates.addAll(List.of(cs));
		return b;
	}

	private static List<Ballot.Voter> voters(int n) {
		List<Ballot.Voter> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			out.add(new Ballot.Voter("v" + i, Map.of()));
		}
		return out;
	}

	@Test
	void everyVillagerVotesOnceAndTheRespectedUsuallyWin() {
		int wins = 0;
		for (int seed = 0; seed < 50; seed++) {
			Ballot b = ballot(new Ballot.Candidate("a", "Ada", false, 2.0), new Ballot.Candidate("b", "Bram", false, 1.0));
			Ballot.Count c = b.count(voters(12), null, 60, Set.of(), new Random(seed));
			assertEquals(12, c.votes(b.candidate("a")) + c.votes(b.candidate("b")), "one vote each");
			if (c.winner().id.equals("a")) {
				wins++;
			}
		}
		assertTrue(wins >= 45, "the respected one nearly always wins: " + wins);
	}

	@Test
	void candidatesVoteForThemselves() {
		Ballot b = ballot(new Ballot.Candidate("a", "Ada", false, 5.0), new Ballot.Candidate("b", "Bram", false, 0.0));
		List<Ballot.Voter> vs = List.of(new Ballot.Voter("b", Map.of()));
		assertEquals("b", b.count(vs, null, 50, Set.of(), new Random(1)).winner().id, "Bram votes for Bram");
	}

	@Test
	void feelingsTipVoters() {
		int bram = 0;
		for (int seed = 0; seed < 50; seed++) {
			Ballot b = ballot(new Ballot.Candidate("a", "Ada", false, 1.5), new Ballot.Candidate("b", "Bram", false, 1.0));
			List<Ballot.Voter> vs = new ArrayList<>();
			for (int i = 0; i < 10; i++) {
				vs.add(new Ballot.Voter("v" + i, Map.of("b", 100f, "a", -50f)));
			}
			if (b.count(vs, null, 50, Set.of(), new Random(seed)).winner().id.equals("b")) {
				bram++;
			}
		}
		assertTrue(bram >= 45, "a village that loves Bram votes for him: " + bram);
	}

	@Test
	void citizensVotesCountAndCanDecideACloseRace() {
		Ballot b = ballot(new Ballot.Candidate("a", "Ada", false, 1.0), new Ballot.Candidate("b", "Bram", false, 1.0));
		// two voters split by their own feelings, then three citizens tip it
		List<Ballot.Voter> vs = List.of(new Ballot.Voter("v1", Map.of("a", 100f, "b", -100f)), new Ballot.Voter("v2", Map.of("b", 100f, "a", -100f)));
		b.votes.put("p1", "b");
		b.votes.put("p2", "b");
		b.votes.put("p3", "b");
		b.votes.put("stranger", "a");
		Ballot.Count c = b.count(vs, null, 50, Set.of("p1", "p2", "p3"), new Random(1));
		assertEquals("b", c.winner().id);
		assertEquals(4, c.votes(c.winner()));
		assertEquals(3, c.players(), "only citizens' votes count");
		assertEquals("4 votes to 1", c.margin());
	}

	@Test
	void anUnpopularGovernmentHurtsTheIncumbent() {
		int kept = 0;
		int keptLoved = 0;
		for (int seed = 0; seed < 60; seed++) {
			Ballot b = ballot(new Ballot.Candidate("a", "Ada", false, 1.5), new Ballot.Candidate("b", "Bram", false, 1.5));
			if (b.count(voters(15), "a", 5, Set.of(), new Random(seed)).winner().id.equals("a")) {
				kept++;
			}
			if (b.count(voters(15), "a", 95, Set.of(), new Random(seed)).winner().id.equals("a")) {
				keptLoved++;
			}
		}
		assertTrue(kept < 20 && keptLoved > 40, "kept " + kept + " when hated, " + keptLoved + " when loved");
	}

	@Test
	void aWellLikedCitizenCanWin() {
		assertEquals(0, Ballot.playerAppeal(-50));
		assertTrue(Ballot.playerAppeal(80) > 1.9, "an honoured citizen rates like a respected elder");
		Ballot b = ballot(new Ballot.Candidate("a", "Ada", false, 1.0), new Ballot.Candidate("player:x", "Alex", true, Ballot.playerAppeal(90)));
		assertEquals("player:x", b.count(voters(10), null, 50, Set.of(), new Random(3)).winner().id);
	}

	@Test
	void nobodyStandingNobodyWins() {
		Ballot.Count c = new Ballot().count(voters(5), null, 50, Set.of(), new Random(1));
		assertNull(c.winner());
	}

	@Test
	void candidatesAreFoundByIdOrName() {
		Ballot b = ballot(new Ballot.Candidate("a", "Ada Fenn", false, 1.0));
		assertEquals("a", b.candidate("ada fenn").id);
		assertEquals("a", b.candidate("a").id);
		assertNull(b.candidate("Bram"));
		assertTrue(b.stands("a"));
	}
}
