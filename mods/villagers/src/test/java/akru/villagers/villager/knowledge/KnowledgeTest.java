package akru.villagers.villager.knowledge;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.social.Relationship;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class KnowledgeTest {
	private static final CalendarInstant NOW = new CalendarInstant(3, 1, 30);

	@Test
	void learnsEachFactOnce() {
		Knowledge k = new Knowledge();
		assertTrue(k.learn(Rumours.rumour("death:1", "Alva died", NOW)));
		assertFalse(k.learn(Rumours.rumour("death:1", "Alva died", NOW)));
		assertEquals(1, k.size());
	}

	@Test
	void forgetsOldRumoursBeforePlacesWhenFull() {
		Knowledge k = new Knowledge();
		k.learn(Rumours.place("place:home", "Home: Oakbury", NOW));
		for (int i = 0; i < Knowledge.MAX + 5; i++) {
			k.learn(Rumours.rumour("r" + i, "rumour " + i, NOW));
		}
		assertEquals(Knowledge.MAX, k.size());
		assertTrue(k.knows("place:home"), "places outlast gossip");
		assertFalse(k.knows("r0"));
		assertTrue(k.knows("r" + (Knowledge.MAX + 4)));
	}

	@Test
	void tellsOnlyWhatTheListenerDoesntKnow() {
		Knowledge a = new Knowledge();
		Knowledge b = new Knowledge();
		a.learn(Rumours.rumour("x", "x", NOW));
		b.learn(Rumours.rumour("x", "x", NOW));
		assertNull(a.somethingToTell(b, new Random(1)));
		a.learn(Rumours.place("p", "p", NOW));
		assertEquals("p", a.somethingToTell(b, new Random(1)).key());
		Fact told = a.get("p").retold("Bram", NOW);
		assertFalse(told.firsthand());
		assertEquals("Bram", told.heardFrom());
	}

	@Test
	void techniquesAreCountedPerSkill() {
		Knowledge k = new Knowledge();
		k.learn(Rumours.technique("farming", "journeyman", "Journeyman techniques of farming", NOW));
		k.learn(Rumours.technique("farming", "master", "Master techniques of farming", NOW));
		k.learn(Rumours.technique("smithing", "journeyman", "Journeyman techniques of smithing", NOW));
		assertEquals(2, k.techniques("farming"));
		assertEquals(1, k.techniques("smithing"));
		assertEquals(0, k.techniques("fishing"));
	}

	@Test
	void roundTripsThroughNbt() {
		Knowledge k = new Knowledge();
		UUID player = UUID.randomUUID();
		k.learn(Rumours.aboutPlayer("killed:1", "Steve killed Alva", player, "Steve", -1f, NOW).retold("Bram", NOW));
		k.learn(Rumours.place("place:biome:x", "There is a desert east of Oakbury", NOW));
		Knowledge q = Knowledge.fromNbt(k.toNbt());
		assertEquals(2, q.size());
		Fact f = q.get("killed:1");
		assertEquals(player, f.subject());
		assertEquals("Steve", f.subjectName());
		assertEquals(-1f, f.sentiment(), 1e-6);
		assertEquals("Bram", f.heardFrom());
		assertEquals(FactKind.PLACE, q.get("place:biome:x").kind());
	}

	@Test
	void strangersDontGossipGossipsDo() {
		Relationship stranger = new Relationship();
		assertEquals(0f, Gossip.shareChance(stranger, Set.of(Trait.GOSSIP), 1f));
		Relationship known = new Relationship();
		known.familiarity = 40;
		assertTrue(Gossip.shareChance(known, Set.of(Trait.GOSSIP), 1f) > Gossip.shareChance(known, Set.of(), 1f));
	}

	@Test
	void badNewsAboutAPlayerSoursFeelings() {
		Fact bad = Rumours.aboutPlayer("k", "Steve killed Alva", UUID.randomUUID(), "Steve", -1f, NOW);
		Relationship plain = new Relationship();
		Relationship forgiving = new Relationship();
		Relationship grudge = new Relationship();
		Gossip.hearAboutPlayer(plain, bad, Set.of());
		Gossip.hearAboutPlayer(forgiving, bad, Set.of(Trait.FORGIVING));
		Gossip.hearAboutPlayer(grudge, bad, Set.of(Trait.GRUDGE_HOLDER));
		assertTrue(grudge.affinity < plain.affinity && plain.affinity < forgiving.affinity && forgiving.affinity < 0);
		Relationship good = new Relationship();
		Gossip.hearAboutPlayer(good, Rumours.aboutPlayer("h", "Steve helped Bram", UUID.randomUUID(), "Steve", 0.6f, NOW), Set.of());
		assertTrue(good.affinity > 0);
	}

	@Test
	void compassDirections() {
		assertEquals("east", Rumours.direction(0, 0, 10, 0));
		assertEquals("north", Rumours.direction(0, 0, 0, -10));
		assertEquals("south-west", Rumours.direction(0, 0, -10, 10));
	}
}
