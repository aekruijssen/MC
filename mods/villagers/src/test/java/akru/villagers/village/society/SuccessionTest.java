package akru.villagers.village.society;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class SuccessionTest {
	static Succession.Candidate c(String id, double age) {
		return new Succession.Candidate(id, id, age, 40, 0, 0, 0, 0, 0, false, false, false);
	}

	static Succession.Candidate c(String id, double age, float skill, float bold, boolean clergy, boolean guild) {
		return new Succession.Candidate(id, id, age, skill, bold, 0, 0, 0, 0, false, clergy, guild);
	}

	// chief -> son (12), daughter (14); daughter -> grandchild (9). chief's brother -> nephew (15)
	static final Map<String, List<String>> PARENTS = Map.of(
			"son", List.of("chief", "x"), "daughter", List.of("chief", "x"), "grandchild", List.of("daughter", "y"),
			"chief", List.of("gp1", "gp2"), "brother", List.of("gp1", "gp2"), "nephew", List.of("brother", "z"));

	static List<String> parents(String id) {
		return PARENTS.getOrDefault(id, List.of());
	}

	@Test
	void theEldestChildInherits() {
		List<Succession.Candidate> adults = List.of(c("son", 12), c("daughter", 14), c("grandchild", 9), c("nephew", 15), c("stranger", 20));
		Succession.Outcome o = Succession.choose(GovernmentType.HEREDITARY_CHIEF, adults, "chief", SuccessionTest::parents, new Random(1));
		assertEquals("daughter", o.leader().id());
		assertEquals("as heir", o.how());
	}

	@Test
	void grandchildrenBeforeCousins() {
		List<Succession.Candidate> adults = List.of(c("grandchild", 9), c("nephew", 15), c("stranger", 20));
		assertEquals("grandchild", Succession.choose(GovernmentType.HEREDITARY_CHIEF, adults, "chief", SuccessionTest::parents, new Random(1)).leader().id());
	}

	@Test
	void noDescendantsThenASiblingsLine() {
		List<Succession.Candidate> adults = List.of(c("nephew", 15), c("stranger", 20));
		assertEquals("nephew", Succession.choose(GovernmentType.HEREDITARY_CHIEF, adults, "chief", SuccessionTest::parents, new Random(1)).leader().id());
	}

	@Test
	void noHeirStartsANewLine() {
		Succession.Outcome o = Succession.choose(GovernmentType.HEREDITARY_CHIEF, List.of(c("stranger", 20)), "chief", SuccessionTest::parents, new Random(1));
		assertEquals("stranger", o.leader().id());
		assertTrue(o.how().startsWith("founding a new line"));
	}

	@Test
	void eldersChooseAnElder() {
		List<Succession.Candidate> adults = List.of(c("young", 9), c("old", 25), c("middle", 14));
		assertEquals("old", Succession.choose(GovernmentType.ELDER_COUNCIL, adults, null, SuccessionTest::parents, new Random(1)).leader().id());
	}

	@Test
	void theocraciesChooseTheClergy() {
		List<Succession.Candidate> adults = List.of(c("farmer", 20, 90, 0, false, false), c("priest", 12, 30, 0, true, false));
		assertEquals("priest", Succession.choose(GovernmentType.THEOCRACY, adults, null, SuccessionTest::parents, new Random(1)).leader().id());
	}

	@Test
	void guildCouncilsChooseAGuildmaster() {
		List<Succession.Candidate> adults = List.of(c("elder", 25, 20, 0, false, false), c("master", 14, 80, 0, false, true), c("master2", 14, 60, 0, false, true));
		assertEquals("master", Succession.choose(GovernmentType.GUILD_OLIGARCHY, adults, null, SuccessionTest::parents, new Random(1)).leader().id());
	}

	@Test
	void strongmenAreBold() {
		List<Succession.Candidate> adults = List.of(c("meek", 14, 50, -0.8f, false, false), c("bold", 14, 50, 0.9f, false, false));
		int bold = 0;
		for (int i = 0; i < 50; i++) {
			if (Succession.choose(GovernmentType.STRONGMAN, adults, null, SuccessionTest::parents, new Random(i)).leader().id().equals("bold")) {
				bold++;
			}
		}
		assertEquals(50, bold);
	}

	@Test
	void respectedIncumbentsUsuallyWin() {
		Succession.Candidate mayor = c("mayor", 16);
		List<Succession.Candidate> adults = List.of(mayor, c("a", 16), c("b", 16), c("d", 16));
		int popular = 0;
		int unpopular = 0;
		for (int i = 0; i < 200; i++) {
			popular += Succession.elect(adults, mayor, 95f, new Random(i)).leader() == mayor ? 1 : 0;
			unpopular += Succession.elect(adults, mayor, 10f, new Random(i)).leader() == mayor ? 1 : 0;
		}
		assertTrue(popular > 120, "a popular mayor is usually re-elected: " + popular);
		assertTrue(unpopular < popular / 2, "an unpopular one usually isn't: " + unpopular);
	}

	@Test
	void nobodyToChoose() {
		for (GovernmentType t : GovernmentType.values()) {
			assertNull(Succession.choose(t, List.of(), null, SuccessionTest::parents, new Random(1)).leader());
		}
	}
}
