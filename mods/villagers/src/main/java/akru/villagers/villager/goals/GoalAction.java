package akru.villagers.villager.goals;

/** What a villager actually does to pursue a life goal. */
public enum GoalAction {
	PRACTISE_CRAFT("Practising their craft"),
	COURT("Courting"),
	MEET_PEOPLE("Getting to know people"),
	EXPLORE("Exploring"),
	SEEK_CUSTOMERS("Looking for customers"),
	HELP_NEIGHBOURS("Helping a neighbour"),
	TEND_HOME("Tending their home"),
	KEEP_WATCH("Keeping watch"),
	AVOID_WRONGDOER("Keeping away from a wrongdoer");

	private final String displayName;

	GoalAction(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** The action for a goal. Justice against a player means avoiding them; against monsters, keeping watch. */
	public static GoalAction forGoal(LifeGoal goal, boolean employed, boolean justiceAgainstPlayer) {
		return switch (goal) {
			case MASTER_CRAFT -> employed ? PRACTISE_CRAFT : MEET_PEOPLE;
			case START_FAMILY -> COURT;
			case MAKE_FRIENDS -> MEET_PEOPLE;
			case EXPLORE -> EXPLORE;
			case GET_RICH -> SEEK_CUSTOMERS;
			case EARN_RESPECT -> HELP_NEIGHBOURS;
			case LIVE_PEACEFULLY -> TEND_HOME;
			case SEEK_JUSTICE -> justiceAgainstPlayer ? AVOID_WRONGDOER : KEEP_WATCH;
		};
	}
}
