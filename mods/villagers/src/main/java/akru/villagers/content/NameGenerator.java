package akru.villagers.content;

import java.util.Collection;
import java.util.List;
import java.util.Random;

/** Picks names from culture name lists. Pure logic so it can be tested without Minecraft. */
public final class NameGenerator {
	private NameGenerator() {
	}

	public static String pick(List<String> options, Random random, String fallback) {
		if (options == null || options.isEmpty()) {
			return fallback;
		}
		return options.get(random.nextInt(options.size()));
	}

	/**
	 * Settlement name = root + suffix. Suffixes starting with a space produce two-word names
	 * ("Kestrel Ford"); otherwise they are joined ("Ashford"). Tries to avoid names in {@code taken}.
	 */
	public static String settlementName(List<String> roots, List<String> suffixes, Random random, Collection<String> taken) {
		String name = null;
		for (int attempt = 0; attempt < 30; attempt++) {
			String root = pick(roots, random, "New");
			String suffix = pick(suffixes, random, "ton");
			name = join(root, suffix);
			if (!taken.contains(name)) {
				return name;
			}
		}
		// all combinations clash: add a distinguishing word
		return name + " " + pick(List.of("Minor", "Upper", "Lower", "East", "West", "North", "South"), random, "II");
	}

	static String join(String root, String suffix) {
		if (suffix.startsWith(" ")) {
			return root + suffix;
		}
		return root + suffix.toLowerCase();
	}
}
