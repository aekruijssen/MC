package akru.villagers.core.event;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.village.Village;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.server.MinecraftServer;

import java.util.List;
import java.util.UUID;

/** Creates events and turns them into the world log, village chronicles and villager life histories. */
public final class HistoryRecorder {
	private static MinecraftServer server;

	private HistoryRecorder() {
	}

	public static void init() {
		VillagersEventBus.subscribe(HistoryRecorder::record);
	}

	public static void setServer(MinecraftServer s) {
		server = s;
	}

	/** Create and post an event dated now. */
	public static void post(WorldData data, VillagersEventType type, List<UUID> subjects, int villageId, String text) {
		VillagersEventBus.post(new VillagersEvent(type, data.calendar.now(), subjects, villageId, text));
	}

	private static void record(VillagersEvent e) {
		if (server == null) {
			return;
		}
		WorldData data = WorldData.get(server);
		data.recordEvent(e);
		String line = e.when().toDate(VillagersConfig.get().startingYear).format() + "  " + e.text();
		if (e.type().isChronicleWorthy() && e.villageId() >= 0) {
			Village v = data.village(e.villageId());
			if (v != null) {
				v.addChronicle(line);
			}
		}
		for (UUID id : e.subjects()) {
			VillagerProfile p = data.profile(id);
			if (p != null) {
				p.addHistory(line);
			}
		}
		data.markDirty();
	}
}
