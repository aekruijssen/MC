package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

/** What a village holds dear. Each is weighted 0..1 in its {@link Customs}. */
public enum CultureValue {
	COMMUNITY("Community", "Neighbours look after one another."),
	TRADITION("Tradition", "The old ways are the right ways."),
	PIETY("Piety", "Faith shapes daily life."),
	HONOUR("Honour", "A promise kept is worth more than gold."),
	WEALTH("Wealth", "Prosperity is the measure of a good life."),
	KNOWLEDGE("Knowledge", "Learning is prized and passed on."),
	MARTIAL("Strength", "The village must be able to defend itself."),
	FREEDOM("Freedom", "Nobody should be told how to live."),
	NATURE("The land", "Live in balance with the land and its seasons.");

	private final String displayName;
	private final String description;

	CultureValue(String displayName, String description) {
		this.displayName = displayName;
		this.description = description;
	}

	public String id() {
		return name().toLowerCase();
	}

	public String displayName() {
		return displayName;
	}

	public String description() {
		return description;
	}

	@Nullable
	public static CultureValue byId(String id) {
		for (CultureValue v : values()) {
			if (v.id().equalsIgnoreCase(id)) {
				return v;
			}
		}
		return null;
	}
}
