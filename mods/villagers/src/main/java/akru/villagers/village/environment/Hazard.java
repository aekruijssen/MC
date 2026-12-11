package akru.villagers.village.environment;

/** Dangers a place's land and weather bring. */
public enum Hazard {
	FLOOD("Floods", "rivers and the sea can rise"),
	DROUGHT("Droughts", "the rains can fail"),
	HARSH_WINTER("Harsh winters", "cold that kills crops and the old"),
	WILDFIRE("Wildfires", "dry woods and grass burn"),
	STORMS("Storms", "wind and waves off the sea"),
	MOUNTAIN_FALLS("Rockfalls", "steep slopes give way"),
	NIGHT_RAIDERS("Night raiders", "monsters come after dark");

	private final String displayName;
	private final String description;

	Hazard(String displayName, String description) {
		this.displayName = displayName;
		this.description = description;
	}

	public String displayName() {
		return displayName;
	}

	public String description() {
		return description;
	}
}
