package akru.villagers.player;

import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Ref;
import akru.villagers.world.Relation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CitizenshipTest {

	@Test
	void openVillagesAskLessOfNewcomers() {
		var closed = Citizenship.rules(GovernmentType.ELECTED_MAYOR, 0);
		var open = Citizenship.rules(GovernmentType.ELECTED_MAYOR, 100);
		assertEquals(15, closed.days());
		assertEquals(5, open.days());
		assertEquals(Reputation.Tier.WELCOME.from, open.standing());
		assertTrue(Citizenship.rules(GovernmentType.ELDER_COUNCIL, 50).days() > Citizenship.rules(GovernmentType.ELECTED_MAYOR, 50).days(), "elders are slow");
		assertTrue(Citizenship.rules(GovernmentType.STRONGMAN, 50).days() < Citizenship.rules(GovernmentType.ELECTED_MAYOR, 50).days(), "the Warden isn't");
		assertEquals(Reputation.Tier.FRIEND.from, Citizenship.rules(GovernmentType.HEREDITARY_CHIEF, 50).standing(), "chiefs want friends");
		assertEquals(Reputation.Tier.FRIEND.from, Citizenship.rules(GovernmentType.THEOCRACY, 50).standing());
	}

	@Test
	void whoMayBecomeACitizen() {
		var r = Citizenship.rules(GovernmentType.ELECTED_MAYOR, 50);
		assertTrue(Citizenship.apply(r, 30, 10, null, false, false).ok());
		assertTrue(Citizenship.apply(r, 10, 10, null, false, false).reason().contains("know you well enough"));
		assertTrue(Citizenship.apply(r, 30, 3, null, false, false).reason().contains("7 more days"));
		assertTrue(Citizenship.apply(r, 30, 9, null, false, false).reason().contains("1 more day)"));
		assertTrue(Citizenship.apply(r, 30, 10, "Ashby", false, false).reason().contains("You belong to Ashby"), "one village at a time");
		assertTrue(Citizenship.apply(r, 30, 10, "Ashby", true, false).reason().contains("at war with Ashby"));
		assertFalse(Citizenship.apply(r, 90, 99, null, false, true).ok(), "already one");
	}

	@Test
	void belongingColoursHowOthersSeeYou() {
		assertEquals(Citizenship.BELONGING, Citizenship.adjust(true, null));
		assertEquals(0, Citizenship.adjust(false, null), "a village that doesn't know your home");
		Relation r = new Relation();
		r.status = Relation.Status.PEACE;
		assertEquals(0, Citizenship.adjust(false, r));
		r.treaties.add(Relation.Treaty.ALLIANCE);
		assertEquals(Citizenship.ALLIED, Citizenship.adjust(false, r));
		r.treaties.clear();
		r.status = Relation.Status.WAR;
		assertEquals(Citizenship.AT_WAR, Citizenship.adjust(false, r));
		r.status = Relation.Status.SKIRMISHES;
		assertEquals(Citizenship.SKIRMISHING, Citizenship.adjust(false, r));
		r.status = Relation.Status.EMBARGO;
		assertEquals(Citizenship.EMBARGOED, Citizenship.adjust(false, r));
	}

	@Test
	void playersAreNeverMistakenForVillagers() {
		UUID id = UUID.randomUUID();
		Ref p = Citizenship.ref(id, "Alex");
		assertTrue(Citizenship.isPlayer(p));
		assertEquals(id, Citizenship.player(p));
		Ref villager = new Ref(UUID.randomUUID().toString(), "Edda");
		assertFalse(Citizenship.isPlayer(villager));
		assertNull(Citizenship.player(villager));
		assertNull(Citizenship.player(new Ref("player:nonsense", "X")));
		assertFalse(Citizenship.isPlayer(null));
	}
}
