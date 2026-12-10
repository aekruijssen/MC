package akru.villagers.villager.skills;

import org.jetbrains.annotations.Nullable;

/** Skill domains. Professions map to a primary skill (data-driven, see ProfessionSkills). */
public enum Skill {
	FARMING("Farming"),
	FISHING("Fishing"),
	HUSBANDRY("Husbandry"),
	SMITHING("Smithing"),
	CRAFTING("Crafting"),
	BUILDING("Building"),
	SCHOLARSHIP("Scholarship"),
	HEALING("Healing"),
	TRADING("Trading");

	private final String displayName;

	Skill(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	public String id() {
		return name().toLowerCase();
	}

	@Nullable
	public static Skill byId(String id) {
		for (Skill s : values()) {
			if (s.id().equals(id)) {
				return s;
			}
		}
		return null;
	}
}
