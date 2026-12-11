package akru.villagers.village.economy;

import akru.villagers.core.calendar.Season;
import akru.villagers.village.environment.EnvironmentProfile;
import akru.villagers.village.environment.EnvironmentProfileTest;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class EconomyDayTest {
	static EconomyDay.Person worker(String profession) {
		return new EconomyDay.Person("minecraft:" + profession, 1f, 1f, 40f, 60f, false, false);
	}

	static EconomyDay.Person child() {
		return new EconomyDay.Person("minecraft:none", 0f, 0.6f, 0f, 60f, false, false);
	}

	static EconomyDay.Inputs inputs(List<EconomyDay.Person> people, EnvironmentProfile env, Season season, float trade) {
		return new EconomyDay.Inputs(people, env, season, 50, trade, 50, 50, false, false, false, false);
	}

	static List<EconomyDay.Person> farmingVillage() {
		List<EconomyDay.Person> p = new ArrayList<>(List.of(worker("farmer"), worker("farmer"), worker("toolsmith"), worker("librarian"),
				worker("none"), worker("butcher"), worker("cleric")));
		p.add(child());
		p.add(child());
		return p;
	}

	/** Runs a village for {@code days}, moving through the seasons, and returns its economy. */
	static Economy run(Economy e, List<EconomyDay.Person> people, EnvironmentProfile env, int days, float trade) {
		for (int d = 0; d < days; d++) {
			Season s = Season.values()[(d / 30) % 4];
			EconomyDay.run(e, inputs(people, env, s, trade));
		}
		return e;
	}

	@Test
	void farmersFeedAVillage() {
		Economy e = Economy.starting(9, 0.6);
		EnvironmentProfile plains = EnvironmentProfileTest.plains();
		for (int d = 0; d < 30; d++) {
			EconomyDay.Result r = EconomyDay.run(e, inputs(farmingVillage(), plains, Season.SUMMER, 50));
			assertEquals(1.0, r.fed(), 1e-9, "day " + d);
		}
		assertTrue(e.food() > 9 * 10, "food left over: " + e.food());
		assertTrue(e.season.produced.get(Good.GRAIN) > 100);
		assertEquals(30, e.season.days);
	}

	@Test
	void withNoFoodAndNoTradeTheyGoHungry() {
		Economy e = new Economy();
		List<EconomyDay.Person> idle = List.of(worker("mason"), worker("mason"), worker("mason"));
		EconomyDay.Result r = EconomyDay.run(e, inputs(idle, EnvironmentProfileTest.desert(), Season.SUMMER, 0));
		assertTrue(r.fed() < 0.01);
		assertTrue(r.shortages().contains(Good.GRAIN));
		assertTrue(e.price(Good.GRAIN) > 2, "food is dear: " + e.price(Good.GRAIN));
	}

	@Test
	void traderBuyWhatsShortIfThereIsMoney() {
		Economy e = new Economy();
		e.treasury = 100;
		List<EconomyDay.Person> masons = List.of(worker("mason"), worker("mason"), worker("mason"));
		EconomyDay.run(e, inputs(masons, EnvironmentProfileTest.desert(), Season.SUMMER, 100));
		assertTrue(e.food() > 0, "bought food");
		assertTrue(e.treasury < 100);
		EconomyDay.Result r = EconomyDay.run(e, inputs(masons, EnvironmentProfileTest.desert(), Season.SUMMER, 100));
		assertTrue(r.fed() > 0.5, "and ate it: " + r.fed());
	}

	@Test
	void surplusIsSoldOnlyWhenTradeIsOpen() {
		Economy open = Economy.starting(5, 0.6);
		open.add(Good.STONE, 1000);
		Economy closed = Economy.starting(5, 0.6);
		closed.add(Good.STONE, 1000);
		List<EconomyDay.Person> people = List.of(worker("farmer"), worker("farmer"), worker("mason"), worker("none"), worker("none"));
		double before = open.treasury;
		run(open, people, EnvironmentProfileTest.plains(), 10, 100);
		run(closed, people, EnvironmentProfileTest.plains(), 10, 0);
		assertTrue(open.treasury > before + 5, "sold stone: " + open.treasury);
		assertEquals(before, closed.treasury, 1e-9);
		assertTrue(open.season.sold.containsKey(Good.STONE));
		assertTrue(closed.season.sold.isEmpty());
	}

	@Test
	void plentyIsCheapAndScarcityDear() {
		Economy e = new Economy();
		e.add(Good.STONE, 10_000);
		EconomyDay.run(e, inputs(List.of(worker("farmer")), EnvironmentProfileTest.plains(), Season.SUMMER, 0));
		assertTrue(e.price(Good.STONE) <= 0.6);
		assertEquals(0.4, EconomyDay.price(e, Good.STONE, 1), 1e-9);
		e.stock.clear();
		assertEquals(3.0, EconomyDay.price(e, Good.GRAIN, 5), 1e-9);
		e.add(Good.GRAIN, 75);
		assertEquals(1.0, EconomyDay.price(e, Good.GRAIN, 5), 1e-9, "15 days of supply is normal");
	}

	@Test
	void smithsNeedOre() {
		Economy e = new Economy();
		e.add(Good.GRAIN, 100);
		EconomyDay.run(e, inputs(List.of(worker("toolsmith")), EnvironmentProfileTest.plains(), Season.SUMMER, 0));
		assertFalse(e.today.produced.containsKey(Good.TOOLS), "no ore, no tools");
		e.add(Good.ORE, 50);
		e.add(Good.WOOD, 50);
		EconomyDay.run(e, inputs(List.of(worker("toolsmith")), EnvironmentProfileTest.plains(), Season.SUMMER, 0));
		assertTrue(e.today.produced.get(Good.TOOLS) > 0);
		assertTrue(e.today.consumed.get(Good.ORE) > 0);
	}

	@Test
	void coldWintersBurnWood() {
		Economy e = new Economy();
		e.add(Good.GRAIN, 500);
		List<EconomyDay.Person> people = List.of(worker("farmer"), worker("farmer"), child(), child());
		EconomyDay.Result r = EconomyDay.run(e, inputs(people, EnvironmentProfileTest.snowyTaiga(), Season.WINTER, 0));
		assertTrue(r.cold() > 0.9f);
		assertTrue(r.warmth() < 0.5, "no firewood: " + r.warmth());
		e.add(Good.WOOD, 100);
		r = EconomyDay.run(e, inputs(people, EnvironmentProfileTest.snowyTaiga(), Season.WINTER, 0));
		assertEquals(1.0, r.warmth(), 1e-9);
		r = EconomyDay.run(e, inputs(people, EnvironmentProfileTest.desert(), Season.SUMMER, 0));
		assertEquals(1.0, r.warmth(), 1e-9, "no fuel needed in a desert summer");
	}

	@Test
	void festivalsAndGranariesShowInTheStores() {
		Economy plain = Economy.starting(5, 0.6);
		Economy feast = Economy.starting(5, 0.6);
		List<EconomyDay.Person> people = List.of(worker("none"), worker("none"), worker("none"), worker("none"), worker("none"));
		EnvironmentProfile env = EnvironmentProfileTest.desert();
		EconomyDay.run(plain, new EconomyDay.Inputs(people, env, Season.SUMMER, 50, 0, 50, 100, false, false, false, false));
		EconomyDay.run(feast, new EconomyDay.Inputs(people, env, Season.SUMMER, 50, 0, 50, 100, true, false, false, false));
		assertTrue(feast.food() < plain.food(), "a feast eats into the stores");

		Economy open = new Economy();
		open.add(Good.FISH, 100);
		Economy granary = new Economy();
		granary.add(Good.FISH, 100);
		EconomyDay.run(open, new EconomyDay.Inputs(List.of(), env, Season.SUMMER, 50, 0, 50, 50, false, false, false, false));
		EconomyDay.run(granary, new EconomyDay.Inputs(List.of(), env, Season.SUMMER, 50, 0, 50, 50, false, true, false, false));
		assertTrue(granary.stock(Good.FISH) > open.stock(Good.FISH), "less spoils in a granary");
	}

	@Test
	void fishermenLandMoreFromADock() {
		List<EconomyDay.Person> people = List.of(worker("fisherman"), worker("fisherman"));
		EnvironmentProfile env = EnvironmentProfileTest.plains();
		env.fish = 0.8f;
		Economy without = Economy.starting(2, 0.6);
		Economy with = Economy.starting(2, 0.6);
		double before = without.stock(Good.FISH);
		EconomyDay.run(without, new EconomyDay.Inputs(people, env, Season.SUMMER, 50, 0, 50, 50, false, false, false, false, false));
		EconomyDay.run(with, new EconomyDay.Inputs(people, env, Season.SUMMER, 50, 0, 50, 50, false, false, false, false, true));
		assertTrue(without.stock(Good.FISH) > before, "they catch fish either way");
		assertTrue(with.stock(Good.FISH) > without.stock(Good.FISH), with.stock(Good.FISH) + " vs " + without.stock(Good.FISH));
	}

	/** Phase 2's exit test: villages in different lands grow different economies over a few years. */
	@Test
	void differentLandsMakeDifferentEconomies() {
		List<EconomyDay.Person> people = new ArrayList<>();
		for (String job : List.of("farmer", "farmer", "fisherman", "shepherd", "none", "none", "toolsmith", "mason", "butcher", "cleric")) {
			people.add(worker(job));
		}
		people.add(child());
		people.add(child());
		Economy plains = run(Economy.starting(12, 0.6), people, EnvironmentProfileTest.plains(), 360 * 3, 50);
		Economy desert = run(Economy.starting(12, 0.6), people, EnvironmentProfileTest.desert(), 360 * 3, 50);
		Economy north = run(Economy.starting(12, 0.6), people, EnvironmentProfileTest.snowyTaiga(), 360 * 3, 50);

		// what they make follows the land
		// (EconomyDay alone never rolls the season over, so the season ledger holds all three years)
		double plainsGrain = plains.season.produced.getOrDefault(Good.GRAIN, 0.0);
		double desertGrain = desert.season.produced.getOrDefault(Good.GRAIN, 0.0);
		assertTrue(plainsGrain > desertGrain * 2, "plains grow more grain: " + plainsGrain + " vs " + desertGrain);
		assertTrue(north.season.produced.getOrDefault(Good.FISH, 0.0) > desert.season.produced.getOrDefault(Good.FISH, 0.0) * 3, "the north fishes");
		assertTrue(north.season.consumed.getOrDefault(Good.WOOD, 0.0) > desert.season.consumed.getOrDefault(Good.WOOD, 0.0) * 3, "and burns wood");
		System.out.printf("plains: grain %.0f, treasury %.0f, food %.0f days, grain price %.2f%n", plainsGrain, plains.treasury, plains.foodDays(), plains.price(Good.GRAIN));
		System.out.printf("desert: grain %.0f, treasury %.0f, food %.0f days, grain price %.2f%n", desertGrain, desert.treasury, desert.foodDays(), desert.price(Good.GRAIN));
		System.out.printf("north:  fish %.0f, treasury %.0f, food %.0f days, wood price %.2f%n", north.season.produced.get(Good.FISH), north.treasury, north.foodDays(), north.price(Good.WOOD));
		// and so do prices and wealth
		assertNotEquals(plains.price(Good.GRAIN), desert.price(Good.GRAIN));
		assertTrue(plains.treasury > desert.treasury, "the rich land is richer: " + plains.treasury + " vs " + desert.treasury);
		assertTrue(desert.foodDays() < plains.foodDays());
	}

	@RepeatedTest(20)
	void storesNeverGoNegativeOrStrange() {
		Random r = new Random();
		List<EconomyDay.Person> people = new ArrayList<>();
		String[] jobs = {"farmer", "fisherman", "butcher", "shepherd", "leatherworker", "mason", "toolsmith", "armorer", "weaponsmith", "fletcher",
				"librarian", "cartographer", "cleric", "nitwit", "none", "somemod:alchemist"};
		int n = r.nextInt(25);
		for (int i = 0; i < n; i++) {
			people.add(new EconomyDay.Person("minecraft:" + jobs[r.nextInt(jobs.length)], r.nextFloat(), 0.4f + r.nextFloat() * 0.6f,
					r.nextFloat() * 100, r.nextFloat() * 100, r.nextBoolean(), r.nextBoolean()));
		}
		EnvironmentProfile[] lands = {EnvironmentProfileTest.plains(), EnvironmentProfileTest.desert(), EnvironmentProfileTest.snowyTaiga(), new EnvironmentProfile()};
		Economy e = r.nextBoolean() ? new Economy() : Economy.starting(n, 0.5);
		for (int d = 0; d < 400; d++) {
			EconomyDay.Result res = EconomyDay.run(e, new EconomyDay.Inputs(people, lands[r.nextInt(lands.length)], Season.values()[r.nextInt(4)],
					r.nextFloat() * 100, r.nextFloat() * 100, r.nextFloat() * 100, r.nextFloat() * 100, r.nextBoolean(), r.nextBoolean(), r.nextBoolean(), r.nextBoolean()));
			assertTrue(res.fed() >= 0 && res.fed() <= 1 + 1e-9);
			assertTrue(res.warmth() >= 0 && res.warmth() <= 1 + 1e-9);
		}
		assertTrue(e.treasury >= -1e-9 && Double.isFinite(e.treasury), "treasury " + e.treasury);
		for (Good g : Good.values()) {
			assertTrue(e.stock(g) >= 0 && Double.isFinite(e.stock(g)), g + " " + e.stock(g));
			assertTrue(e.price(g) >= 0.4 - 1e-9 && e.price(g) <= 3 + 1e-9, g + " price " + e.price(g));
		}
		Economy back = Economy.fromJson(e.toJson());
		assertEquals(e.stock, back.stock);
		assertEquals(e.treasury, back.treasury, 1e-9);
	}

	@Test
	void hardTimesCutWhatTheLandGivesAndWhoCanWork() {
		EnvironmentProfile env = EnvironmentProfileTest.plains();
		List<EconomyDay.Person> people = farmingVillage();
		Economy normal = Economy.starting(9, 0.6);
		Economy drought = Economy.starting(9, 0.6);
		Economy sick = Economy.starting(9, 0.6);
		double before = normal.stock(Good.GRAIN);
		EconomyDay.run(normal, new EconomyDay.Inputs(people, env, Season.SUMMER, 50, 0, 50, 50, false, false, false, false, false, Hardship.NONE));
		EconomyDay.run(drought, new EconomyDay.Inputs(people, env, Season.SUMMER, 50, 0, 50, 50, false, false, false, false, false,
				new Hardship(java.util.Map.of(Good.GRAIN, 0.3), 0, 0)));
		EconomyDay.run(sick, new EconomyDay.Inputs(people, env, Season.SUMMER, 50, 0, 50, 50, false, false, false, false, false,
				new Hardship(java.util.Map.of(), 0, 0.4)));
		assertTrue(drought.stock(Good.GRAIN) < normal.stock(Good.GRAIN), "a drought: less grain (" + drought.stock(Good.GRAIN) + " vs " + normal.stock(Good.GRAIN) + ")");
		assertTrue(sick.stock(Good.GRAIN) < normal.stock(Good.GRAIN), "sickness: fewer at work");
		assertTrue(sick.demand.get(Good.HERBS) > normal.demand.get(Good.HERBS), "and herbs wanted");
		assertTrue(before > 0);
		Economy cold = Economy.starting(9, 0.6);
		Economy winter = Economy.starting(9, 0.6);
		EconomyDay.run(cold, new EconomyDay.Inputs(people, env, Season.FALL, 50, 0, 50, 50, false, false, false, false, false, Hardship.NONE));
		EconomyDay.run(winter, new EconomyDay.Inputs(people, env, Season.FALL, 50, 0, 50, 50, false, false, false, false, false,
				new Hardship(java.util.Map.of(), 0.5, 0)));
		assertTrue(winter.demand.get(Good.WOOD) > cold.demand.get(Good.WOOD), "a harsh winter burns more wood");
	}
}
