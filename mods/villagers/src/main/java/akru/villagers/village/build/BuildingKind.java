package akru.villagers.village.build;

/** Civic buildings the mod can add to a village. Sizes are the footprint with the front facing south. */
public enum BuildingKind {
	NOTICE_BOARD("Notice board", 3, 2),
	STOREHOUSE("Storehouse", 5, 5),
	TOWN_HALL("Town hall", 7, 9),
	HOUSE("House", 5, 6),
	WATCHTOWER("Watchtower", 3, 3),
	MARKET_STALL("Market stall", 3, 3),
	/** A pier out over the water: the last two rows stand on the shore, the rest over water. */
	DOCK("Dock", 3, 9),
	WELL("Well", 3, 3),
	TAVERN("Tavern", 9, 8),
	SCHOOL("Schoolhouse", 7, 7),
	LIBRARY("Library", 7, 7),
	SHRINE("Shrine", 5, 6),
	HEALER("Healer's house", 5, 6),
	WORKSHOP("Workshop", 7, 6),
	/** The village square: paving round a fountain, a tree or flower beds, with benches and lamps. */
	PLAZA("Square", 11, 11),
	/** A little hedged flower garden among the houses. */
	GARDEN("Garden", 5, 5),
	/** A fenced field of one crop with a water channel (wheat, carrots, potatoes, beetroot, or sugar cane by water). */
	CROP_FARM("Crop farm", 9, 9),
	/** Fruit trees and berry bushes. */
	ORCHARD("Orchard", 9, 9),
	/** Beehives among flowers. */
	BEE_FARM("Apiary", 7, 7),
	/** A pen with a shelter, hay and a trough. */
	COW_FARM("Cow farm", 9, 9),
	SHEEP_FARM("Sheep farm", 9, 9),
	/** A run with a coop. */
	POULTRY_FARM("Poultry farm", 9, 7),
	/** A fenced pond stocked with fish. */
	FISH_FARM("Fish pond", 9, 9),
	/**
	 * A port: a wharf along the shore, a long pier, and a big cargo ship moored alongside it that the
	 * boat traders load and unload. Like a dock, its last two rows stand on land, the rest over water.
	 */
	PORT("Port", 13, 19);

	/** Rows of a dock (or port) that stand on land, at the end nearest the village. */
	public static final int DOCK_LAND_ROWS = 2;

	/** True for the kinds that stand out over the water on piles (docks and ports). */
	public boolean waterside() {
		return this == DOCK || this == PORT;
	}

	private final String displayName;
	private final int width;
	private final int depth;

	BuildingKind(String displayName, int width, int depth) {
		this.displayName = displayName;
		this.width = width;
		this.depth = depth;
	}

	public String displayName() {
		return displayName;
	}

	public int width() {
		return width;
	}

	public int depth() {
		return depth;
	}

	public String id() {
		return name().toLowerCase();
	}
}
