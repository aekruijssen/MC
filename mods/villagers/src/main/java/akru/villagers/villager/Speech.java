package akru.villagers.villager;

/** How villagers put things into words. Pure. */
public final class Speech {
	private Speech() {
	}

	/** "a bucket", "an apple", "carrots" (things already plural need no article). */
	public static String withArticle(String name) {
		if (name.isEmpty() || name.endsWith("s")) {
			return name;
		}
		return ("aeiou".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name;
	}

	/** Things counted by weight or bulk, not one by one: "8 leather", "12 wheat". */
	private static final java.util.Set<String> MASS = java.util.Set.of("leather", "wheat", "bread", "wool", "string", "paper", "glass", "cobblestone",
			"stone", "coal", "iron", "gold", "sand", "gravel", "clay", "dirt", "beef", "pork", "mutton", "chicken", "cod", "salmon", "flint", "sugar",
			"honey", "kelp", "bamboo", "redstone", "gunpowder", "glowstone", "obsidian", "netherrack", "wart", "nether wart", "lapis lazuli",
			"bone meal", "dried kelp", "rotten flesh", "cooked beef", "cooked porkchop", "cooked chicken", "cooked mutton", "cooked cod", "cooked salmon");

	/** "1 gold ingot", "4 gold ingots", "8 leather", "3 sweet berries", "2 torches". */
	public static String count(int n, String name) {
		return n + " " + (n == 1 ? name : plural(name));
	}

	public static String plural(String name) {
		if (name.isEmpty() || name.endsWith("s") || MASS.contains(name) || MASS.stream().anyMatch(m -> name.endsWith(" " + m))) {
			return name;
		}
		if (name.endsWith("ch") || name.endsWith("sh") || name.endsWith("x")) {
			return name + "es";
		}
		if (name.endsWith("y") && name.length() > 1 && "aeiou".indexOf(name.charAt(name.length() - 2)) < 0) {
			return name.substring(0, name.length() - 1) + "ies";
		}
		return name + "s";
	}

	/** A fact as {@code speaker} says it: about themselves in the first person, places as sentences. */
	public static String spoken(String text, String speaker) {
		if (text.startsWith("Home: ")) {
			return "I live in " + text.substring(6);
		}
		if (text.startsWith(speaker + " ")) {
			String rest = text.substring(speaker.length() + 1);
			if (rest.startsWith("was ")) {
				return "I was " + rest.substring(4);
			}
			if (rest.startsWith("is ")) {
				return "I am " + rest.substring(3);
			}
			if (rest.startsWith("has ")) {
				return "I have " + rest.substring(4);
			}
			return "I " + rest;
		}
		return text;
	}
}
