package akru.villagers.villager.social;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SocialTest {
	private static final CalendarInstant NOW = new CalendarInstant(4, 10, 30);

	@Test
	void warmCompatiblePeopleBecomeFriends() {
		Personality warm = new Personality().set(Axis.WARMTH, 0.8f);
		float c = SocialLogic.compatibility(warm, Set.of(), warm, Set.of());
		assertTrue(c > 0.3);
		Relationship r = new Relationship();
		Random rnd = new Random(1);
		for (int i = 0; i < 40; i++) {
			SocialLogic.meet(r, c, Set.of(), rnd);
		}
		assertTrue(r.isFriend(), "affinity " + r.affinity);
		assertTrue(r.familiarity >= 80);
		assertTrue(r.trust > 40);
	}

	@Test
	void honestAndSchemersClash() {
		Personality p = new Personality();
		assertTrue(SocialLogic.compatibility(p, Set.of(Trait.HONEST), p, Set.of(Trait.SCHEMER)) < -0.3);
		Personality hot = new Personality().set(Axis.TEMPER, -0.9f);
		assertTrue(SocialLogic.compatibility(hot, Set.of(), hot, Set.of()) < 0);
	}

	@Test
	void feelingsFadeExceptGrudges() {
		Relationships rs = new Relationships();
		UUID enemy = UUID.randomUUID();
		UUID pal = UUID.randomUUID();
		UUID mum = UUID.randomUUID();
		rs.getOrCreate(enemy, "E").affinity = -60;
		rs.getOrCreate(pal, "P").affinity = 60;
		Relationship m = rs.getOrCreate(mum, "M");
		m.affinity = 60;
		m.tags.add(RelationTag.PARENT);

		Relationships grudge = Relationships.fromNbt(rs.toNbt());
		rs.decay(4, Set.of());
		grudge.decay(4, Set.of(Trait.GRUDGE_HOLDER));

		assertTrue(rs.get(enemy).affinity > -60);
		assertEquals(-60, grudge.get(enemy).affinity, 0.01);
		assertTrue(rs.get(pal).affinity < 60);
		assertTrue(rs.get(mum).affinity >= 30, "family stays fond");
	}

	@Test
	void trimKeepsFamilyAndStrongestFeelings() {
		Relationships rs = new Relationships();
		UUID sister = UUID.randomUUID();
		Relationship s = rs.getOrCreate(sister, "S");
		s.tags.add(RelationTag.SIBLING);
		UUID best = UUID.randomUUID();
		rs.getOrCreate(best, "B").affinity = 90;
		for (int i = 0; i < 40; i++) {
			rs.getOrCreate(UUID.randomUUID(), "x" + i).familiarity = i;
		}
		rs.trim(10);
		assertEquals(10, rs.size());
		assertNotNull(rs.get(sister));
		assertNotNull(rs.get(best));
	}

	@Test
	void relationshipRoundTripAndLabels() {
		Relationship r = new Relationship();
		r.affinity = 55;
		r.trust = 70;
		r.familiarity = 33;
		r.name = "Vera";
		r.tags.add(RelationTag.PARTNER);
		Relationship q = Relationship.fromNbt(r.toNbt());
		assertEquals(55, q.affinity);
		assertEquals(r.tags, q.tags);
		assertEquals("Vera", q.name);
		assertEquals("Partner, friend", q.label());
		assertEquals("Stranger", new Relationship().label());
	}

	@Test
	void memoriesFadeAndGrudgesStay() {
		Memories m = new Memories();
		UUID p = UUID.randomUUID();
		m.add(Memories.of(MemoryType.ATTACKED, p, "Steve", NOW, "Attacked by Steve"));
		m.add(Memories.of(MemoryType.TRADED_WITH, p, "Steve", NOW, "Traded"));
		Memories grudge = Memories.fromNbt(m.toNbt());
		m.fade(5, Set.of());
		grudge.fade(5, Set.of(Trait.GRUDGE_HOLDER));
		assertTrue(m.all().isEmpty(), "ordinary memories are forgotten after 5 seasons");
		assertTrue(grudge.has(MemoryType.ATTACKED));
		assertTrue(grudge.moodEffect() < 0);
	}

	@Test
	void lifeEventsAreNeverForgotten() {
		Memories m = new Memories();
		m.add(Memories.of(MemoryType.BORN_CHILD, UUID.randomUUID(), "Ivy", NOW, "Ivy was born"));
		m.fade(100, Set.of());
		assertTrue(m.has(MemoryType.BORN_CHILD));
	}

	@Test
	void repeatedSmallThingsStrengthenOneMemory() {
		Memories m = new Memories();
		UUID p = UUID.randomUUID();
		for (int i = 0; i < 5; i++) {
			m.add(Memories.of(MemoryType.TRADED_WITH, p, "Steve", NOW, "Traded with Steve"));
		}
		assertEquals(1, m.all().size());
		assertEquals(5, m.all().get(0).count);
		assertTrue(m.all().get(0).weight > MemoryType.TRADED_WITH.defaultWeight());
	}

	@Test
	void memoriesAreCappedAndGriefDetected() {
		Memories m = new Memories();
		for (int i = 0; i < Memories.MAX + 20; i++) {
			m.add(Memories.of(MemoryType.TRADED_WITH, UUID.randomUUID(), "p" + i, NOW, "t"));
		}
		m.add(Memories.of(MemoryType.RELATIVE_DIED, UUID.randomUUID(), "Gran", NOW, "Gran died"));
		assertEquals(Memories.MAX, m.all().size());
		assertTrue(m.isGrieving());
		assertTrue(m.moodEffect() >= -30 && m.moodEffect() <= 30);
	}
}
