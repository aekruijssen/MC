package akru.villagers.villager;

import akru.villagers.villager.NameplateLogic.Action;
import akru.villagers.villager.NameplateLogic.Decision;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NameplateLogicTest {
	@Test
	void setsNameOnUnnamedVillager() {
		Decision d = NameplateLogic.decide(null, null, null, "Alden Oakes", true);
		assertEquals(Action.SET, d.action());
		assertEquals("Alden Oakes", d.name());
		assertNull(d.newNickname());
		assertEquals("Alden Oakes", d.lastNameplate());
	}

	@Test
	void keepsNameWhenAlreadyCorrect() {
		Decision d = NameplateLogic.decide("Alden Oakes", "Alden Oakes", null, "Alden Oakes", true);
		assertEquals(Action.KEEP, d.action());
		assertNull(d.newNickname());
	}

	@Test
	void nameTagBecomesNickname() {
		Decision d = NameplateLogic.decide("Bob", "Alden Oakes", null, "Alden Oakes", true);
		assertEquals(Action.KEEP, d.action());
		assertEquals("Bob", d.newNickname());
		assertEquals("Bob", d.lastNameplate());
	}

	@Test
	void nameTagBeforeTrackingIsKeptAsNickname() {
		// the tracker stores the existing custom name as nickname + last nameplate on creation
		Decision d = NameplateLogic.decide("Bob", "Bob", "Bob", "Bob", true);
		assertEquals(Action.KEEP, d.action());
		assertNull(d.newNickname());
	}

	@Test
	void secondNameTagReplacesNickname() {
		Decision d = NameplateLogic.decide("Robert", "Bob", "Bob", "Bob", true);
		assertEquals("Robert", d.newNickname());
	}

	@Test
	void turningNameplatesOffRemovesOurNamesOnly() {
		Decision ours = NameplateLogic.decide("Alden Oakes", "Alden Oakes", null, "Alden Oakes", false);
		assertEquals(Action.CLEAR, ours.action());
		assertNull(ours.lastNameplate());

		Decision playerGiven = NameplateLogic.decide("Bob", "Bob", "Bob", "Bob", false);
		assertEquals(Action.KEEP, playerGiven.action());

		Decision nothing = NameplateLogic.decide(null, null, null, "Alden Oakes", false);
		assertEquals(Action.KEEP, nothing.action());
	}
}
