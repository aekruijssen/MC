package akru.villagers.player;

import akru.villagers.village.society.Governance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OfficeTest {

	@Test
	void aPolicyMovesAtMostAStepASeason() {
		Office o = new Office();
		Office.Change c = o.policy(Governance.Policy.DEFENCE, 50, 100, 7);
		assertTrue(c.ok());
		assertEquals(75, c.to());
		assertTrue(c.message().contains("as far as one season allows"));
		assertFalse(o.policy(Governance.Policy.DEFENCE, 75, 100, 7).ok(), "once a season");
		assertTrue(o.policy(Governance.Policy.TRADE, 50, 60, 7).ok(), "but each policy has its own");
		assertTrue(o.policy(Governance.Policy.DEFENCE, 75, 100, 8).ok(), "and next season it can move again");
		assertFalse(o.policy(Governance.Policy.BUILDING, 50, 50.2f, 8).ok(), "no change, no change");
		assertEquals(0, o.policy(Governance.Policy.OUTSIDERS, 10, -40, 8).to(), "within 0..100");
	}

	@Test
	void peopleMindTheLevyAndLikeFestivals() {
		Office o = new Office();
		assertEquals(-4, o.policy(Governance.Policy.TAXES, 40, 60, 1).legitimacy(), 1e-4, "raising the levy costs");
		assertEquals(2, o.policy(Governance.Policy.TAXES, 60, 40, 2).legitimacy(), 1e-4, "lowering it pleases, but less");
		assertEquals(2, o.policy(Governance.Policy.FESTIVALS, 40, 60, 1).legitimacy(), 1e-4);
		assertEquals(-2, o.policy(Governance.Policy.FESTIVALS, 60, 40, 2).legitimacy(), 1e-4);
		assertEquals(0, o.policy(Governance.Policy.DEFENCE, 40, 60, 1).legitimacy(), 1e-4);
	}

	@Test
	void oneLawASeason() {
		Office o = new Office();
		Office.LawChange first = o.law(3);
		assertTrue(first.ok());
		assertEquals(-Office.LAW, first.legitimacy());
		assertFalse(o.law(3).ok());
		assertTrue(o.law(4).ok());
	}
}
