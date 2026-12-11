package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

/**
 * A place in village life: a tavern, the market, a shrine, a school, a workshop. Recorded as part of
 * the village's society; Phase 2 places matching buildings in the world.
 */
public final class Establishment {
	public enum Kind {
		WELL("Well", null), SHRINE("Shrine", "Keeper"), TEMPLE("Temple", "Keeper"), CEMETERY("Burial ground", "Gravekeeper"),
		MARKET("Market", "Market warden"), TAVERN("Tavern", "Innkeeper"), TOWN_HALL("Town hall", "Steward"),
		SCHOOL("School", "Teacher"), LIBRARY("Library", "Librarian"), HEALER("Healer's house", "Healer"),
		GUILD_HALL("Guild hall", "Hall-keeper"), WORKSHOP("Workshop", "Master"), MILL("Mill", "Miller"),
		GRANARY("Granary", "Granary-keeper"), WATCHTOWER("Watchtower", "Watch captain"), DOCK("Jetty", "Harbourmaster");

		private final String displayName;
		@Nullable
		private final String keeperTitle;

		Kind(String displayName, @Nullable String keeperTitle) {
			this.displayName = displayName;
			this.keeperTitle = keeperTitle;
		}

		public String displayName() {
			return displayName;
		}

		@Nullable
		public String keeperTitle() {
			return keeperTitle;
		}
	}

	public enum Status {
		OPEN("Open"), CLOSED("Closed"), RUINED("In ruins");

		private final String displayName;

		Status(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	public String key;
	public String name;
	public Kind kind = Kind.WORKSHOP;
	public String description;
	public String founded;
	@Nullable
	public Ref founder;
	@Nullable
	public Ref keeper;
	public Status status = Status.OPEN;
	/** When it closed or was ruined. */
	@Nullable
	public String closed;
	/** Owning organization key. */
	@Nullable
	public String organization;
	/** Faith key (shrines, temples). */
	@Nullable
	public String faith;

	public boolean open() {
		return status == Status.OPEN;
	}
}
