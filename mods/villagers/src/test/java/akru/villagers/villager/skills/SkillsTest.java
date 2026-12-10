package akru.villagers.villager.skills;

import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SkillsTest {
	@Test
	void practiceHasDiminishingReturns() {
		Skills s = new Skills();
		float first = s.practice(Skill.FARMING, 10, 1f);
		s.set(Skill.FARMING, 90);
		float late = s.practice(Skill.FARMING, 10, 1f);
		assertTrue(first > 0 && late > 0 && late < first / 3);
		s.practice(Skill.FARMING, 1_000_000, 1f);
		assertTrue(s.get(Skill.FARMING) <= 100);
	}

	@Test
	void unusedSkillsFadeButNotBelowFloor() {
		Skills s = new Skills();
		s.set(Skill.SMITHING, 80);
		s.decay(100, Set.of());
		assertEquals(80 * Skills.FLOOR_FRACTION, s.get(Skill.SMITHING), 0.01);
		s.set(Skill.FARMING, 50);
		s.decay(4, Set.of(Skill.FARMING));
		assertEquals(50, s.get(Skill.FARMING), 0.01);
	}

	@Test
	void learningSpeed() {
		Personality p = new Personality();
		float base = Skills.learningMultiplier(Skill.FARMING, LifeStage.ADULT, Set.of(), p, false);
		assertTrue(Skills.learningMultiplier(Skill.FARMING, LifeStage.ADULT, Set.of(Trait.GREEN_THUMB), p, false) > base);
		assertTrue(Skills.learningMultiplier(Skill.FARMING, LifeStage.TEENAGER, Set.of(), p, false) > base);
		assertTrue(Skills.learningMultiplier(Skill.FARMING, LifeStage.ADULT, Set.of(), p, true) > base);
		assertTrue(Skills.learningMultiplier(Skill.FARMING, LifeStage.ELDER, Set.of(), p, false) < base);
	}

	@Test
	void ranks() {
		assertEquals(JobRank.NONE, JobRank.of(false, 99));
		assertEquals(JobRank.APPRENTICE, JobRank.of(true, 10));
		assertEquals(JobRank.JOURNEYMAN, JobRank.of(true, 40));
		assertEquals(JobRank.MASTER, JobRank.of(true, 70));
	}

	@Test
	void olderVillagersStartMoreSkilled() {
		Random r = new Random(1);
		double young = 0;
		double old = 0;
		for (int i = 0; i < 200; i++) {
			young += Skills.initial(Skill.SMITHING, LifeStage.TEENAGER, 1, r).get(Skill.SMITHING);
			old += Skills.initial(Skill.SMITHING, LifeStage.ELDER, 5, r).get(Skill.SMITHING);
		}
		assertTrue(old > young * 2);
	}

	@Test
	void roundTrip() {
		Skills s = new Skills();
		s.set(Skill.HEALING, 42);
		Skills q = Skills.fromNbt(s.toNbt());
		assertEquals(42, q.get(Skill.HEALING), 1e-6);
	}

	@Test
	void mentorIsTheBestMasterOfTheSameSkill() {
		UUID self = UUID.randomUUID();
		UUID okMaster = UUID.randomUUID();
		UUID bestMaster = UUID.randomUUID();
		List<Apprenticeship.Candidate> c = List.of(
				new Apprenticeship.Candidate(self, Skill.FARMING, 90, true),
				new Apprenticeship.Candidate(okMaster, Skill.FARMING, 70, true),
				new Apprenticeship.Candidate(bestMaster, Skill.FARMING, 85, true),
				new Apprenticeship.Candidate(UUID.randomUUID(), Skill.SMITHING, 99, true),
				new Apprenticeship.Candidate(UUID.randomUUID(), Skill.FARMING, 40, true));
		assertEquals(bestMaster, Apprenticeship.findMentor(self, Skill.FARMING, c));
		assertNull(Apprenticeship.findMentor(self, Skill.HEALING, c));
		assertTrue(Apprenticeship.wantsMentor(JobRank.APPRENTICE));
		assertFalse(Apprenticeship.wantsMentor(JobRank.MASTER));
	}
}
