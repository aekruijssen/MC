package akru.villagers.villager.ai;

/** What a villager has decided to focus on. Vanilla behaviour handles the details of routine. */
public enum Intent {
	FOLLOW_ROUTINE("Following their routine"),
	EAT("Eating"),
	REST("Heading home to rest"),
	SEEK_SHELTER("Seeking shelter"),
	SEEK_SAFETY("Seeking safety"),
	SOCIALIZE("Looking for company"),
	WANDER("Wandering"),
	STAY_HOME("Staying home"),
	PURSUE_GOAL("Working toward a life goal");

	private final String displayName;

	Intent(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
