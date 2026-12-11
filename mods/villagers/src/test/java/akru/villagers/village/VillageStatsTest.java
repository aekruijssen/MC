package akru.villagers.village;

import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.Tie;
import akru.villagers.villager.needs.Need;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VillageStatsTest {
	static VillageStats.Member member(float mood, float needs, int liked) {
		float[] n = new float[Need.values().length];
		Arrays.fill(n, needs);
		return new VillageStats.Member(mood, n, 50, 40, true, true, false, liked, 0.3f);
	}

	static float stat(List<VillageStats.Stat> stats, String name) {
		return stats.stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow().value();
	}

	static VillageStats.Stat get(List<VillageStats.Stat> stats, String name) {
		return stats.stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
	}

	@Test
	void anAverageCanHideAMiserableFew() {
		List<VillageStats.Member> m = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			m.add(member(80, 70, 3));
		}
		m.add(member(10, 20, 0));
		m.add(member(12, 20, 0));
		var stats = VillageStats.compute(new VillageStats.Inputs(m, null, 0, 5, false));
		VillageStats.Stat happiness = get(stats, "Happiness");
		assertTrue(happiness.value() > 60, "the average looks fine");
		assertEquals(2, happiness.spread().low(), "but two are struggling");
		assertEquals(10, happiness.spread().min(), 1);
	}

	@Test
	void guardsMakeAVillageSaferAndDeathsLessSo() {
		List<VillageStats.Member> m = List.of(member(60, 50, 1), member(60, 50, 1), member(60, 50, 1));
		float base = stat(VillageStats.compute(new VillageStats.Inputs(m, new Society(), 0, 5, false)), "Safety");
		Society guarded = new Society();
		Organization militia = new Organization();
		militia.kind = Organization.Kind.MILITIA;
		militia.members.addAll(List.of(new Ref("a", "A"), new Ref("b", "B")));
		guarded.organizations.add(militia);
		assertTrue(stat(VillageStats.compute(new VillageStats.Inputs(m, guarded, 0, 5, true)), "Safety") > base);
		assertTrue(stat(VillageStats.compute(new VillageStats.Inputs(m, new Society(), 2, 5, false)), "Safety") < base);
	}

	@Test
	void feudsWeakenCohesion() {
		List<VillageStats.Member> m = List.of(member(60, 50, 2), member(60, 50, 2), member(60, 50, 2));
		Society calm = new Society();
		Society feuding = new Society();
		Tie t = new Tie();
		t.kind = Tie.Kind.FEUD;
		feuding.ties.add(t);
		assertTrue(stat(VillageStats.compute(new VillageStats.Inputs(m, calm, 0, 5, false)), "Cohesion")
				> stat(VillageStats.compute(new VillageStats.Inputs(m, feuding, 0, 5, false)), "Cohesion"));
	}

	@Test
	void statsStayInRangeAndNeedPeople() {
		assertTrue(VillageStats.compute(new VillageStats.Inputs(List.of(), null, 0, 0, false)).isEmpty());
		var stats = VillageStats.compute(new VillageStats.Inputs(List.of(member(100, 100, 50)), new Society(), 0, 500, true));
		for (var s : stats) {
			assertTrue(s.value() >= 0 && s.value() <= 100, s.name());
		}
		assertEquals(8, stats.size(), "all eight stats with a society");
	}

	@Test
	void prosperityReflectsTheStores() {
		List<VillageStats.Member> m = List.of(member(60, 50, 1), member(60, 50, 1), member(60, 50, 1));
		akru.villagers.village.economy.Economy rich = akru.villagers.village.economy.Economy.starting(3, 0.6);
		rich.treasury = 50;
		rich.demand.put(akru.villagers.village.economy.Good.GRAIN, 1.0);
		akru.villagers.village.economy.Economy poor = new akru.villagers.village.economy.Economy();
		poor.demand.put(akru.villagers.village.economy.Good.GRAIN, 1.0);
		poor.met.put(akru.villagers.village.economy.Good.GRAIN, 0.2);
		float r = stat(VillageStats.compute(new VillageStats.Inputs(m, null, 0, 5, false, rich)), "Prosperity");
		float p = stat(VillageStats.compute(new VillageStats.Inputs(m, null, 0, 5, false, poor)), "Prosperity");
		assertTrue(r > p + 20, "full stores and a treasury: " + r + " vs " + p);
		assertTrue(get(VillageStats.compute(new VillageStats.Inputs(m, null, 0, 5, false, poor)), "Prosperity").why().contains("short"));
	}

		@Test
	void legitimacyFollowsTheMood() {
		float l = 50;
		for (int i = 0; i < 200; i++) {
			l = SocietyLife.driftLegitimacy(l, 0.9f, 0f);
		}
		assertTrue(l > 75, "a happy village trusts its leaders: " + l);
		for (int i = 0; i < 200; i++) {
			l = SocietyLife.driftLegitimacy(l, 0f, 0.8f);
		}
		assertTrue(l < 15, "a miserable one doesn't: " + l);
	}
}
