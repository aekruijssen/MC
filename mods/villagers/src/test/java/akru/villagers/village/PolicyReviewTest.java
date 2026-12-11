package akru.villagers.village;

import akru.villagers.village.society.Governance;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PolicyReviewTest {
	static PolicyReview.Situation calm() {
		return new PolicyReview.Situation(25, 3, 100_000 / 2, 1, 60, 60, 0, 0);
	}

	@Test
	void leanStoresMeanKeepingMoreAndBuyingFood() {
		Governance g = new Governance();
		List<PolicyReview.Change> c = PolicyReview.review(g, new PolicyReview.Situation(5, 4, 1000, 1, 60, 60, 0, 0));
		assertEquals(60, g.policy(Governance.Policy.TAXES), 1e-6, "up by one step");
		assertEquals(60, g.policy(Governance.Policy.TRADE), 1e-6);
		assertTrue(c.stream().anyMatch(x -> PolicyReview.describe(x).equals("raised stores levy (the stores ran low)")));
	}

	@Test
	void attacksRaiseDefenceMoreUnderABoldLeader() {
		Governance meek = new Governance();
		Governance bold = new Governance();
		for (int season = 0; season < 6; season++) {
			PolicyReview.review(meek, new PolicyReview.Situation(25, 3, 10, 1, 60, 60, -1, 0));
			PolicyReview.review(bold, new PolicyReview.Situation(25, 3, 10, 1, 60, 60, 1, 0));
		}
		assertTrue(meek.policy(Governance.Policy.DEFENCE) >= 64);
		assertTrue(bold.policy(Governance.Policy.DEFENCE) > meek.policy(Governance.Policy.DEFENCE));
	}

	@Test
	void aFullVillageBuildsAndARestlessOneFeasts() {
		Governance g = new Governance();
		PolicyReview.review(g, new PolicyReview.Situation(30, 3, 1000, 0, 35, 30, 0, 0.5f));
		assertTrue(g.policy(Governance.Policy.BUILDING) > 50);
		assertTrue(g.policy(Governance.Policy.FESTIVALS) > 50);
		assertTrue(g.policy(Governance.Policy.OUTSIDERS) < 50, "full: fewer welcomed");
	}

	@Test
	void policiesMoveSlowlyAndStayInRange() {
		Governance g = new Governance();
		for (int i = 0; i < 40; i++) {
			for (PolicyReview.Change c : PolicyReview.review(g, new PolicyReview.Situation(i % 2 == 0 ? 0 : 99, i % 3, i * 50, i % 5 - 1, i * 2.5f, 100 - i * 2.5f, 1, -1))) {
				assertTrue(Math.abs(c.to() - c.from()) <= PolicyReview.MAX_STEP + 1e-6, c.toString());
				assertTrue(c.to() >= 0 && c.to() <= 100);
			}
		}
	}

	@Test
	void steadyTimesChangeLittle() {
		Governance g = new Governance();
		assertTrue(PolicyReview.review(g, calm()).size() <= 1, "nothing much to change");
	}
}
