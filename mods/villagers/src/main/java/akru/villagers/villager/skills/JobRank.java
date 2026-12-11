package akru.villagers.villager.skills;

/** Rank in a profession, from the primary skill level. */
public enum JobRank {
	NONE("None", 0),
	APPRENTICE("Apprentice", 0),
	JOURNEYMAN("Journeyman", 30),
	MASTER("Master", 65);

	private final String displayName;
	private final float minSkill;

	JobRank(String displayName, float minSkill) {
		this.displayName = displayName;
		this.minSkill = minSkill;
	}

	public String displayName() {
		return displayName;
	}

	/** Primary skill level needed for this rank. */
	public float threshold() {
		return minSkill;
	}

	public static JobRank of(boolean employed, float primarySkill) {
		if (!employed) {
			return NONE;
		}
		if (primarySkill >= MASTER.minSkill) {
			return MASTER;
		}
		if (primarySkill >= JOURNEYMAN.minSkill) {
			return JOURNEYMAN;
		}
		return APPRENTICE;
	}

	/** 0 for none/apprentice, 1 journeyman, 2 master (used by needs and prices). */
	public int level() {
		return switch (this) {
			case NONE, APPRENTICE -> 0;
			case JOURNEYMAN -> 1;
			case MASTER -> 2;
		};
	}
}
