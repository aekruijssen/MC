package akru.villagers.villager.needs;

/** What a villager needs. Each is 0 (desperate) .. 100 (fully satisfied). */
public enum Need {
	HUNGER("Hunger", "Food"),
	REST("Rest", "Sleep"),
	WARMTH("Warmth & shelter", "A roof, warmth in cold places and seasons"),
	SECURITY("Security", "Safety from monsters and harm"),
	BELONGING("Belonging", "Friends and family nearby"),
	RESPECT("Respect", "Standing from work, rank and reputation"),
	FULFILMENT("Fulfilment", "Meaningful work and progress on life goals"),
	COMFORT("Comfort", "A pleasant home and varied food");

	private final String displayName;
	private final String description;

	Need(String displayName, String description) {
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
