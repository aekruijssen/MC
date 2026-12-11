package akru.villagers.world;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.economy.EconomyDay;
import akru.villagers.village.economy.Good;
import akru.villagers.village.environment.EnvironmentProfile;
import akru.villagers.village.environment.EnvironmentProfileTest;
import akru.villagers.village.society.CultureValue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A hundred years of a made-up world, run headless: a river valley of farmers, a desert of smiths
 * beyond a mountain ridge, and an island of raiders across the sea. The world should look like a
 * history: trade along the river, regions divided by the mountains and the sea, cultures that drift
 * apart when cut off, alliances among friends and feuds with strangers.
 */
class WorldHarnessTest {
	static final int YEARS = 100;
	static final int DAYS = YEARS * 4 * WorldSim.SEASON;

	/** The valley and the desert share an ancestor culture; the islanders don't. */
	static final Map<CultureValue, Float> ANCESTORS = Map.of(CultureValue.COMMUNITY, 0.75f, CultureValue.WEALTH, 0.65f,
			CultureValue.TRADITION, 0.55f, CultureValue.NATURE, 0.6f, CultureValue.MARTIAL, 0.3f);
	static final Map<CultureValue, Float> RAIDERS = Map.of(CultureValue.MARTIAL, 0.9f, CultureValue.FREEDOM, 0.9f,
			CultureValue.COMMUNITY, 0.2f, CultureValue.WEALTH, 0.2f, CultureValue.TRADITION, 0.25f, CultureValue.NATURE, 0.3f);

	static final int[] VALLEY = {1, 2, 3, 4, 5};
	static final int[] DESERT = {6, 7, 8, 9};
	static final int[] ISLAND = {10, 11};
	static final int HARBOUR = 9;
	static final int ISLEBY = 10;

	record Village(Site site, EnvironmentProfile env, List<EconomyDay.Person> people) {
	}

	static WorldState w;
	static Map<Integer, Village> villages;
	static Map<Integer, Site> sites;
	static Map<Integer, List<String>> chronicles;
	static Map<Integer, Map<CultureValue, Float>> start;
	static boolean sawTension;
	static boolean sawSeaTrade;
	static int initiallyKnown;
	static long millis;

	static List<EconomyDay.Person> people(String... professions) {
		List<EconomyDay.Person> out = new ArrayList<>();
		for (String p : professions) {
			out.add(new EconomyDay.Person("minecraft:" + p, 1f, 1f, 40f, 60f, false, false));
		}
		out.add(new EconomyDay.Person("minecraft:none", 0f, 0.6f, 0f, 60f, false, false));
		out.add(new EconomyDay.Person("minecraft:none", 0f, 0.6f, 0f, 60f, false, false));
		return out;
	}

	static void village(int id, String name, int x, int z, boolean coastal, String culture, String faith, Map<CultureValue, Float> values,
			EnvironmentProfile env, List<EconomyDay.Person> people, Random r) {
		Site s = WorldFixtures.site(id, name, culture, faith, values, r);
		s.population = people.size();
		s.boldness = (float) r.nextGaussian() * 0.4f;
		s.warmth = (float) r.nextGaussian() * 0.4f;
		s.temper = (float) r.nextGaussian() * 0.4f;
		List<String> lines = new ArrayList<>();
		chronicles.put(id, lines);
		s.chronicle = lines::add;
		villages.put(id, new Village(s, env, people));
		sites.put(id, s);
		WorldFixtures.add(w, WorldFixtures.MAP, WorldFixtures.node(id, x, z, coastal));
	}

	static String date(int day) {
		int season = day / WorldSim.SEASON;
		return (season / 4 + 1) + Season.values()[season % 4].name().substring(0, 2) + (day % WorldSim.SEASON + 1);
	}

	@BeforeAll
	static void run() {
		long t0 = System.currentTimeMillis();
		Random r = new Random(Long.getLong("villagers.harnessSeed", 1912));
		w = new WorldState();
		villages = new LinkedHashMap<>();
		sites = new LinkedHashMap<>();
		chronicles = new HashMap<>();
		EnvironmentProfile plains = EnvironmentProfileTest.plains();
		EnvironmentProfile desert = EnvironmentProfileTest.desert();
		EnvironmentProfile north = EnvironmentProfileTest.snowyTaiga();
		village(1, "Ashford", 0, 0, false, "plains", "the Old Way", ANCESTORS, plains, people("farmer", "farmer", "farmer", "fisherman", "shepherd", "librarian", "cleric"), r);
		village(2, "Willowmere", 350, 10, false, "plains", "the Old Way", ANCESTORS, plains, people("farmer", "farmer", "fisherman", "shepherd", "cleric", "fletcher"), r);
		village(3, "Brookhollow", 700, -10, false, "plains", "the Old Way", ANCESTORS, plains, people("farmer", "farmer", "farmer", "butcher", "librarian", "cartographer", "fisherman"), r);
		village(4, "Fernhill", 250, 320, false, "plains", "the Old Way", ANCESTORS, plains, people("farmer", "farmer", "shepherd", "leatherworker"), r);
		village(5, "Oakbury", 560, 330, false, "plains", "the Old Way", ANCESTORS, plains, people("farmer", "farmer", "butcher", "cleric"), r);
		village(6, "Duneholm", 1500, 0, false, "desert", "the Bright Path", ANCESTORS, desert, people("mason", "toolsmith", "toolsmith", "weaponsmith", "farmer", "butcher"), r);
		village(7, "Saltreach", 1850, 150, false, "desert", "the Bright Path", ANCESTORS, desert, people("mason", "mason", "armorer", "farmer", "toolsmith"), r);
		village(8, "Redcliff", 1600, -320, false, "desert", "the Bright Path", ANCESTORS, desert, people("toolsmith", "weaponsmith", "farmer", "cleric"), r);
		village(HARBOUR, "Harbour", 2080, 0, true, "desert", "the Bright Path", ANCESTORS, desert, people("fisherman", "fisherman", "farmer", "toolsmith"), r);
		village(ISLEBY, "Isleby", 2850, 0, true, "taiga", "the Ember Rite", RAIDERS, north, people("fisherman", "fisherman", "shepherd", "leatherworker", "butcher"), r);
		village(11, "Frostmere", 3000, 250, false, "taiga", "the Ember Rite", RAIDERS, north, people("fisherman", "shepherd", "weaponsmith", "armorer"), r);
		sites.get(ISLEBY).temper = 0.8f;
		sites.get(ISLEBY).warmth = -0.5f;
		sites.get(ISLEBY).customs.outsiders = 0.1f;
		sites.get(11).customs.outsiders = 0.15f;

		start = new HashMap<>();
		for (Site s : sites.values()) {
			Map<CultureValue, Float> m = new HashMap<>();
			for (CultureValue v : CultureValue.values()) {
				m.put(v, s.value(v));
			}
			start.put(s.id, m);
		}
		initiallyKnown = (int) w.edges.stream().filter(e -> e.known).count();

		for (int day = 1; day <= DAYS; day++) {
			Season season = Season.values()[(day / WorldSim.SEASON) % 4];
			for (Village v : villages.values()) {
				EconomyDay.run(v.site().economy, new EconomyDay.Inputs(v.people(), v.env(), season, 50, 50, 50, 50, false, false, false, false));
			}
			if (day == 40 * 120) {
				// a sailor from Harbour reaches the island and comes home with the tale
				WorldSim.travelled(w, sites, HARBOUR, ISLEBY, date(day));
			}
			if (day % 90 == 0) {
				// something happens somewhere each season, and word gets around
				int from = 1 + r.nextInt(sites.size());
				News.post(w, from, "Something happened in " + sites.get(from).name + ".", date(day), day);
			}
			WorldSim.day(w, sites, date(day), day, r);
			for (Relation rel : w.relations) {
				sawTension |= rel.status != Relation.Status.PEACE;
				if (rel.has(Relation.Treaty.TRADE) && "by sea".equals(w.edge(rel.a, rel.b).route)) {
					sawSeaTrade = true;
				}
			}
		}
		millis = System.currentTimeMillis() - t0;
		System.out.println("World harness: " + YEARS + " years in " + millis + " ms");
		for (Region reg : w.regions) {
			System.out.println("  " + reg.name + ": " + reg.villages);
		}
		for (Relation rel : w.relations) {
			System.out.printf("  %s-%s %s %.0f trust %.0f %s traded %.0f%n", sites.get(rel.a).name, sites.get(rel.b).name, rel.status, rel.opinion,
					rel.trust, rel.treaties, rel.traded);
		}
		w.chronicle.stream().filter(l -> !l.contains("agreed to trade")).limit(60).forEach(l -> System.out.println("  " + l));
	}

	static double distance(Map<CultureValue, Float> x, Map<CultureValue, Float> y) {
		double d = 0;
		for (CultureValue v : CultureValue.values()) {
			d += Math.abs(x.get(v) - y.get(v));
		}
		return d / CultureValue.values().length;
	}

	static Map<CultureValue, Float> now(int id) {
		Map<CultureValue, Float> m = new HashMap<>();
		for (CultureValue v : CultureValue.values()) {
			m.put(v, sites.get(id).value(v));
		}
		return m;
	}

	static double meanDistance(int[] xs, int[] ys) {
		double sum = 0;
		int n = 0;
		for (int x : xs) {
			for (int y : ys) {
				if (x != y) {
					sum += distance(now(x), now(y));
					n++;
				}
			}
		}
		return sum / n;
	}

	@Test
	void mountainsAndTheSeaMakeThreeRegions() {
		assertEquals(3, w.regions.size());
		for (int[] group : new int[][]{VALLEY, DESERT, ISLAND}) {
			for (int v : group) {
				assertEquals(w.nodes.get(group[0]).region, w.nodes.get(v).region, sites.get(v).name);
			}
		}
		assertTrue(w.regionOf(1).name.endsWith("Valley"), w.regionOf(1).name);
	}

	@Test
	void tradeRunsAlongTheRiver() {
		long valleyTrade = w.relations.stream().filter(r -> r.has(Relation.Treaty.TRADE) && in(VALLEY, r.a) && in(VALLEY, r.b)).count();
		assertTrue(valleyTrade >= 2, "trade agreements in the valley: " + valleyTrade);
		assertTrue(w.relations.stream().anyMatch(r -> r.has(Relation.Treaty.TRADE) && "along the river".equals(w.edge(r.a, r.b).route)));
		double total = w.relations.stream().mapToDouble(r -> r.traded).sum();
		assertTrue(total > 100, "goods traded: " + total);
	}

	@Test
	void villagesFindEachOtherOverTime() {
		long known = w.edges.stream().filter(e -> e.known).count();
		assertTrue(known > initiallyKnown, initiallyKnown + " -> " + known);
		assertTrue(w.known(HARBOUR, ISLEBY), "the sailor's tale");
		assertEquals("by sea", w.edge(HARBOUR, ISLEBY).route);
	}

	/** The region's average culture. */
	static Map<CultureValue, Float> centre(int[] ids, Map<Integer, Map<CultureValue, Float>> values) {
		Map<CultureValue, Float> m = new HashMap<>();
		for (CultureValue v : CultureValue.values()) {
			float sum = 0;
			for (int id : ids) {
				sum += values.get(id).get(v);
			}
			m.put(v, sum / ids.length);
		}
		return m;
	}

	@Test
	void cutOffCulturesDriftApart() {
		Map<Integer, Map<CultureValue, Float>> today = new HashMap<>();
		for (int id : sites.keySet()) {
			today.put(id, now(id));
		}
		double before = distance(centre(VALLEY, start), centre(DESERT, start));
		double after = distance(centre(VALLEY, today), centre(DESERT, today));
		assertTrue(after > before * 2 && after > 0.04, "the valley and the desert, with one ancestor culture, grew apart: " + before + " -> " + after);
		double valley = meanDistance(VALLEY, VALLEY);
		double across = meanDistance(VALLEY, DESERT);
		assertTrue(across > valley, "valley villages stay closer to each other (" + valley + ") than to the desert (" + across + ")");
	}

	@Test
	void friendsAllyAndStrangersFeud() {
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("became allies")), "an alliance in a hundred years");
		assertTrue(sawTension, "some tension in a hundred years");
		Relation sea = w.relation(HARBOUR, ISLEBY);
		assertNotNull(sea);
		assertTrue(sea.opinion < WorldSim.baseline(sites.get(1), sites.get(2), w.relationOrNew(1, 2, "")), "the raiders are liked less than neighbours");
		assertFalse(sea.has(Relation.Treaty.ALLIANCE));
	}

	@Test
	void atLeastOneConflict() {
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("began raiding")), "raids in a hundred years");
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("made war on")), "a war in a hundred years");
		assertTrue(w.chronicle.stream().anyMatch(l -> l.contains("made peace") || l.contains("won the war") || l.contains("held off")),
				"and wars end");
		assertTrue(w.relations.stream().filter(r -> in(VALLEY, r.a) && in(VALLEY, r.b)).noneMatch(Relation::fighting),
				"the allied valley doesn't fight itself");
	}

	@Test
	void newsGetsAround() {
		long heard = chronicles.values().stream().flatMap(List::stream).filter(l -> l.contains("News from")).count();
		assertTrue(heard > 50, "news heard: " + heard);
	}

	@Test
	void numbersStaySane() {
		for (Relation r : w.relations) {
			assertTrue(r.opinion >= -100 && r.opinion <= 100 && Float.isFinite(r.opinion));
			assertTrue(r.trust >= 0 && r.trust <= 100);
			assertTrue(Double.isFinite(r.traded) && r.traded >= 0);
			assertTrue(r.memories.size() <= Relation.MAX_MEMORIES);
		}
		for (Site s : sites.values()) {
			assertTrue(Double.isFinite(s.economy.treasury) && s.economy.treasury > -1e-6, s.name + " treasury " + s.economy.treasury);
			for (Good g : Good.values()) {
				assertTrue(Double.isFinite(s.economy.stock(g)) && s.economy.stock(g) >= -1e-6, s.name + " " + g);
			}
			for (CultureValue v : CultureValue.values()) {
				assertTrue(s.value(v) >= 0 && s.value(v) <= 1);
			}
		}
		assertTrue(w.chronicle.size() <= WorldState.MAX_CHRONICLE);
		assertTrue(w.news.size() <= News.MAX_NEWS);
		assertTrue(millis < 60_000, "took " + millis + " ms");
	}

	static boolean in(int[] xs, int v) {
		for (int x : xs) {
			if (x == v) {
				return true;
			}
		}
		return false;
	}
}
