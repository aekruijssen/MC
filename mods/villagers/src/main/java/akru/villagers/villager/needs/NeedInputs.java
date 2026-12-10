package akru.villagers.villager.needs;

import akru.villagers.core.calendar.LifeStage;

/**
 * What's going on around a villager, gathered from the world each update. Everything the needs
 * maths reads is in here, so the maths can be tested without a world.
 *
 * @param coldness        0 (mild) .. 1 (freezing): from biome temperature and season
 * @param hostilesNearby  hostile mobs within 16 blocks
 * @param friendsNearby   villagers they like within 8 blocks
 * @param familyInVillage living relatives in the same village
 * @param rankLevel       0 none/apprentice, 1 journeyman, 2 master
 * @param vanillaLevel    vanilla trade level 1..5 (0 if no job)
 * @param playerStanding  -1..1 how players treat them (from relationships/reputation)
 * @param homeQuality     0..100 how pleasant their home is
 * @param dietVariety     0..1 how varied their recent food was
 * @param goalProgress    0..1 average progress on life goals
 */
public record NeedInputs(
		LifeStage stage,
		boolean sleeping,
		boolean sheltered,
		boolean raining,
		float coldness,
		boolean night,
		int hostilesNearby,
		boolean hurtRecently,
		boolean golemNearby,
		boolean atHome,
		boolean hasHome,
		int friendsNearby,
		int familyInVillage,
		boolean employed,
		boolean atWork,
		int rankLevel,
		int vanillaLevel,
		float playerStanding,
		float homeQuality,
		float dietVariety,
		float goalProgress) {

	/** A calm daytime situation, as a starting point for tests. */
	public static NeedInputs calm(LifeStage stage) {
		return new NeedInputs(stage, false, true, false, 0f, false, 0, false, false, false, true,
				1, 1, true, true, 0, 1, 0f, 50f, 0.5f, 0.3f);
	}

	public NeedInputs withSleeping(boolean v) {
		return new NeedInputs(stage, v, sheltered, raining, coldness, night, hostilesNearby, hurtRecently, golemNearby, atHome, hasHome, friendsNearby, familyInVillage, employed, atWork, rankLevel, vanillaLevel, playerStanding, homeQuality, dietVariety, goalProgress);
	}

	public NeedInputs withShelter(boolean sheltered, boolean raining, float coldness) {
		return new NeedInputs(stage, sleeping, sheltered, raining, coldness, night, hostilesNearby, hurtRecently, golemNearby, atHome, hasHome, friendsNearby, familyInVillage, employed, atWork, rankLevel, vanillaLevel, playerStanding, homeQuality, dietVariety, goalProgress);
	}

	public NeedInputs withDanger(int hostiles, boolean hurt, boolean golem) {
		return new NeedInputs(stage, sleeping, sheltered, raining, coldness, night, hostiles, hurt, golem, atHome, hasHome, friendsNearby, familyInVillage, employed, atWork, rankLevel, vanillaLevel, playerStanding, homeQuality, dietVariety, goalProgress);
	}

	public NeedInputs withSocial(int friends, int family) {
		return new NeedInputs(stage, sleeping, sheltered, raining, coldness, night, hostilesNearby, hurtRecently, golemNearby, atHome, hasHome, friends, family, employed, atWork, rankLevel, vanillaLevel, playerStanding, homeQuality, dietVariety, goalProgress);
	}

	public NeedInputs withWork(boolean employed, boolean atWork, int rank, int vanillaLevel) {
		return new NeedInputs(stage, sleeping, sheltered, raining, coldness, night, hostilesNearby, hurtRecently, golemNearby, atHome, hasHome, friendsNearby, familyInVillage, employed, atWork, rank, vanillaLevel, playerStanding, homeQuality, dietVariety, goalProgress);
	}

	public NeedInputs withComfort(float homeQuality, float dietVariety) {
		return new NeedInputs(stage, sleeping, sheltered, raining, coldness, night, hostilesNearby, hurtRecently, golemNearby, atHome, hasHome, friendsNearby, familyInVillage, employed, atWork, rankLevel, vanillaLevel, playerStanding, homeQuality, dietVariety, goalProgress);
	}
}
