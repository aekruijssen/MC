package akru.villagers.villager.personality;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PersonalityTraitsTest {
	@Test
	void personalityStaysInRangeAndRoundTrips() {
		Random r = new Random(1);
		for (int i = 0; i < 500; i++) {
			Personality p = Personality.random(r);
			for (Axis a : Axis.values()) {
				assertTrue(p.get(a) >= -1 && p.get(a) <= 1);
			}
			Personality q = Personality.fromNbt(p.toNbt());
			for (Axis a : Axis.values()) {
				assertEquals(p.get(a), q.get(a), 1e-6);
			}
		}
	}

	@Test
	void childrenLeanTowardParents() {
		Personality bold = new Personality().set(Axis.BOLDNESS, 0.9f);
		Random r = new Random(2);
		double sum = 0;
		for (int i = 0; i < 500; i++) {
			sum += Personality.inherit(bold, bold, r).get(Axis.BOLDNESS);
		}
		assertTrue(sum / 500 > 0.4, "children of bold parents are bold on average");
	}

	@Test
	void describesStrongSides() {
		Personality p = new Personality().set(Axis.BOLDNESS, 0.8f).set(Axis.WARMTH, -0.5f).set(Axis.CURIOSITY, 0.1f);
		List<String> d = p.describe();
		assertEquals("Very bold", d.get(0));
		assertEquals("Cold", d.get(1));
		assertEquals(2, d.size());
	}

	@Test
	void traitsAreOneToThreeAndNeverOpposites() {
		Random r = new Random(3);
		for (int i = 0; i < 2000; i++) {
			Set<Trait> t = TraitGenerator.generate(r, Personality.random(r), Map.of(), List.of());
			assertTrue(t.size() >= 1 && t.size() <= 3, "count " + t.size());
			for (Trait x : t) {
				assertFalse(x.opposite() != null && t.contains(x.opposite()), "opposites " + t);
			}
		}
	}

	@Test
	void traitsAreInheritedSometimes() {
		Random r = new Random(4);
		int inherited = 0;
		for (int i = 0; i < 1000; i++) {
			Set<Trait> t = TraitGenerator.generate(r, new Personality(), Map.of(), List.of(Set.of(Trait.GREEN_THUMB)));
			if (t.contains(Trait.GREEN_THUMB)) {
				inherited++;
			}
		}
		// 35% inherited + a small chance of rolling it anyway
		assertTrue(inherited > 300 && inherited < 550, "inherited " + inherited);
	}

	@Test
	void personalityAndCultureShapeTraits() {
		Random r = new Random(5);
		Map<Trait, Integer> counts = new EnumMap<>(Trait.class);
		Personality bold = new Personality().set(Axis.BOLDNESS, 1f);
		for (int i = 0; i < 3000; i++) {
			for (Trait t : TraitGenerator.generate(r, bold, Map.of(Trait.WANDERER, 4.0), List.of())) {
				counts.merge(t, 1, Integer::sum);
			}
		}
		assertTrue(counts.getOrDefault(Trait.BRAVE, 0) > 3 * counts.getOrDefault(Trait.COWARD, 0), "bold villagers are rarely cowards");
		assertTrue(counts.getOrDefault(Trait.WANDERER, 0) > 2 * counts.getOrDefault(Trait.HOMEBODY, 0), "culture bias applies");
	}

	@Test
	void traitIds() {
		assertEquals(Trait.GREEN_THUMB, Trait.byId("green_thumb"));
		assertNull(Trait.byId("nope"));
	}
}
