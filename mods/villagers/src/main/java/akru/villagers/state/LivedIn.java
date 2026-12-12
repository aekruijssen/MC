package akru.villagers.state;

import akru.villagers.Villagers;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.village.Village;
import akru.villagers.village.VillageOrigin;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;

/**
 * New worlds start lived-in: a village generated in new land is given a past (families, leaders,
 * faith, guilds, its neighbours) a little while after it's first found, once its villagers have
 * been seen. Once per village; villages players built are left to make their own history.
 */
public final class LivedIn {
	/** How long after a village is found (in ticks) its past is invented: time for its villagers to be seen. */
	public static final int SETTLE_TICKS = 400;
	private static final Int2LongOpenHashMap FOUND = new Int2LongOpenHashMap();

	private LivedIn() {
	}

	/** Forget what was found (a new world, or the same ids in another). */
	public static void reset() {
		FOUND.clear();
	}

	/** True if this village should be given a past now. */
	public static boolean due(Village v, long found, long now) {
		return !v.storied && v.origin != VillageOrigin.PLAYER_BUILT && v.past.isEmpty()
				&& (v.society == null || "recorded".equals(v.society.origin)) && v.members.size() >= 2 && now - found >= SETTLE_TICKS;
	}

	/** Called now and then: gives one waiting village its past. */
	public static void tick(MinecraftServer server, WorldData data) {
		VillagersConfig c = VillagersConfig.get();
		if (!c.livedIn) {
			return;
		}
		long now = server.getTicks();
		for (Village v : data.villages()) {
			if (v.storied) {
				continue;
			}
			long found = FOUND.computeIfAbsent(v.id, k -> now);
			if (!due(v, found, now)) {
				if (v.origin == VillageOrigin.PLAYER_BUILT || !v.past.isEmpty()) {
					v.storied = true; // never: it makes its own history
				}
				continue;
			}
			ServerWorld world = server.getWorld(RegistryKey.of(RegistryKeys.WORLD, new Identifier(v.dimension)));
			if (world == null) {
				continue;
			}
			try {
				var r = StateService.generate(world, c.livedInYears, v.id, false, world.getSeed() ^ v.id * 0x9E3779B97F4A7C15L, true);
				Villagers.LOGGER.info("Gave {} its past: {}", v.name, String.join(" ", r.lines()));
			} catch (RuntimeException e) {
				Villagers.LOGGER.error("Couldn't give village {} its past", v.id, e);
			}
			v.storied = true;
			data.markDirty();
			return; // one a go
		}
	}
}
