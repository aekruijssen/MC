package akru.villagers.village.press;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** What a village prints: its news sheet, chronicle, treaties and banknotes. */
class PressTest {
	@Test
	void theNewsSheetHasNewsFromAbroadHomeTheRealmAndPrices() {
		Map<String, Double> prices = new LinkedHashMap<>();
		prices.put("Grain", 1.25);
		List<String> pages = Press.newspaper("Ashford", "3 Summer, Year 2", List.of("Brook: Brook built a dock.", "Cley: A fire in Cley."),
				List.of("1 Summer, Year 2  A new house was finished."), prices, "We are of the Kingdom of Brook, under Brook.");
		String all = String.join("\n", pages);
		assertTrue(all.startsWith(Press.paperName("Ashford").toUpperCase()), all);
		assertTrue(all.contains("3 Summer, Year 2"));
		assertTrue(all.contains("NEWS FROM ABROAD") && all.contains("Brook built a dock"));
		assertTrue(all.contains("AT HOME") && all.contains("- A new house was finished."), "home lines without their dates: " + all);
		assertTrue(all.contains("THE REALM") && all.contains("Kingdom of Brook"));
		assertTrue(all.contains("Grain: 1.3 em.") || all.contains("Grain: 1.2 em."), all);
		assertTrue(String.join("", Press.newspaper("Ashford", "d", List.of(), List.of(), Map.of(), null)).contains("A quiet week"));
	}

	@Test
	void aSheetKeepsToTheLatestAndTheVillagesPaperHasAName() {
		List<String> news = new ArrayList<>();
		List<String> home = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			news.add("item " + i);
			home.add("1 Spring, Year 1  home " + i);
		}
		String all = String.join("\n", Press.newspaper("Ashford", "d", news, home, Map.of(), null));
		assertTrue(all.contains("item 4") && !all.contains("item 5"), "the first five, newest first");
		assertTrue(all.contains("home 19") && all.contains("home 14") && !all.contains("home 13"), "the last six at home");
		assertTrue(Press.paperName("Ashford").startsWith("The Ashford "));
		assertEquals(Press.paperName("Ashford"), Press.paperName("Ashford"), "always the same paper");
	}

	@Test
	void theChronicleAndTreatiesAreBooks() {
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			lines.add("Line " + i + " of the chronicle, which goes on for a while to fill the page.");
		}
		List<String> c = Press.chronicle("Ashford", lines);
		assertTrue(c.get(0).startsWith("THE CHRONICLE OF ASHFORD"));
		assertTrue(c.size() > 3 && String.join("", c).contains("Line 29"));
		List<String> t = Press.treaties("Ashford", List.of(new Press.Dealing("Brook", "At peace", List.of("Trade agreement", "Alliance"),
				"Brook is our vassal.", List.of("3 Summer: Brook paid tribute"))));
		String all = String.join("\n", t);
		assertTrue(all.contains("BROOK") && all.contains("Signed: Trade agreement, Alliance") && all.contains("vassal") && all.contains("paid tribute"));
		assertTrue(String.join("", Press.treaties("Ashford", List.of())).contains("No dealings"));
	}

	@Test
	void banknotesAreNamedInTheRealmsCoin() {
		assertEquals("1 Ashford crown", Press.noteName("Ashford crowns", 1));
		assertEquals("5 Ashford crowns", Press.noteName("Ashford crowns", 5));
	}
}
