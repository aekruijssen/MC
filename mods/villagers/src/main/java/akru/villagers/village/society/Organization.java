package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A group within a village: a guild, a political faction, a religious order, the militia or a society. */
public final class Organization {
	public enum Kind {
		GUILD("Guild", "Guildmaster"), FACTION("Faction", "Spokesperson"), ORDER("Religious order", "Prior"),
		MILITIA("Militia", "Captain"), SOCIETY("Society", "Chair");

		private final String displayName;
		private final String leaderTitle;

		Kind(String displayName, String leaderTitle) {
			this.displayName = displayName;
			this.leaderTitle = leaderTitle;
		}

		public String displayName() {
			return displayName;
		}

		public String leaderTitle() {
			return leaderTitle;
		}
	}

	public String key;
	public String name;
	public Kind kind = Kind.SOCIETY;
	public String purpose;
	@Nullable
	public String motto;
	/** Skill id a guild is for. */
	@Nullable
	public String craft;
	/** Factions: the personality axis that divides them ("curiosity", "warmth") and which side they're on (-1 or 1). */
	@Nullable
	public String axis;
	public float side;
	/** Faith key an order serves. */
	@Nullable
	public String faith;
	public String founded;
	@Nullable
	public Ref founder;
	@Nullable
	public Ref leader;
	@Nullable
	public String leaderTitle;
	/** Current (living) members, the leader included. */
	public List<Ref> members = new ArrayList<>();
	/** 0..100: sway over village affairs. */
	public float influence = 20f;
	/** Key of the establishment it meets in. */
	@Nullable
	public String hall;
	@Nullable
	public String dissolved;

	public String title() {
		return leaderTitle != null && !leaderTitle.isBlank() ? leaderTitle : kind.leaderTitle();
	}

	public boolean active() {
		return dissolved == null;
	}
}
