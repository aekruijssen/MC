package akru.villagers.villager;

import akru.villagers.village.society.Establishment;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Where a villager's day takes them, by who they are in the village: the teacher to the school and
 * the children with them, the leader to the town hall, the militia on the watch, keepers to the
 * places they keep, tradesmen to market with their wares, and most folk to the tavern of an evening.
 * Pure: the caller finds the buildings. Times are Minecraft's time of day (0 is sunrise).
 */
public final class Duties {
	public enum Duty {
		NONE("Going about their day"),
		SCHOOL("At school"),
		KEEP("Keeping %s"),
		OFFICE("At the town hall"),
		WATCH("On the watch"),
		MARKET("Taking goods to market"),
		BUILD("Laying the road"),
		TAVERN("At the tavern"),
		FESTIVAL("At the festival"),
		DELIVER("Taking produce to the stores"),
		FARM("Working the farm"),
		WATER("Fetching water from the well"),
		WORK("At work"),
		TEACH("Teaching the children"),
		APPRENTICE("Learning a trade"),
		PLAY("Playing in the square"),
		REST("Sitting in the square");

		private final String displayName;

		Duty(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	/** Lessons run from early morning to early afternoon. */
	public static final long SCHOOL_START = 1000;
	public static final long SCHOOL_END = 7000;
	/** The working day. */
	public static final long WORK_START = 1000;
	public static final long WORK_END = 9000;
	/** Market hours, after the morning's work is made. */
	public static final long MARKET_START = 5000;
	public static final long MARKET_END = 9000;
	/** Evening at the tavern, until folk go to bed. */
	public static final long EVENING_START = 10000;
	public static final long EVENING_END = 12500;
	/** On a festival day, folk gather in the square from midday until they go to bed. */
	public static final long FESTIVAL_START = 6000;
	public static final long FESTIVAL_END = 12500;
	/** Producers carry the day's harvest or catch to the stores late in the working day. */
	public static final long DELIVER_START = 7000;
	public static final long DELIVER_END = 9000;
	/** Water's fetched first thing. */
	public static final long WATER_START = 300;
	public static final long WATER_END = 2500;
	/** The leader keeps office hours in the morning. */
	public static final long OFFICE_END = 6000;
	/** Teenagers have lessons in the morning and learn a trade after. */
	public static final long TEEN_LESSONS_END = 4000;
	/** Children play after school; the old sit out in the afternoon. */
	public static final long PLAY_END = 10000;
	public static final long REST_START = 6000;

	/**
	 * @param time     time of day, 0..24000
	 * @param child    a child or teenager, of an age for lessons
	 * @param adult    grown and not yet old
	 * @param keeps    the kind of place they keep, if its building stands
	 * @param leader   they lead the village and the town hall stands
	 * @param guard    they're in the militia
	 * @param trader   their work makes something to sell, and a market stall stands
	 * @param school   a school building stands
	 * @param tavern   a tavern building stands
	 * @param roadWork road to be laid, and they're one of the builders
	 * @param roll     0..1, fixed for the villager for the day, so plans don't flicker
	 * @param sociable 0..1, how much they like company
	 * @param festival today is one of the village's festivals
	 * @param deliver  they make food or goods for the stores, a storehouse stands, and they haven't taken today's in yet
	 * @param water    a well stands and it's their turn to fetch water today
	 * @param farm     a farm of their trade stands
	 * @param teen     a teenager (lessons in the morning, a trade after)
	 * @param elder    old: teaching, sitting out, telling tales
	 * @param workshop a building of their trade stands for them to work at (for a teenager, a parent's trade)
	 * @param square   a square or well stands to gather at
	 */
	public record Inputs(long time, boolean child, boolean adult, @Nullable Establishment.Kind keeps, boolean leader, boolean guard,
			boolean trader, boolean school, boolean tavern, boolean roadWork, double roll, float sociable, boolean festival, boolean deliver,
			boolean water, boolean farm, boolean teen, boolean elder, boolean workshop, boolean square) {
		public Inputs(long time, boolean child, boolean adult, @Nullable Establishment.Kind keeps, boolean leader, boolean guard,
				boolean trader, boolean school, boolean tavern, boolean roadWork, double roll, float sociable, boolean festival, boolean deliver,
				boolean water, boolean farm) {
			this(time, child, adult, keeps, leader, guard, trader, school, tavern, roadWork, roll, sociable, festival, deliver, water, farm,
					false, false, false, false);
		}

		public Inputs(long time, boolean child, boolean adult, @Nullable Establishment.Kind keeps, boolean leader, boolean guard, boolean trader,
				boolean school, boolean tavern, boolean roadWork, double roll, float sociable) {
			this(time, child, adult, keeps, leader, guard, trader, school, tavern, roadWork, roll, sociable, false, false, false, false);
		}

		public Inputs(long time, boolean child, boolean adult, @Nullable Establishment.Kind keeps, boolean leader, boolean guard, boolean trader,
				boolean school, boolean tavern, boolean roadWork, double roll, float sociable, boolean festival) {
			this(time, child, adult, keeps, leader, guard, trader, school, tavern, roadWork, roll, sociable, festival, false, false, false);
		}

		public Inputs(long time, boolean child, boolean adult, @Nullable Establishment.Kind keeps, boolean leader, boolean guard, boolean trader,
				boolean school, boolean tavern, boolean roadWork, double roll, float sociable, boolean festival, boolean deliver, boolean water) {
			this(time, child, adult, keeps, leader, guard, trader, school, tavern, roadWork, roll, sociable, festival, deliver, water, false);
		}
	}

	private Duties() {
	}

	public static Duty duty(Inputs in) {
		long t = Math.floorMod(in.time(), 24000L);
		boolean work = t >= WORK_START && t < WORK_END;
		boolean evening = t >= EVENING_START && t < EVENING_END;
		if (in.festival() && t >= FESTIVAL_START && t < FESTIVAL_END) {
			// everyone to the square, but for the tavern keeper, who's never busier, and some of the watch
			if (in.keeps() == Establishment.Kind.TAVERN) {
				return Duty.KEEP;
			}
			if (in.guard() && in.roll() < 0.35) {
				return Duty.WATCH;
			}
			return in.roll() < 0.9 || in.child() ? Duty.FESTIVAL : Duty.NONE;
		}
		if (in.water() && !in.child() && t >= WATER_START && t < WATER_END && in.keeps() == null) {
			return Duty.WATER;
		}
		if (in.child()) {
			long lessonsEnd = in.teen() ? TEEN_LESSONS_END : SCHOOL_END;
			if (in.school() && t >= SCHOOL_START && t < lessonsEnd) {
				return Duty.SCHOOL;
			}
			if (in.teen() && in.workshop() && t >= TEEN_LESSONS_END && t < WORK_END) {
				return Duty.APPRENTICE;
			}
			if (!in.teen() && in.square() && t >= (in.school() ? SCHOOL_END : WORK_START) && t < PLAY_END && in.roll() < 0.75) {
				return Duty.PLAY;
			}
			return Duty.NONE;
		}
		if (in.keeps() == Establishment.Kind.TAVERN && (t >= MARKET_START && t < EVENING_END)) {
			return Duty.KEEP;
		}
		if (in.keeps() != null && work) {
			return Duty.KEEP;
		}
		if (in.leader() && t >= WORK_START && t < OFFICE_END) {
			return Duty.OFFICE;
		}
		if (in.guard() && t >= WORK_START && t < EVENING_END && (in.roll() < 0.6 || evening)) {
			return Duty.WATCH;
		}
		if (in.adult() && in.roadWork() && work && in.roll() < 0.7) {
			return Duty.BUILD;
		}
		if (in.adult() && in.deliver() && t >= DELIVER_START && t < DELIVER_END) {
			return Duty.DELIVER;
		}
		if (in.adult() && in.trader() && t >= MARKET_START && t < MARKET_END && in.roll() < 0.45) {
			return Duty.MARKET;
		}
		if (in.adult() && in.farm() && t >= WORK_START && t < DELIVER_START && in.roll() < 0.85) {
			return Duty.FARM;
		}
		if (in.adult() && in.workshop() && work && in.roll() < 0.9) {
			return Duty.WORK;
		}
		if (in.elder()) {
			if (in.school() && t >= SCHOOL_START && t < SCHOOL_END && in.roll() < 0.3) {
				return Duty.TEACH; // the old teach what they know
			}
			if (in.square() && t >= REST_START && t < PLAY_END && in.roll() < 0.7) {
				return Duty.REST;
			}
			if (in.tavern() && evening && in.roll() < 0.2 + 0.5 * in.sociable()) {
				return Duty.TAVERN; // and tell tales of an evening
			}
		}
		if (in.adult() && in.tavern() && evening && in.roll() < 0.15 + 0.5 * in.sociable()) {
			return Duty.TAVERN;
		}
		return Duty.NONE;
	}

	/** The kinds of building a villager of this trade works in, best first; empty if none. */
	public static java.util.List<akru.villagers.village.build.BuildingKind> workplaces(String profession) {
		String p = profession == null ? "" : profession.contains(":") ? profession.substring(profession.indexOf(':') + 1) : profession;
		return WORKPLACES.getOrDefault(p, java.util.List.of());
	}

	private static final Map<String, java.util.List<akru.villagers.village.build.BuildingKind>> WORKPLACES;

	static {
		WORKPLACES = Map.ofEntries(
				Map.entry("cleric", java.util.List.of(akru.villagers.village.build.BuildingKind.HEALER, akru.villagers.village.build.BuildingKind.SHRINE)),
				Map.entry("librarian", java.util.List.of(akru.villagers.village.build.BuildingKind.LIBRARY, akru.villagers.village.build.BuildingKind.SCHOOL)),
				Map.entry("cartographer", java.util.List.of(akru.villagers.village.build.BuildingKind.TOWN_HALL, akru.villagers.village.build.BuildingKind.LIBRARY)),
				Map.entry("fisherman", java.util.List.of(akru.villagers.village.build.BuildingKind.PORT, akru.villagers.village.build.BuildingKind.DOCK)),
				Map.entry("butcher", java.util.List.of(akru.villagers.village.build.BuildingKind.TAVERN)),
				Map.entry("mason", java.util.List.of(akru.villagers.village.build.BuildingKind.WORKSHOP)),
				Map.entry("toolsmith", java.util.List.of(akru.villagers.village.build.BuildingKind.WORKSHOP)),
				Map.entry("weaponsmith", java.util.List.of(akru.villagers.village.build.BuildingKind.WORKSHOP, akru.villagers.village.build.BuildingKind.WATCHTOWER)),
				Map.entry("armorer", java.util.List.of(akru.villagers.village.build.BuildingKind.WORKSHOP, akru.villagers.village.build.BuildingKind.WATCHTOWER)),
				Map.entry("fletcher", java.util.List.of(akru.villagers.village.build.BuildingKind.WORKSHOP)),
				Map.entry("leatherworker", java.util.List.of(akru.villagers.village.build.BuildingKind.WORKSHOP)),
				Map.entry("shepherd", java.util.List.of(akru.villagers.village.build.BuildingKind.WORKSHOP)));
	}

	/** What a villager of this profession carries to market, as an item id; null if they make nothing to sell. */
	@Nullable
	public static String wares(String profession) {
		String p = profession.contains(":") ? profession.substring(profession.indexOf(':') + 1) : profession;
		return WARES.get(p);
	}

	private static final Map<String, String> WARES = Map.ofEntries(
			Map.entry("farmer", "minecraft:bread"),
			Map.entry("fisherman", "minecraft:cod"),
			Map.entry("butcher", "minecraft:cooked_porkchop"),
			Map.entry("shepherd", "minecraft:white_wool"),
			Map.entry("fletcher", "minecraft:arrow"),
			Map.entry("leatherworker", "minecraft:leather"),
			Map.entry("toolsmith", "minecraft:iron_axe"),
			Map.entry("weaponsmith", "minecraft:iron_sword"),
			Map.entry("armorer", "minecraft:iron_helmet"),
			Map.entry("mason", "minecraft:bricks"),
			Map.entry("librarian", "minecraft:book"),
			Map.entry("cartographer", "minecraft:map"),
			Map.entry("cleric", "minecraft:glass_bottle"));

	/** A number 0..1 fixed for a villager and a day. */
	public static double roll(long seed, long day) {
		long h = seed * 0x9E3779B97F4A7C15L + day * 0xC2B2AE3D27D4EB4FL;
		h ^= h >>> 31;
		h *= 0xBF58476D1CE4E5B9L;
		h ^= h >>> 29;
		return (h >>> 11) / (double) (1L << 53);
	}
}
