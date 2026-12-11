package akru.villagers.net;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The debug screen's actions: well formed, so every button fills a whole command. (That each one parses is checked in-game.) */
class DebugActionsTest {
	static final Pattern SLOT = Pattern.compile("\\{([a-z]+)}");

	@Test
	void everySlotHasAParameterAndEveryParameterASlot() {
		for (DebugActions.Action a : DebugActions.all()) {
			Set<String> slots = new HashSet<>();
			Matcher m = SLOT.matcher(a.template());
			while (m.find()) {
				slots.add(m.group(1));
			}
			Set<String> params = new HashSet<>();
			for (DebugActions.Param p : a.params()) {
				assertTrue(params.add(p.key()), a.label() + ": parameter " + p.key() + " twice");
			}
			assertEquals(slots, params, a.label());
			assertTrue(a.template().startsWith("villagers "), a.label() + " only runs /villagers commands");
			assertTrue(DebugActions.GROUPS.contains(a.group()), a.label());
			assertFalse(a.help().isBlank(), a.label() + " explains itself");
		}
	}

	@Test
	void labelsAreUniqueWithinAGroupAndEveryGroupHasActions() {
		for (String g : DebugActions.GROUPS) {
			Set<String> labels = new HashSet<>();
			long n = DebugActions.all().stream().filter(a -> a.group().equals(g)).peek(a -> assertTrue(labels.add(a.label()), g + ": " + a.label())).count();
			assertTrue(n > 0, g);
		}
	}

	@Test
	void parametersMakeSense() {
		for (DebugActions.Action a : DebugActions.all()) {
			for (DebugActions.Param p : a.params()) {
				switch (p.type()) {
					case "number" -> {
						assertTrue(p.min() < p.max(), a.label() + " " + p.key());
						double def = Double.parseDouble(p.def());
						assertTrue(def >= p.min() && def <= p.max(), a.label() + " " + p.key() + " default in range");
					}
					case "choice" -> assertTrue(p.src() != null || (p.options() != null && !p.options().isEmpty()), a.label() + " " + p.key());
					case "text" -> {
					}
					default -> fail("unknown type " + p.type());
				}
			}
		}
	}

	@Test
	void fillingPutsValuesInTheirSlots() {
		DebugActions.Action stock = DebugActions.all().stream().filter(a -> a.label().equals("Change a good")).findFirst().orElseThrow();
		assertEquals("villagers edit 4 stock fish add 12", stock.fill(Map.of("village", "4", "good", "fish", "op", "add", "amount", "12")));
		assertEquals("villagers edit here stock grain set 50", stock.fill(Map.of()), "defaults: the village you're in");
		DebugActions.Action build = DebugActions.all().stream().filter(a -> a.label().equals("Build now (here)")).findFirst().orElseThrow();
		assertEquals("villagers village build dock again", build.fill(Map.of("kind", "dock", "again", " again")));
		assertEquals("villagers village build dock", build.fill(Map.of("kind", "dock")));
	}

	@Test
	void warIsNotAStatusChoice() {
		DebugActions.Action status = DebugActions.all().stream().filter(a -> a.group().equals(DebugActions.RELATIONS) && a.label().equals("Status")).findFirst().orElseThrow();
		assertTrue(status.params().stream().filter(p -> p.key().equals("status")).findFirst().orElseThrow().options().stream().noneMatch(o -> o[0].equals("war")));
	}
}
