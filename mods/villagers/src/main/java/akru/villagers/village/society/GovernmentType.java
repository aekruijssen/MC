package akru.villagers.village.society;

/** How a village is led (see the project plan, section 3.4). */
public enum GovernmentType {
	ELDER_COUNCIL("Elder council", "Chair of Elders", "The oldest and most respected villagers decide together. Stable and conservative."),
	ELECTED_MAYOR("Elected mayor", "Mayor", "A leader chosen by vote every few years. Responsive, and can be swayed."),
	HEREDITARY_CHIEF("Hereditary chief", "Chief", "Leadership passes down a family line. Dynasties and succession crises."),
	GUILD_OLIGARCHY("Guild council", "First Guildmaster", "The masters of the guilds run the village. Economy first."),
	THEOCRACY("Theocracy", "High Keeper", "The head of the faith leads. Festivals and morality laws."),
	STRONGMAN("Strongman", "Warden", "Whoever has the most strength behind them rules. Volatile.");

	private final String displayName;
	private final String defaultTitle;
	private final String description;

	GovernmentType(String displayName, String defaultTitle, String description) {
		this.displayName = displayName;
		this.defaultTitle = defaultTitle;
		this.description = description;
	}

	public String displayName() {
		return displayName;
	}

	public String defaultTitle() {
		return defaultTitle;
	}

	public String description() {
		return description;
	}

	public String id() {
		return name().toLowerCase();
	}
}
