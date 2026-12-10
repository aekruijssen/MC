package akru.villagers.villager.goals;

/** Facts about a villager that goals measure progress against. */
public record GoalProgressInputs(float primarySkill, int children, boolean hasPartner, long friends,
		int placesExplored, int playerTrades, float respect, float comfort, float security, float justice) {
}
