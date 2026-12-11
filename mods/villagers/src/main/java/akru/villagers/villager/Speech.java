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
