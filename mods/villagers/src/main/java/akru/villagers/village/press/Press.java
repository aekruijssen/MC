package akru.villagers.village.press;

import akru.villagers.village.build.Ruins;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a village prints: its news sheet (the news it has heard, what happened at home, prices and
 * the realm), its chronicle, the record of its treaties, and banknotes of its realm. Pure.
 */
public final class Press {
	private static final String[] PAPERS = {"Gazette", "Herald", "Courier", "Crier", "Chronicle", "Post"};
	/** Most news items and home lines on a sheet. */
	public static final int HEADLINES = 5;
	public static final int HOME_LINES = 6;

	private Press() {
	}

	/** The village's paper's name ("The Ashford Herald"). */
	public static String paperName(String village) {
		return "The " + village + " " + PAPERS[Math.floorMod(village.hashCode(), PAPERS.length)];
	}

	/** One village's view of another, for the treaty record. */
	public record Dealing(String other, String status, List<String> treaties, @Nullable String lordship, List<String> memories) {
	}

	/**
	 * The news sheet.
	 *
	 * @param news   news heard from other villages, newest first
	 * @param home   the village's own latest chronicle lines, oldest first
	 * @param prices what things cost here, by good's name
	 * @param realm  a line about the realm, or null
	 */
	public static List<String> newspaper(String village, String date, List<String> news, List<String> home, Map<String, Double> prices,
			@Nullable String realm) {
		List<String> lines = new ArrayList<>();
		lines.add(paperName(village).toUpperCase() + "\n" + date);
		if (!news.isEmpty()) {
			lines.add("NEWS FROM ABROAD");
			news.stream().limit(HEADLINES).forEach(n -> lines.add("- " + strip(n)));
		}
		if (!home.isEmpty()) {
			lines.add("AT HOME");
			home.stream().skip(Math.max(0, home.size() - HOME_LINES)).forEach(h -> lines.add("- " + strip(h)));
		}
		if (realm != null) {
			lines.add("THE REALM");
			lines.add(realm);
		}
		if (!prices.isEmpty()) {
			StringBuilder p = new StringBuilder("PRICES AT MARKET");
			prices.forEach((g, v) -> p.append("\n").append(g).append(": ").append(String.format("%.1f", v)).append(" em."));
			lines.add(p.toString());
		}
		if (news.isEmpty() && home.isEmpty()) {
			lines.add("A quiet week. Nothing to report.");
		}
		return Ruins.diary("", lines);
	}

	/** A chronicle line without its date, if it starts with one ("12 Spring, Year 3  Something" -> "Something"). */
	static String strip(String line) {
		int i = line.indexOf("  ");
		return i > 0 && i < 30 && Character.isDigit(line.charAt(0)) ? line.substring(i + 2) : line;
	}

	/** The village's chronicle as a book. */
	public static List<String> chronicle(String village, List<String> chronicle) {
		return Ruins.diary("THE CHRONICLE OF " + village.toUpperCase(), chronicle);
	}

	/** The record of the village's dealings with the others: treaties, lordship, wars and what's remembered. */
	public static List<String> treaties(String village, List<Dealing> dealings) {
		List<String> lines = new ArrayList<>();
		lines.add("THE TREATIES AND DEALINGS OF " + village.toUpperCase());
		if (dealings.isEmpty()) {
			lines.add("No dealings with other villages yet.");
		}
		for (Dealing d : dealings) {
			StringBuilder b = new StringBuilder(d.other().toUpperCase()).append("\n").append(d.status());
			if (!d.treaties().isEmpty()) {
				b.append("\nSigned: ").append(String.join(", ", d.treaties()));
			}
			if (d.lordship() != null) {
				b.append("\n").append(d.lordship());
			}
			lines.add(b.toString());
			d.memories().stream().limit(4).forEach(m -> lines.add("  " + m));
		}
		return Ruins.diary("", lines);
	}

	/** A banknote's name: "5 Ashford crowns" (or "1 Ashford crown"). */
	public static String noteName(String coin, int value) {
		String one = coin.endsWith("s") ? coin.substring(0, coin.length() - 1) : coin;
		return value + " " + (value == 1 ? one : coin);
	}
}
