package akru.villagers.village;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class HouseholdsTest {
	@Test
	void aCoupleInGoodTimesHasEnoughChildrenToReplaceThemselves() {
		// 480 days able to have children, at least BIRTH_GAP_DAYS between them
		Random r = new Random(1);
		double total = 0;
		int couples = 2000;
		for (int c = 0; c < couples; c++) {
			int children = 0;
			int sinceLast = Households.BIRTH_GAP_DAYS;
			for (int day = 0; day < 480; day++) {
				sinceLast++;
				if (sinceLast >= Households.BIRTH_GAP_DAYS && r.nextDouble() < Households.birthChance(30, 10, 14, children)) {
					children++;
					sinceLast = 0;
				}
			}
			total += children;
		}
		double mean = total / couples;
		assertTrue(mean > 2.0 && mean < 3.5, "children per couple: " + mean);
	}

	@Test
	void hungerCrowdingAndAFullHouseMeanFewerChildren() {
		double good = Households.birthChance(30, 10, 14, 1);
		assertTrue(Households.birthChance(2, 10, 14, 1) < good / 4, "hungry");
		assertTrue(Households.birthChance(30, 16, 14, 1) < good / 2, "crowded");
		assertTrue(Households.birthChance(30, 10, 14, Households.FULL_HOUSE) < good / 2, "a full house");
		assertEquals(good, Households.birthChance(30, 10, 0, 1), "beds not yet counted: assume there's room");
	}

	@Test
	void settlersComeToSmallAndEmptyVillagesNotBigOnes() {
		assertEquals(0, Households.settlerChance(Households.SMALL, false, 30));
		assertTrue(Households.settlerChance(0, false, 30) > 0, "an empty village");
		assertTrue(Households.settlerChance(0, true, 30) > 0, "even a ruin is resettled");
		assertTrue(Households.settlerChance(2, false, 30) > Households.settlerChance(6, false, 30), "the smaller, the likelier");
		// in a year an empty village is all but sure to be found by settlers
		double stay = Math.pow(1 - Households.settlerChance(0, true, 30), 360 / 1.0);
		assertTrue(stay < 0.01, "left empty all year: " + stay);
	}

	@Test
	void partiesAreFamiliesOrFriends() {
		Random r = new Random(4);
		for (int i = 0; i < 200; i++) {
			Households.Party p = Households.party(r);
			assertTrue(p.adults() >= 2 && p.size() <= 5, p.toString());
			assertTrue(p.couple() || p.children() == 0, "children come with a couple");
		}
	}
}
