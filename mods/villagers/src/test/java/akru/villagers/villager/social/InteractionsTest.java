package akru.villagers.villager.social;

import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InteractionsTest {
	@Test
	void workingTogetherAndHardshipBringPeopleCloser() {
		Relationship r = new Relationship();
		SocialLogic.workTogether(r, 0.2f, 5f);
		assertTrue(r.affinity > 0 && r.familiarity > 0);
		Relationship h = new Relationship();
		float trust = h.trust;
		SocialLogic.sharedHardship(h, 3f);
		assertTrue(h.trust > trust);
	}

	@Test
	void hotTempersQuarrelMore() {
		Personality calm = new Personality().set(Axis.TEMPER, 0.8f);
		Personality hot = new Personality().set(Axis.TEMPER, -0.9f);
		assertTrue(SocialLogic.quarrelChance(hot, -0.3f, false, 1f) > SocialLogic.quarrelChance(calm, 0.5f, false, 1f) * 5);
		assertTrue(SocialLogic.quarrelChance(hot, -0.3f, true, 1f) > SocialLogic.quarrelChance(hot, -0.3f, false, 1f), "rivals quarrel more");
		assertTrue(SocialLogic.quarrelChance(hot, -1f, true, 100f) <= 0.9f);
		Relationship r = new Relationship();
		SocialLogic.quarrel(r, Set.of());
		Relationship f = new Relationship();
		SocialLogic.quarrel(f, Set.of(Trait.FORGIVING));
		assertTrue(r.affinity < f.affinity && f.affinity < 0);
	}

	@Test
	void courtshipLeadsToPartnersOnlyWhenBothCare() {
		Relationship a = new Relationship();
		Relationship b = new Relationship();
		assertFalse(SocialLogic.readyToPartner(a, b));
		for (int i = 0; i < 30; i++) {
			SocialLogic.court(a, 0.4f, 1f);
			SocialLogic.court(b, 0.4f, 1f);
			a.addTrust(2f);
			b.addTrust(2f);
		}
		assertTrue(SocialLogic.readyToPartner(a, b));
		b.affinity = 10;
		assertFalse(SocialLogic.readyToPartner(a, b), "it has to be mutual");
		Relationship family = new Relationship();
		family.affinity = 90;
		family.trust = 90;
		family.tags.add(RelationTag.SIBLING);
		assertFalse(SocialLogic.readyToPartner(family, a));
		Relationship bad = new Relationship();
		SocialLogic.court(bad, -0.8f, 5f);
		assertEquals(0f, bad.affinity, 1e-6, "no spark with bad chemistry");
	}

	@Test
	void giftsSuitTheReceiver() {
		assertEquals(0f, GiftLogic.affinity(GiftLogic.Kind.OTHER, 0, Set.of(), false));
		assertTrue(GiftLogic.affinity(GiftLogic.Kind.FLOWER, 0, Set.of(Trait.ROMANTIC), false) > GiftLogic.affinity(GiftLogic.Kind.FLOWER, 0, Set.of(), false));
		assertTrue(GiftLogic.affinity(GiftLogic.Kind.VALUABLE, 0, Set.of(Trait.GREEDY), false) > GiftLogic.affinity(GiftLogic.Kind.VALUABLE, 0, Set.of(), false));
		assertTrue(GiftLogic.affinity(GiftLogic.Kind.FOOD, 8, Set.of(), false) > GiftLogic.affinity(GiftLogic.Kind.FOOD, 1, Set.of(), false));
		float first = GiftLogic.affinity(GiftLogic.Kind.FOOD, 5, Set.of(), false);
		assertEquals(first * GiftLogic.REPEAT_FACTOR, GiftLogic.affinity(GiftLogic.Kind.FOOD, 5, Set.of(), true), 1e-6);
	}

	@Test
	void wrongdoersAreNeverForgottenByTrimming() {
		Relationship r = new Relationship();
		r.tags.add(RelationTag.WRONGED_BY);
		assertTrue(r.isPermanent());
		assertFalse(r.isFamily());
		Relationship back = Relationship.fromNbt(r.toNbt());
		assertTrue(back.tags.contains(RelationTag.WRONGED_BY));
		r.lastGiftDay = 12;
		assertEquals(12, Relationship.fromNbt(r.toNbt()).lastGiftDay);
	}
}
