package akru.villagers.village.build;

import akru.villagers.village.society.Establishment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Which building each establishment lives in. The village's society records its tavern, school and
 * shrine; this says what to build for them, and which still stand only on paper. Pure.
 */
public final class Places {
	/** The order a village gives its establishments a building: water and drink first, books last. */
	static final List<Establishment.Kind> PRIORITY = List.of(Establishment.Kind.WELL, Establishment.Kind.TAVERN, Establishment.Kind.MARKET,
			Establishment.Kind.SHRINE, Establishment.Kind.TEMPLE, Establishment.Kind.HEALER, Establishment.Kind.WORKSHOP, Establishment.Kind.SCHOOL,
			Establishment.Kind.GUILD_HALL, Establishment.Kind.LIBRARY, Establishment.Kind.MILL, Establishment.Kind.GRANARY, Establishment.Kind.WATCHTOWER,
			Establishment.Kind.TOWN_HALL, Establishment.Kind.DOCK);

	private Places() {
	}

	/** The building an establishment of this kind is housed in, or null for those with none (a burial ground). */
	@Nullable
	public static BuildingKind kindFor(Establishment.Kind k) {
		return switch (k) {
			case WELL -> BuildingKind.WELL;
			case SHRINE, TEMPLE -> BuildingKind.SHRINE;
			case MARKET -> BuildingKind.MARKET_STALL;
			case TAVERN -> BuildingKind.TAVERN;
			case TOWN_HALL -> BuildingKind.TOWN_HALL;
			case SCHOOL -> BuildingKind.SCHOOL;
			case LIBRARY -> BuildingKind.LIBRARY;
			case HEALER -> BuildingKind.HEALER;
			case GUILD_HALL, WORKSHOP -> BuildingKind.WORKSHOP;
			case MILL, GRANARY -> BuildingKind.STOREHOUSE;
			case WATCHTOWER -> BuildingKind.WATCHTOWER;
			case DOCK -> BuildingKind.DOCK;
			case CEMETERY -> null;
		};
	}

	/** The establishment a building of this kind starts, when it's built without one. */
	@Nullable
	public static Establishment.Kind placeFor(BuildingKind k) {
		return switch (k) {
			case STOREHOUSE -> Establishment.Kind.GRANARY;
			case TOWN_HALL -> Establishment.Kind.TOWN_HALL;
			case WATCHTOWER -> Establishment.Kind.WATCHTOWER;
			case MARKET_STALL -> Establishment.Kind.MARKET;
			case DOCK -> Establishment.Kind.DOCK;
			case WELL -> Establishment.Kind.WELL;
			case TAVERN -> Establishment.Kind.TAVERN;
			case SCHOOL -> Establishment.Kind.SCHOOL;
			case LIBRARY -> Establishment.Kind.LIBRARY;
			case SHRINE -> Establishment.Kind.SHRINE;
			case HEALER -> Establishment.Kind.HEALER;
			case WORKSHOP -> Establishment.Kind.WORKSHOP;
			case NOTICE_BOARD, HOUSE, PLAZA, GARDEN, CROP_FARM, ORCHARD, BEE_FARM, COW_FARM, SHEEP_FARM, POULTRY_FARM, FISH_FARM, PORT -> null;
		};
	}

	/** A name for a new establishment of this kind in the village. */
	public static String name(BuildingKind k, String village) {
		return switch (k) {
			case STOREHOUSE -> "The Storehouse";
			case WATCHTOWER -> "The Watchtower";
			case MARKET_STALL -> village + " Market";
			case DOCK -> village + " Dock";
			case WELL -> village + " Well";
			case TAVERN -> "The " + village + " Arms";
			case SCHOOL -> village + " School";
			case LIBRARY -> village + " Library";
			case SHRINE -> village + " Shrine";
			case HEALER -> "The Healer's House";
			case WORKSHOP -> village + " Workshop";
			default -> village + " Town Hall";
		};
	}

	/** What a new establishment of this kind is for. */
	public static String description(BuildingKind k) {
		return switch (k) {
			case STOREHOUSE -> "Keeps the village stores dry and safe; food spoils more slowly here.";
			case WATCHTOWER -> "A lookout over the village, raised to see monsters coming.";
			case MARKET_STALL -> "Where goods change hands on market days; it opens the village to trade.";
			case DOCK -> "Boats tie up here and the catch is landed; voyages set out from it.";
			case WELL -> "Fresh water for the village, and a place to stop and talk.";
			case TAVERN -> "Food, drink and company of an evening; travellers stay here.";
			case SCHOOL -> "Where the village's children learn their letters.";
			case LIBRARY -> "Books and records, kept for anyone who can read them.";
			case SHRINE -> "A quiet place to pray, with candles always lit.";
			case HEALER -> "The sick are tended here, with herbs and potions.";
			case WORKSHOP -> "Smiths and masons work here, making and mending tools.";
			default -> "Where the village's leaders meet and its records are kept.";
		};
	}

	/**
	 * Open establishments with no building of their own yet, most wanted first. A building put up
	 * before buildings knew their establishment houses the first of its kind.
	 *
	 * @param shore the village could have a dock
	 */
	public static List<Establishment> unhoused(List<Establishment> places, List<Building> buildings, boolean shore) {
		Set<String> linked = new HashSet<>();
		for (Building b : buildings) {
			if (b.establishment != null) {
				linked.add(b.establishment);
			}
		}
		List<Building> loose = new ArrayList<>();
		for (Building b : buildings) {
			if (b.establishment == null) {
				loose.add(b);
			}
		}
		List<Establishment> out = new ArrayList<>();
		for (Establishment.Kind k : PRIORITY) {
			BuildingKind bk = kindFor(k);
			if (bk == null || (bk == BuildingKind.DOCK && !shore)) {
				continue;
			}
			for (Establishment e : places) {
				if (e.kind != k || !e.open() || linked.contains(e.key)) {
					continue;
				}
				Building old = null;
				for (Building b : loose) {
					if (b.kind == bk) {
						old = b;
						break;
					}
				}
				if (old != null) {
					loose.remove(old);
					continue;
				}
				out.add(e);
			}
		}
		return out;
	}

	/** The building housing this establishment, if one stands. */
	@Nullable
	public static Building of(Establishment e, List<Building> buildings) {
		for (Building b : buildings) {
			if (e.key.equals(b.establishment)) {
				return b;
			}
		}
		BuildingKind bk = kindFor(e.kind);
		for (Building b : buildings) {
			if (b.establishment == null && b.kind == bk) {
				return b;
			}
		}
		return null;
	}
}
