package akru.villagers.core.season;

import akru.villagers.Villagers;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.CalendarState;
import akru.villagers.core.calendar.Season;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.world.ServerWorld;

import java.util.Optional;

/**
 * The one place every system asks about the date and season. Nothing else talks to Serene Seasons
 * directly.
 * <ul>
 *   <li>Without Serene Seasons: our own calendar follows the overworld day counter, with
 *       {@link VillagersConfig#seasonLengthDays} days per season.</li>
 *   <li>With Serene Seasons: its settings win. Season, day and season length are read from it and our
 *       calendar aligns to them, while still adding what it doesn't track (years, dates, ageing).</li>
 * </ul>
 */
public final class SeasonService {
	private static final SereneSeasonsBridge SERENE = new SereneSeasonsBridge();
	private static boolean sereneInstalled;

	private SeasonService() {
	}

	public static void init() {
		sereneInstalled = FabricLoader.getInstance().isModLoaded(SereneSeasonsBridge.MOD_ID);
		if (sereneInstalled) {
			Villagers.LOGGER.info("Serene Seasons detected: season length and season state follow Serene Seasons' settings.");
		}
	}

	/** True while Serene Seasons is installed and readable (its settings are in control). */
	public static boolean isSereneSeasonsActive(ServerWorld overworld) {
		return sereneInstalled && SERENE.read(overworld).isPresent();
	}

	/** Current season length in days (from Serene Seasons if active, else our config). */
	public static int seasonLength(ServerWorld overworld) {
		return readExternal(overworld).map(SeasonReading::seasonLengthDays).orElse(VillagersConfig.get().seasonLengthDays);
	}

	/** Advance/align the calendar for this tick. Call with the overworld. */
	public static void tick(ServerWorld overworld, CalendarState calendar, CalendarState.DayListener listener) {
		Optional<SeasonReading> external = readExternal(overworld);
		if (external.isPresent()) {
			SeasonReading r = external.get();
			calendar.alignTo(r.season(), r.dayOfSeason(), r.seasonLengthDays(), listener);
		} else {
			long worldDay = overworld.getTimeOfDay() / 24000L;
			calendar.syncToWorldDay(worldDay, VillagersConfig.get().seasonLengthDays, listener);
		}
	}

	public static Season currentSeason(CalendarState calendar) {
		return calendar.now().season();
	}

	public static CalendarInstant now(CalendarState calendar) {
		return calendar.now();
	}

	private static Optional<SeasonReading> readExternal(ServerWorld overworld) {
		return sereneInstalled ? SERENE.read(overworld) : Optional.empty();
	}
}
