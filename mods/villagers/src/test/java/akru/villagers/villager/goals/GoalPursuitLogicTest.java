package akru.villagers.villager.goals;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.Skill;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GoalPursuitLogicTest {
	private static final CalendarInstant NOW = new CalendarInstant(10, 5, 30);

	private static GoalProgressInputs inputs(float skill, int places) {
		return new GoalProgressInputs(skill, 0, false, 0, places, 0, 40, 50, 50, 0);
	}

	@Test
	void justiceIsNeverAChosenLifeGoal() {
		for (int seed = 0; seed < 300; seed++) {
			Goals g = Goals.choose(Set.of(Trait.GRUDGE_HOLDER), new Personality(), new Random(seed));
			assertFalse(g.active().contains(LifeGoal.SEEK_JUSTICE));
		}
	}

	@Test
	void focusIsTheGoalFurthestFromDone() {
		Goals g = new Goals();
		g.active().add(LifeGoal.MASTER_CRAFT);
		g.active().add(LifeGoal.EXPLORE);
		// craft nearly mastered, nothing explored yet
		assertEquals(LifeGoal.EXPLORE, GoalPlanner.focus(g, inputs(60, 0), Set.of(), new Personality()));
		// the other way round
		assertEquals(LifeGoal.MASTER_CRAFT, GoalPlanner.focus(g, inputs(0, 38), Set.of(), new Personality()));
		assertNull(GoalPlanner.focus(new Goals(), inputs(0, 0), Set.of(), new Personality()));
	}

	@Test
	void aGrievanceComesFirstUnlessForgiving() {
		Goals g = new Goals();
		g.active().add(LifeGoal.EXPLORE);
		g.seekJustice(new Goals.Justice("mob:minecraft:zombie", "zombies", "Alva", 0));
		Personality curious = new Personality().set(akru.villagers.villager.personality.Axis.CURIOSITY, 1f);
		assertEquals(LifeGoal.SEEK_JUSTICE, GoalPlanner.focus(g, inputs(0, 0), Set.of(), curious));
		assertEquals(LifeGoal.EXPLORE, GoalPlanner.focus(g, inputs(0, 0), Set.of(Trait.FORGIVING), curious));
	}

	@Test
	void grudgesMakeJusticeUrgentForgivenessLess() {
		float grudge = GoalPlanner.urgency(LifeGoal.SEEK_JUSTICE, 0, Set.of(Trait.GRUDGE_HOLDER), new Personality());
		float plain = GoalPlanner.urgency(LifeGoal.SEEK_JUSTICE, 0, Set.of(), new Personality());
		float forgiving = GoalPlanner.urgency(LifeGoal.SEEK_JUSTICE, 0, Set.of(Trait.FORGIVING), new Personality());
		assertTrue(grudge >= plain && plain > forgiving);
	}

	@Test
	void everyGoalHasAnAction() {
		for (LifeGoal g : LifeGoal.values()) {
			assertNotNull(GoalAction.forGoal(g, true, false));
		}
		assertEquals(GoalAction.PRACTISE_CRAFT, GoalAction.forGoal(LifeGoal.MASTER_CRAFT, true, false));
		assertEquals(GoalAction.AVOID_WRONGDOER, GoalAction.forGoal(LifeGoal.SEEK_JUSTICE, true, true));
		assertEquals(GoalAction.KEEP_WATCH, GoalAction.forGoal(LifeGoal.SEEK_JUSTICE, true, false));
	}

	@Test
	void bonusProgressFromHelpCounts() {
		Goals g = new Goals();
		g.active().add(LifeGoal.EXPLORE);
		assertEquals(0f, g.progress(LifeGoal.EXPLORE, inputs(0, 0)), 1e-6);
		g.addBonus(LifeGoal.EXPLORE, 0.3f);
		assertEquals(0.3f, g.progress(LifeGoal.EXPLORE, inputs(0, 0)), 1e-6);
		assertEquals(1f, g.progress(LifeGoal.EXPLORE, inputs(0, 40)), 1e-6);
	}

	@Test
	void justiceAgainstAPlayerFollowsFeelingsAgainstMonstersCountsKills() {
		UUID player = UUID.randomUUID();
		Goals.Justice j = new Goals.Justice("player:" + player, "Steve", "Alva", 0);
		assertTrue(j.againstPlayer());
		assertEquals(player, j.playerId());
		assertEquals(0f, j.progress(-40, false), 1e-6);
		assertEquals(1f, j.progress(20, false), 1e-6);
		assertTrue(j.progress(20, true) < 1f, "grudge-holders need more");

		Goals.Justice m = new Goals.Justice("mob:minecraft:zombie", "zombies", "Alva", 0);
		assertEquals("minecraft:zombie", m.mobType());
		for (int i = 0; i < Goals.Justice.KILLS_NEEDED; i++) {
			m = m.withKill();
		}
		assertEquals(1f, m.progress(0, false), 1e-6);
	}

	@Test
	void seekingJusticeAddsTheGoalOnce() {
		Goals g = new Goals();
		Goals.Justice j = new Goals.Justice("mob:minecraft:zombie", "zombies", "Alva", 0);
		assertTrue(g.seekJustice(j));
		assertFalse(g.seekJustice(j));
		assertEquals(1, g.active().stream().filter(x -> x == LifeGoal.SEEK_JUSTICE).count());
		assertTrue(g.describe(LifeGoal.SEEK_JUSTICE).contains("Alva"));
		assertTrue(g.achieve(LifeGoal.SEEK_JUSTICE));
		assertTrue(g.seekJustice(new Goals.Justice("player:" + UUID.randomUUID(), "Steve", "Bram", 0)), "a new wrong starts it again");
	}

	@Test
	void requestsForEveryGoal() {
		Random r = new Random(1);
		for (LifeGoal g : LifeGoal.values()) {
			Goals.Justice j = g == LifeGoal.SEEK_JUSTICE ? new Goals.Justice("mob:minecraft:zombie", "zombies", "Alva", 0) : null;
			Request req = RequestPlanner.create(g, Skill.SMITHING, false, j, NOW, r);
			assertNotNull(req, g.name());
			assertTrue(req.count > 0 && !req.reason.isBlank());
			assertTrue(req.rewardEmeralds >= 1 && req.rewardEmeralds <= 8);
			assertNull(req.onlyFrom);
		}
		assertEquals("minecraft:iron_ingot", RequestPlanner.create(LifeGoal.MASTER_CRAFT, Skill.SMITHING, false, null, NOW, r).itemId);
		assertNull(RequestPlanner.create(LifeGoal.MASTER_CRAFT, null, false, null, NOW, r), "no craft, no craft request");
	}

	@Test
	void anApologyCanOnlyComeFromTheWrongdoer() {
		UUID player = UUID.randomUUID();
		Request req = RequestPlanner.create(LifeGoal.SEEK_JUSTICE, null, false, new Goals.Justice("player:" + player, "Steve", "Alva", 0), NOW, new Random(2));
		assertEquals(player, req.onlyFrom);
		assertEquals(0, req.rewardEmeralds);
	}

	@Test
	void deliveringAndExpiring() {
		Request req = new Request(LifeGoal.MASTER_CRAFT, "minecraft:iron_ingot", 10, "to finish my forge", 4, NOW, null);
		assertEquals(6, req.deliver(6));
		assertFalse(req.isComplete());
		assertEquals(4, req.deliver(64), "only takes what's still needed");
		assertTrue(req.isComplete());
		assertFalse(req.isExpired(NOW.plusSeasons(0.5)));
		assertTrue(req.isExpired(NOW.plusSeasons(1.0)));
		Request back = Request.fromNbt(req.toNbt());
		assertEquals(10, back.delivered);
		assertEquals(req.itemId, back.itemId);
		assertEquals(NOW, back.created);
	}

	@Test
	void goalsRoundTripWithJusticeRequestAndBonus() {
		Goals g = new Goals();
		g.active().add(LifeGoal.EXPLORE);
		g.addBonus(LifeGoal.EXPLORE, 0.25f);
		g.seekJustice(new Goals.Justice("mob:minecraft:zombie", "zombies", "Alva", 2));
		g.request = new Request(LifeGoal.EXPLORE, "minecraft:map", 1, "to explore", 2, NOW, null);
		g.nextRequestAfter = NOW.plusSeasons(0.2);
		Goals q = Goals.fromNbt(g.toNbt());
		assertEquals(g.active(), q.active());
		assertEquals(g.justice, q.justice);
		assertEquals("minecraft:map", q.request.itemId);
		assertEquals(g.nextRequestAfter, q.nextRequestAfter);
		assertEquals(0.25f, q.progress(LifeGoal.EXPLORE, inputs(0, 0)), 1e-6);
	}
}
