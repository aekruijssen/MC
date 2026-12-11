package akru.villagers.world;

import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class DiplomacyAndTradeTest {
	static final Map<CultureValue, Float> TRADERS = Map.of(CultureValue.WEALTH, 0.85f, CultureValue.COMMUNITY, 0.7f, CultureValue.MARTIAL, 0.2f);
	static final Map<CultureValue, Float> WARRIORS = Map.of(CultureValue.MARTIAL, 0.9f, CultureValue.HONOUR, 0.85f, CultureValue.WEALTH, 0.15f,
			CultureValue.COMMUNITY, 0.2f, CultureValue.FREEDOM, 0.1f);

	/** Two flat-land neighbours. */
	static WorldState pair() {
		WorldState w = new WorldState();
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(2, 300, 0, false));
		return w;
	}

	@Test
	void alikeVillagesThinkBetterOfEachOther() {
		Random r = new Random(3);
		Site a = WorldFixtures.site(1, "A", "plains", "the Old Way", TRADERS, r);
		Site b = WorldFixtures.site(2, "B", "plains", "the Old Way", TRADERS, r);
		Site c = WorldFixtures.site(3, "C", "taiga", "the Ember Rite", WARRIORS, r);
		assertTrue(Site.similarity(a, b) > 0.8, "similarity " + Site.similarity(a, b));
		assertTrue(Site.similarity(a, c) < 0, "similarity " + Site.similarity(a, c));
		Relation fresh = new Relation();
		assertTrue(WorldSim.baseline(a, b, fresh) > 40);
		assertTrue(WorldSim.baseline(a, c, fresh) < 0);
	}

	@Test
	void memoriesColourOpinionAndFade() {
		Random r = new Random(3);
		Site a = WorldFixtures.site(1, "A", "plains", "the Old Way", TRADERS, r);
		Site b = WorldFixtures.site(2, "B", "plains", "the Old Way", TRADERS, r);
		Relation rel = new Relation();
		float before = WorldSim.baseline(a, b, rel);
		rel.remember("1Sp1", "B's people stole our sheep", -0.8f);
		float after = WorldSim.baseline(a, b, rel);
		assertEquals(before - 20, after, 0.01);
		for (int i = 0; i < 20; i++) {
			rel.fade(0.85f);
		}
		assertEquals(before, WorldSim.baseline(a, b, rel), 1.0);
		assertEquals(1, rel.memories.size(), "the memory stays, only its weight fades");
	}

	@Test
	void friendlyNeighboursWithSomethingToTradeMakeATradeAgreement() {
		WorldState w = pair();
		Random r = new Random(5);
		Site a = WorldFixtures.site(1, "Ashford", "plains", "the Old Way", TRADERS, r);
		Site b = WorldFixtures.site(2, "Brookhollow", "plains", "the Old Way", TRADERS, r);
		a.economy = WorldFixtures.economy(Good.GRAIN, Good.ORE);
		b.economy = WorldFixtures.economy(Good.ORE, Good.GRAIN);
		Map<Integer, Site> sites = Map.of(1, a, 2, b);
		Relation rel = w.relationOrNew(1, 2, "d0");
		for (int d = 1; d <= 400 && !rel.has(Relation.Treaty.TRADE); d++) {
			WorldSim.day(w, sites, "d" + d, d, r);
		}
		assertTrue(rel.has(Relation.Treaty.TRADE), "opinion " + rel.opinion + " trust " + rel.trust);
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("agreed to trade (overland)")));
	}

	@Test
	void hostileNeighboursGrowTense() {
		WorldState w = pair();
		Random r = new Random(5);
		Site a = WorldFixtures.site(1, "Ashford", "plains", "the Old Way", TRADERS, r);
		Site b = WorldFixtures.site(2, "Grimhold", "taiga", "the Ember Rite", WARRIORS, r);
		b.temper = 0.9f;
		a.customs.outsiders = 0.1f;
		b.customs.outsiders = 0.1f;
		Map<Integer, Site> sites = Map.of(1, a, 2, b);
		for (int d = 1; d <= 700; d++) {
			WorldSim.day(w, sites, "d" + d, d, r);
		}
		Relation rel = w.relation(1, 2);
		assertTrue(rel.opinion < -20, "opinion " + rel.opinion);
		assertNotEquals(Relation.Status.PEACE, rel.status);
		assertFalse(rel.has(Relation.Treaty.ALLIANCE));
	}

	@Test
	void goodsFlowFromPlentyToNeedAndMoneyFlowsBack() {
		Economy from = WorldFixtures.economy(Good.GRAIN, Good.ORE);
		Economy to = WorldFixtures.economy(Good.ORE, Good.GRAIN);
		double grainBefore = to.stock(Good.GRAIN);
		double moneyBefore = from.treasury + to.treasury;
		double worth = WorldSim.flow(from, to, 20);
		assertTrue(worth > 0);
		assertTrue(to.stock(Good.GRAIN) > grainBefore);
		assertTrue(from.treasury > 200);
		assertEquals(moneyBefore, from.treasury + to.treasury, 1e-9, "no money made or lost");
		to.treasury = 0;
		assertEquals(0, WorldSim.flow(from, to, 20), 1e-9, "no money, no goods");
	}

	@Test
	void complementaryEconomiesAreWorthTradingWith() {
		Site a = new Site(1, "A");
		Site b = new Site(2, "B");
		a.economy = WorldFixtures.economy(Good.GRAIN, Good.ORE);
		b.economy = WorldFixtures.economy(Good.ORE, Good.GRAIN);
		assertEquals(2, WorldSim.complementarity(a, b));
		b.economy = WorldFixtures.economy(Good.GRAIN, Good.ORE);
		assertEquals(0, WorldSim.complementarity(a, b));
	}

	@Test
	void wordSpreadsThroughNeighboursAndTravellers() {
		WorldState w = new WorldState();
		for (int i = 1; i <= 3; i++) {
			WorldFixtures.add(w, WorldFixtures.FLAT, WorldFixtures.node(i, i * 350, 0, false));
		}
		assertTrue(w.known(1, 2) && w.known(2, 3));
		assertFalse(w.known(1, 3));
		Map<Integer, Site> sites = new HashMap<>();
		for (int i = 1; i <= 3; i++) {
			sites.put(i, new Site(i, "V" + i));
		}
		Random r = new Random(9);
		for (int week = 1; week <= 200 && !w.known(1, 3); week++) {
			WorldSim.discover(w, sites, "w" + week, r);
		}
		assertTrue(w.known(1, 3));
		assertTrue(w.edge(1, 3).how.startsWith("through V2"));

		WorldState w2 = new WorldState();
		WorldFixtures.add(w2, WorldFixtures.FLAT, WorldFixtures.node(1, 0, 0, false));
		WorldFixtures.add(w2, WorldFixtures.FLAT, WorldFixtures.node(2, 1500, 0, false));
		assertFalse(w2.known(1, 2));
		assertTrue(WorldSim.travelled(w2, sites, 1, 2, "1Sp3"));
		assertTrue(w2.known(1, 2));
		assertEquals("a traveller", w2.edge(1, 2).how);
		assertFalse(WorldSim.travelled(w2, sites, 1, 2, "1Sp4"), "only news once");
	}

	@Test
	void contactBlendsCulturesAndIsolationLetsThemDrift() {
		Random r = new Random(11);
		WorldState w = pair();
		Site a = WorldFixtures.site(1, "A", "plains", "x", TRADERS, r);
		Site b = WorldFixtures.site(2, "B", "plains", "x", WARRIORS, r);
		Relation rel = w.relationOrNew(1, 2, "d0");
		rel.treaties.add(Relation.Treaty.TRADE);
		float gap = Math.abs(a.value(CultureValue.MARTIAL) - b.value(CultureValue.MARTIAL));
		for (int s = 0; s < 40; s++) {
			rel.tradedThisSeason = WorldSim.FULL_CONTACT_TRADE;
			WorldSim.culture(w, Map.of(1, a, 2, b), r);
		}
		float after = Math.abs(a.value(CultureValue.MARTIAL) - b.value(CultureValue.MARTIAL));
		assertTrue(after < gap * 0.6, "trading partners grow alike: gap " + gap + " -> " + after);

		Site c = WorldFixtures.site(3, "C", "plains", "x", TRADERS, r);
		Site d = WorldFixtures.site(4, "D", "plains", "x", TRADERS, r);
		WorldState apart = new WorldState();
		float startGap = 0;
		for (CultureValue v : CultureValue.values()) {
			startGap += Math.abs(c.value(v) - d.value(v));
		}
		for (int s = 0; s < 200; s++) {
			WorldSim.culture(apart, Map.of(3, c, 4, d), r);
		}
		float endGap = 0;
		for (CultureValue v : CultureValue.values()) {
			endGap += Math.abs(c.value(v) - d.value(v));
		}
		assertTrue(endGap > startGap * 2, "strangers drift apart: " + startGap + " -> " + endGap);
	}

	@Test
	void theWorldSavesAndLoads() {
		WorldState w = pair();
		Relation rel = w.relationOrNew(1, 2, "1Sp1");
		rel.treaties.add(Relation.Treaty.ALLIANCE);
		rel.remember("1Sp2", "Allies", 0.4f);
		w.addChronicle("1Sp2  Something happened.");
		Regions.update(w, Map.of(1, new Site(1, "Ashford"), 2, new Site(2, "Brook")), "1Sp1");
		News.post(w, 1, "Hello", "1Sp2", 3);
		WorldState back = WorldState.fromJson(w.toJson());
		assertEquals(w.toJson(), back.toJson());
		assertTrue(back.relation(2, 1).has(Relation.Treaty.ALLIANCE));
		assertEquals("overland", back.edge(1, 2).route);
		assertEquals(1, back.regions.size());

		WorldState odd = WorldState.fromJson("{\"relations\":[{\"a\":1,\"b\":2,\"status\":\"SOMETHING_NEW\",\"treaties\":[\"TRADE\",\"FUTURE\"]}]}");
		assertEquals(Relation.Status.PEACE, odd.relations.get(0).status, "unknown values fall back");
		assertEquals(1, odd.relations.get(0).treaties.size());
		assertNotNull(odd.nodes);
		assertNotNull(odd.eventsSeen);

		w.remove(2);
		assertNull(w.edge(1, 2));
		assertNull(w.relation(1, 2));
		assertTrue(w.regionsStale);
	}
}
