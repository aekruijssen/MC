package akru.villagers.world;

import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ConflictTest {
	static final Map<CultureValue, Float> WARLIKE = Map.of(CultureValue.MARTIAL, 0.95f, CultureValue.HONOUR, 0.1f, CultureValue.FREEDOM, 0.9f,
			CultureValue.COMMUNITY, 0.1f, CultureValue.WEALTH, 0.2f);
	static final Map<CultureValue, Float> GENTLE = Map.of(CultureValue.COMMUNITY, 0.9f, CultureValue.WEALTH, 0.8f, CultureValue.MARTIAL, 0.1f,
			CultureValue.TRADITION, 0.8f, CultureValue.FREEDOM, 0.2f);

	/** A bold warlike village and a gentle one that loathe each other, 300 blocks apart. */
	static Fixture enemies(long seed) {
		Fixture f = new Fixture();
		Random r = new Random(seed);
		WorldFixtures.add(f.w, WorldFixtures.FLAT, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(f.w, WorldFixtures.FLAT, WorldFixtures.node(2, 300, 0, false));
		f.raider = WorldFixtures.site(1, "Grimhold", "taiga", "the Ember Rite", WARLIKE, r);
		f.victim = WorldFixtures.site(2, "Meadowby", "plains", "the Old Way", GENTLE, r);
		f.raider.boldness = 0.8f;
		f.raider.temper = 0.8f;
		f.raider.warmth = -0.6f;
		f.raider.militia = 6;
		f.raider.population = 30;
		f.raider.customs.outsiders = 0;
		f.victim.customs.outsiders = 0.1f;
		for (Site s : List.of(f.raider, f.victim)) {
			f.sites.put(s.id, s);
			f.lines.put(s.id, new ArrayList<>());
			List<String> lines = f.lines.get(s.id);
			s.chronicle = lines::add;
		}
		Relation rel = f.w.relationOrNew(1, 2, "d0");
		rel.opinion = -80;
		rel.status = Relation.Status.TENSION;
		return f;
	}

	static final class Fixture {
		WorldState w = new WorldState();
		Map<Integer, Site> sites = new HashMap<>();
		Map<Integer, List<String>> lines = new HashMap<>();
		Site raider;
		Site victim;
		List<Conflict.Raid> raids = new ArrayList<>();
		List<String> wars = new ArrayList<>();
		List<String> peaces = new ArrayList<>();
		final WorldEvents events = new WorldEvents() {
			@Override
			public void raid(Site a, Site d, Conflict.Raid raid, String today) {
				raids.add(raid);
			}

			@Override
			public void war(Site a, Site d, String cause, String today) {
				wars.add(a.name + ">" + d.name + ":" + cause);
			}

			@Override
			public void peace(Site a, Site b, String terms, String today) {
				peaces.add(terms);
			}
		};
		boolean everFought;
		boolean everAtWar;

		Relation rel() {
			return w.relation(1, 2);
		}

		void run(int days, Conflict.Intensity in, long seed) {
			Random r = new Random(seed);
			for (int d = 1; d <= days; d++) {
				WorldSim.day(w, sites, "d" + d, d, r, in, events);
				everFought |= rel().fighting();
				everAtWar |= rel().status == Relation.Status.WAR;
			}
		}
	}

	@Test
	void peacefulVillagesNeverFight() {
		Fixture f = enemies(1);
		f.run(3000, Conflict.Intensity.PEACEFUL, 1);
		assertFalse(f.everFought);
		assertTrue(f.raids.isEmpty());

		Fixture g = enemies(1);
		g.rel().status = Relation.Status.WAR;
		g.rel().war = new Relation.War();
		g.run(7, Conflict.Intensity.PEACEFUL, 1);
		assertFalse(g.rel().fighting(), "a war going on when the setting changed stops");
	}

	@Test
	void bitterNeighboursRaidButSkirmishesNeverBecomeWar() {
		Fixture f = enemies(2);
		f.run(3000, Conflict.Intensity.SKIRMISHES, 2);
		assertTrue(f.everFought, "they raid");
		assertFalse(f.raids.isEmpty());
		assertFalse(f.everAtWar, "but never go to war");
		assertTrue(f.lines.get(2).stream().anyMatch(l -> l.contains("Grimhold")), "the victims' chronicle tells of it");
	}

	@Test
	void raidingTurnsToWarAndWarsEnd() {
		Fixture f = enemies(3);
		f.run(6000, Conflict.Intensity.CONQUEST, 3);
		assertTrue(f.everAtWar, "a war");
		assertFalse(f.wars.isEmpty());
		assertFalse(f.peaces.isEmpty(), "that ended");
		assertTrue(f.w.chronicle.stream().anyMatch(l -> l.contains("made war on")));
		assertEquals(f.raider.population, 30, "nobody dies short of total war");
	}

	@Test
	void noFightingDuringATruce() {
		Fixture f = enemies(4);
		f.rel().truceUntil = 10_000;
		f.run(3000, Conflict.Intensity.TOTAL, 4);
		assertFalse(f.everFought);
	}

	@Test
	void anOathOfPeaceHoldsBackAnHonourableVillage() {
		int brokenByHonourable = 0;
		int brokenByFaithless = 0;
		for (int seed = 0; seed < 10; seed++) {
			for (float honour : new float[]{0.95f, 0.05f}) {
				Fixture f = enemies(seed);
				f.raider.customs.setValue(CultureValue.HONOUR, honour);
				f.rel().treaties.add(Relation.Treaty.NON_AGGRESSION);
				f.run(1500, Conflict.Intensity.CONQUEST, seed);
				if (f.everFought) {
					if (honour > 0.5f) {
						brokenByHonourable++;
					} else {
						brokenByFaithless++;
					}
				}
			}
		}
		assertTrue(brokenByFaithless > brokenByHonourable, brokenByFaithless + " vs " + brokenByHonourable);
	}

	@Test
	void theStrongerSideUsuallyWinsAndPlunderMovesGoodsNotMakesThem() {
		Fixture f = enemies(5);
		f.victim.population = 6;
		f.victim.militia = 0;
		f.victim.economy = WorldFixtures.economy(Good.GRAIN, Good.ORE);
		Random r = new Random(5);
		int wins = 0;
		for (int i = 0; i < 100; i++) {
			double before = f.raider.economy.stock(Good.GRAIN) + f.victim.economy.stock(Good.GRAIN);
			double coins = f.raider.economy.treasury + f.victim.economy.treasury;
			Conflict.Raid raid = Conflict.fight(f.w, f.sites, f.raider, f.victim, false, r, Conflict.Intensity.CONQUEST);
			wins += raid.won() ? 1 : 0;
			assertEquals(before, f.raider.economy.stock(Good.GRAIN) + f.victim.economy.stock(Good.GRAIN), 1e-6);
			assertEquals(coins, f.raider.economy.treasury + f.victim.economy.treasury, 1e-6);
			assertTrue(raid.won() == raid.plunder() > 0 || raid.plunder() == 0);
		}
		assertTrue(wins > 80, "wins " + wins);
		assertEquals(6, f.victim.population, "wounded, not killed, short of total war");
		Conflict.fight(f.w, f.sites, f.raider, f.victim, false, r, Conflict.Intensity.TOTAL);
		assertTrue(f.victim.population < 6 || f.raider.population < 30, "total war kills");
	}

	@Test
	void alliesStrengthenASideAndResentTheAttacker() {
		Fixture f = enemies(6);
		WorldFixtures.add(f.w, WorldFixtures.FLAT, WorldFixtures.node(3, 300, 300, false));
		Site friend = WorldFixtures.site(3, "Friendholm", "plains", "the Old Way", GENTLE, new Random(6));
		friend.population = 40;
		f.sites.put(3, friend);
		Relation alliance = f.w.relationOrNew(2, 3, "d0");
		alliance.treaties.add(Relation.Treaty.ALLIANCE);
		Relation toRaider = f.w.relationOrNew(1, 3, "d0");
		double alone = f.victim.strength();
		assertEquals(alone + friend.strength() * Conflict.ALLY_SHARE, Conflict.side(f.w, f.sites, f.victim, f.raider), 1e-9);
		float before = toRaider.opinion;
		Conflict.declare(f.w, f.sites, f.rel(), f.raider, f.victim, "spite", "d1", 1, f.events);
		assertTrue(toRaider.opinion < before);
		assertEquals(Relation.Status.WAR, f.rel().status);
		assertEquals(List.of("Grimhold>Meadowby:spite"), f.wars);
	}

	@Test
	void vassalsPayTributeAndMayRebel() {
		Fixture f = enemies(7);
		Relation rel = f.rel();
		rel.overlord = 1;
		rel.status = Relation.Status.TENSION;
		f.victim.economy.treasury = 100;
		WorldSim.tribute(f.w, f.sites, "d30");
		assertEquals(90, f.victim.economy.treasury, 1e-6);
		assertEquals(2, rel.vassal());
		// the vassal grows strong and bold
		f.victim.population = 80;
		f.victim.militia = 20;
		f.victim.boldness = 0.9f;
		f.raider.boldness = -0.9f;
		f.raider.customs.setValue(CultureValue.MARTIAL, 0);
		f.run(4000, Conflict.Intensity.CONQUEST, 7);
		assertTrue(f.wars.stream().anyMatch(s -> s.startsWith("Meadowby>Grimhold:rebellion")), f.wars.toString());
		assertTrue(f.w.chronicle.stream().anyMatch(l -> l.contains("won its freedom")) || rel.overlord != null,
				"a rebellion either wins freedom or is put down");
	}

	@Test
	void intensityReadsFromConfigText() {
		assertEquals(Conflict.Intensity.TOTAL, Conflict.Intensity.parse(" total "));
		assertEquals(Conflict.Intensity.CONQUEST, Conflict.Intensity.parse("nonsense"));
		assertEquals(Conflict.Intensity.CONQUEST, Conflict.Intensity.parse(null));
		assertTrue(Conflict.Intensity.TOTAL.atLeast(Conflict.Intensity.SKIRMISHES));
		assertFalse(Conflict.Intensity.PEACEFUL.atLeast(Conflict.Intensity.SKIRMISHES));
	}

	@Test
	void warsSaveAndLoad() {
		Fixture f = enemies(8);
		Conflict.declare(f.w, f.sites, f.rel(), f.raider, f.victim, "spite", "d1", 1, f.events);
		f.rel().overlord = 1;
		WorldState back = WorldState.fromJson(f.w.toJson());
		Relation r = back.relation(1, 2);
		assertEquals(Relation.Status.WAR, r.status);
		assertEquals(1, r.war.attacker);
		assertEquals("spite", r.war.cause);
		assertEquals(1, r.overlord);
	}
}
