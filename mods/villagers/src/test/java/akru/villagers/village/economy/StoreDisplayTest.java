package akru.villagers.village.economy;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StoreDisplayTest {
	@Test
	void theStoresAreSetOutItemForUnit() {
		Map<Good, Double> stock = new EnumMap<>(Good.class);
		stock.put(Good.GRAIN, 100.0);
		stock.put(Good.PRODUCE, 30.4);
		stock.put(Good.TOOLS, 2.0);
		List<StoreDisplay.Stack> plan = StoreDisplay.plan(stock, 100);
		Map<Good, Integer> shown = StoreDisplay.count(plan);
		assertEquals(100, shown.get(Good.GRAIN), "a unit of grain is a sheaf of wheat or a loaf");
		assertEquals(30, shown.get(Good.PRODUCE));
		assertEquals(2, shown.get(Good.TOOLS), "tools one to a slot");
		assertTrue(plan.stream().allMatch(s -> s.count() <= StoreDisplay.stackSize(s.item())));
		assertTrue(plan.stream().anyMatch(s -> s.item().equals("minecraft:bread")), "more than one kind of grain on show");
	}

	@Test
	void whenTheBarrelsAreFullEveryGoodStillShows() {
		Map<Good, Double> stock = new EnumMap<>(Good.class);
		stock.put(Good.GRAIN, 5000.0);
		stock.put(Good.WOOD, 3000.0);
		stock.put(Good.LEATHER, 3.0);
		List<StoreDisplay.Stack> plan = StoreDisplay.plan(stock, 10);
		assertTrue(plan.size() <= 10, "never more than there's room for");
		Map<Good, Integer> shown = StoreDisplay.count(plan);
		assertEquals(3, shown.get(Good.LEATHER), "a little leather still gets its slot");
		assertTrue(shown.get(Good.GRAIN) > shown.get(Good.LEATHER) && shown.get(Good.WOOD) > shown.get(Good.LEATHER));
	}

	@Test
	void whatsTakenOrLeftIsNoticed() {
		Map<Good, Integer> shown = Map.of(Good.GRAIN, 64, Good.WOOD, 20);
		Map<Good, Integer> found = Map.of(Good.GRAIN, 0, Good.WOOD, 20, Good.ORE, 12);
		Map<Good, Integer> d = StoreDisplay.delta(shown, found);
		assertEquals(-64, d.get(Good.GRAIN), "the wheat was taken");
		assertEquals(12, d.get(Good.ORE), "someone left coal");
		assertFalse(d.containsKey(Good.WOOD), "the wood is as it was");
		// and what's set out counts back as the same goods
		for (Good g : Good.values()) {
			for (String item : StoreDisplay.items(g)) {
				assertEquals(g, Good.ofItem(item), item + " counts as " + g);
			}
		}
	}
}
