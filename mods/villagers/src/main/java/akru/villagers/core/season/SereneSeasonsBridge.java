package akru.villagers.core.season;

import akru.villagers.Villagers;
import akru.villagers.core.calendar.Season;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Reads the current season from Serene Seasons, if it's installed, without a compile-time
 * dependency (accessed by reflection through its public API, {@code sereneseasons.api.season.SeasonHelper}).
 * <p>
 * Any failure disables the bridge with a log message instead of crashing; we then fall back to our
 * own calendar.
 * <p>
 * NOTE: written against Serene Seasons' documented API. Still to be verified against an actual
 * Fabric 1.20.1 build once we've confirmed which build to support (see PROJECT_PLAN §5.4).
 */
public final class SereneSeasonsBridge {
	public static final String MOD_ID = "sereneseasons";

	private boolean failed;
	private Method getSeasonState;

	public Optional<SeasonReading> read(World world) {
		if (failed) {
			return Optional.empty();
		}
		try {
			if (getSeasonState == null) {
				Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
				for (Method m : helper.getMethods()) {
					if (m.getName().equals("getSeasonState") && m.getParameterCount() == 1) {
						getSeasonState = m;
						break;
					}
				}
				if (getSeasonState == null) {
					throw new NoSuchMethodException("SeasonHelper.getSeasonState");
				}
			}
			Object state = getSeasonState.invoke(null, world);
			Object ssSeason = state.getClass().getMethod("getSeason").invoke(state);
			int seasonDuration = ((Number) call(state, "getSeasonDuration")).intValue();
			int dayDuration = ((Number) call(state, "getDayDuration")).intValue();
			int cycleTicks = ((Number) call(state, "getSeasonCycleTicks")).intValue();

			Season season = switch (((Enum<?>) ssSeason).name()) {
				case "SPRING" -> Season.SPRING;
				case "SUMMER" -> Season.SUMMER;
				case "AUTUMN", "FALL" -> Season.FALL;
				case "WINTER" -> Season.WINTER;
				default -> throw new IllegalStateException("Unknown Serene Seasons season " + ssSeason);
			};
			int seasonLength = Math.max(1, seasonDuration / Math.max(1, dayDuration));
			int day = 1 + (cycleTicks % Math.max(1, seasonDuration)) / Math.max(1, dayDuration);
			return Optional.of(new SeasonReading(season, Math.min(day, seasonLength), seasonLength));
		} catch (Throwable t) {
			failed = true;
			Villagers.LOGGER.error("Serene Seasons is installed but its season could not be read; falling back to the villagers calendar. Please report this.", t);
			return Optional.empty();
		}
	}

	private static Object call(Object target, String method) throws ReflectiveOperationException {
		Method m = target.getClass().getMethod(method);
		m.setAccessible(true);
		return m.invoke(target);
	}
}
