package akru.villagers.village.build;

import java.util.ArrayList;
import java.util.List;

/** Fits words onto a sign: four lines, each about fifteen letters wide. Pure. */
public final class Signs {
	public static final int WIDTH = 15;
	public static final int LINES = 4;

	private Signs() {
	}

	/** The text broken into sign lines at spaces, long words cut; centred vertically when short. */
	public static List<String> wrap(String text) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.trim().split("\\s+")) {
			while (word.length() > WIDTH) {
				if (line.length() > 0) {
					lines.add(line.toString());
					line.setLength(0);
				}
				lines.add(word.substring(0, WIDTH));
				word = word.substring(WIDTH);
			}
			if (word.isEmpty()) {
				continue;
			}
			if (line.length() > 0 && line.length() + 1 + word.length() > WIDTH) {
				lines.add(line.toString());
				line.setLength(0);
			}
			if (line.length() > 0) {
				line.append(' ');
			}
			line.append(word);
		}
		if (line.length() > 0) {
			lines.add(line.toString());
		}
		if (lines.size() > LINES) {
			lines = new ArrayList<>(lines.subList(0, LINES));
		}
		if (lines.size() <= 2) {
			lines.add(0, "");
		}
		return lines;
	}

	/** As {@link #wrap}, joined with newlines for the builder. */
	public static String text(String text) {
		return String.join("\n", wrap(text));
	}
}
