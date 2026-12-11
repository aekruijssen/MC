package akru.villagers.village.environment;

import akru.villagers.core.calendar.Season;

/** A village's climate, classified from its biomes' temperature and rainfall, never from biome names. */
public enum Climate {
	FROZEN("Frozen", "Long winters, snow most of the year"),
	COLD("Cold", "Short summers and hard winters"),
	TEMPERATE("Temperate", "Mild, with four clear seasons"),
	TROPICAL("Tropical", "Hot and wet all year"),
	ARID("Hot and dry", "Little rain; water is precious");

	private final String displayName;
	private final String description;

	Climate(String displayName, String description) {
		this.displayName = displayName;
		this.description = description;
	}

	public String displayName() {
		return displayName;
	}

	public String description() {
		return description;
	}

	/** @param temperature vanilla biome temperature (snowy ~0, plains 0.8, desert 2) @param rainfall vanilla downfall 0..1 */
	public static Climate classify(float temperature, float rainfall) {
		if (temperature < 0.15f) {
			return FROZEN;
		}
		if (temperature < 0.5f) {
			return COLD;
		}
		if (temperature >= 1.2f && rainfall < 0.3f) {
			return ARID;
		}
		if (temperature >= 0.9f && rainfall >= 0.7f) {
			return TROPICAL;
		}
		return TEMPERATE;
	}

	/** How much growing crops yield in a season, relative to an average season (1). */
	public float growth(Season s) {
		return switch (this) {
			case FROZEN -> switch (s) { case SPRING -> 0.6f; case SUMMER -> 1.3f; case FALL -> 1.0f; case WINTER -> 0.15f; };
			case COLD -> switch (s) { case SPRING -> 0.8f; case SUMMER -> 1.3f; case FALL -> 1.3f; case WINTER -> 0.2f; };
			case TEMPERATE -> switch (s) { case SPRING -> 0.8f; case SUMMER -> 1.1f; case FALL -> 1.5f; case WINTER -> 0.2f; };
			case TROPICAL -> switch (s) { case SPRING -> 1.0f; case SUMMER -> 0.9f; case FALL -> 1.1f; case WINTER -> 1.0f; };
			case ARID -> switch (s) { case SPRING -> 1.1f; case SUMMER -> 0.6f; case FALL -> 1.0f; case WINTER -> 0.9f; };
		};
	}

	/** 0 (no heating needed) .. 1 (bitter cold): how much fuel homes need in a season. */
	public float cold(Season s) {
		return switch (this) {
			case FROZEN -> s == Season.WINTER ? 1f : s == Season.SUMMER ? 0.4f : 0.7f;
			case COLD -> s == Season.WINTER ? 0.8f : s == Season.SUMMER ? 0.05f : 0.4f;
			case TEMPERATE -> s == Season.WINTER ? 0.5f : s == Season.SUMMER ? 0f : 0.15f;
			case ARID -> s == Season.WINTER ? 0.15f : 0f;
			case TROPICAL -> 0f;
		};
	}
}
