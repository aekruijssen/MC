package akru.villagers.village.economy;

import akru.villagers.villager.ai.PriceLogic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GoodsAndPricesTest {
	@Test
	void itemsCountAsGoods() {
		assertEquals(Good.GRAIN, Good.ofItem("minecraft:wheat"));
		assertEquals(Good.GRAIN, Good.ofItem("minecraft:bread"));
		assertEquals(Good.PRODUCE, Good.ofItem("minecraft:carrot"));
		assertEquals(Good.MEAT, Good.ofItem("minecraft:cooked_porkchop"));
		assertEquals(Good.FISH, Good.ofItem("minecraft:salmon"));
		assertEquals(Good.WOOD, Good.ofItem("minecraft:spruce_log"));
		assertEquals(Good.WOOD, Good.ofItem("othermod:palm_planks"), "modded items with familiar names count too");
		assertEquals(Good.ORE, Good.ofItem("minecraft:coal"));
		assertEquals(Good.TOOLS, Good.ofItem("minecraft:iron_pickaxe"));
		assertEquals(Good.ARMS, Good.ofItem("minecraft:iron_sword"));
		assertEquals(Good.ARMS, Good.ofItem("minecraft:chainmail_helmet"));
		assertEquals(Good.WOOL, Good.ofItem("minecraft:white_wool"));
		assertEquals(Good.LEATHER, Good.ofItem("minecraft:leather"));
		assertEquals(Good.PAPER, Good.ofItem("minecraft:paper"));
		assertEquals(Good.HERBS, Good.ofItem("minecraft:rotten_flesh"));
		assertNull(Good.ofItem("minecraft:emerald"));
		assertNull(Good.ofItem("minecraft:ender_pearl"));
	}

	@Test
	void everyProfessionHasATrade() {
		assertSame(Trades.LABOUR, Trades.of("minecraft:none"));
		assertSame(Trades.LABOUR, Trades.of("minecraft:nitwit"));
		assertSame(Trades.LABOUR, Trades.of(null));
		assertEquals("farming", Trades.of("minecraft:farmer").name());
		assertEquals("fishing", Trades.of("fisherman").name());
		for (String p : Trades.BY_PROFESSION.keySet()) {
			assertFalse(Trades.of(p).outputs().isEmpty(), p);
		}
	}

	@Test
	void scarceGoodsCostMoreAndTheVillagePaysMoreForThem() {
		assertTrue(PriceLogic.supplyFactor(2.0, true) > 0, "selling scarce bread: dearer");
		assertTrue(PriceLogic.supplyFactor(2.0, false) < 0, "buying scarce wheat: fewer needed");
		assertTrue(PriceLogic.supplyFactor(0.5, true) < 0, "selling plentiful bread: cheaper");
		assertTrue(PriceLogic.supplyFactor(0.5, false) > 0, "buying plentiful wheat: more needed");
		assertEquals(0, PriceLogic.supplyFactor(1.0, true), 1e-9);
		assertTrue(PriceLogic.supplyFactor(3.0, true) <= 0.5);
		assertTrue(PriceLogic.supplyFactor(0.4, true) >= -0.25);
	}
}
