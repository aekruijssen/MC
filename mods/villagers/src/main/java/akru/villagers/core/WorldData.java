package akru.villagers.core;

import akru.villagers.Villagers;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.CalendarState;
import akru.villagers.core.event.VillagersEvent;
import akru.villagers.village.Village;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * All villagers-mod world data, saved with the world (stored on the overworld, covers all dimensions).
 * Versioned: bump {@link #DATA_VERSION} and add a step to {@link #migrate} when the format changes.
 */
public final class WorldData extends PersistentState {
	public static final String KEY = "villagers";
	public static final int DATA_VERSION = 2;

	public CalendarState calendar = new CalendarState(VillagersConfig.get().seasonLengthDays);

	private final Map<UUID, VillagerProfile> profiles = new LinkedHashMap<>();
	private final Map<UUID, UUID> profileByEntity = new HashMap<>();
	private final Map<Integer, Village> villages = new LinkedHashMap<>();
	private int nextVillageId = 1;
	private final Deque<VillagersEvent> events = new ArrayDeque<>();
	/** The world above the villages: the map, relations, regions, news (Phase 3). */
	public akru.villagers.world.WorldState world = new akru.villagers.world.WorldState();

	public static WorldData get(MinecraftServer server) {
		return server.getOverworld().getPersistentStateManager().getOrCreate(WorldData::fromNbt, WorldData::new, KEY);
	}

	// --- profiles ---

	@Nullable
	public VillagerProfile profileByEntity(UUID entityUuid) {
		UUID pid = profileByEntity.get(entityUuid);
		return pid == null ? null : profiles.get(pid);
	}

	@Nullable
	public VillagerProfile profile(UUID profileId) {
		return profiles.get(profileId);
	}

	public Collection<VillagerProfile> profiles() {
		return profiles.values();
	}

	public void putProfile(VillagerProfile p) {
		profiles.put(p.profileId, p);
		profileByEntity.put(p.entityUuid, p.profileId);
		markDirty();
	}

	/** Forget a profile entirely (used to replace generated history). */
	public void removeProfile(VillagerProfile p) {
		profiles.remove(p.profileId);
		profileByEntity.remove(p.entityUuid);
		markDirty();
	}

	/** The profile now belongs to a different entity (zombie conversion, curing). */
	public void rekeyProfile(VillagerProfile p, UUID newEntityUuid) {
		profileByEntity.remove(p.entityUuid);
		p.entityUuid = newEntityUuid;
		profileByEntity.put(newEntityUuid, p.profileId);
		markDirty();
	}

	// --- villages ---

	public Collection<Village> villages() {
		return villages.values();
	}

	@Nullable
	public Village village(int id) {
		return villages.get(id);
	}

	/** Forget a village entirely (its people stay recorded, without a village). Used by tests and repairs. */
	public void removeVillage(int id) {
		Village v = villages.remove(id);
		if (v != null) {
			for (VillagerProfile p : profiles.values()) {
				if (p.villageId == id) {
					p.villageId = -1;
				}
			}
			world.remove(id);
			markDirty();
		}
	}

	public Village newVillage() {
		Village v = new Village(nextVillageId++);
		villages.put(v.id, v);
		markDirty();
		return v;
	}

	// --- events ---

	public void recordEvent(VillagersEvent e) {
		events.addLast(e);
		while (events.size() > VillagersConfig.get().maxWorldEvents) {
			events.removeFirst();
		}
		markDirty();
	}

	public Collection<VillagersEvent> events() {
		return events;
	}

	/** Villagers whose people have gone to live elsewhere while their land wasn't loaded: removed when it is. */
	public final java.util.Set<UUID> departed = new java.util.HashSet<>();

	// --- persistence ---

	@Override
	public NbtCompound writeNbt(NbtCompound nbt) {
		nbt.putInt("dataVersion", DATA_VERSION);
		NbtCompound cal = VillagerProfile.instantToNbt(calendar.now());
		cal.putLong("lastWorldDay", calendar.lastWorldDay());
		nbt.put("calendar", cal);

		NbtList p = new NbtList();
		for (VillagerProfile profile : profiles.values()) {
			p.add(profile.toNbt());
		}
		nbt.put("profiles", p);

		NbtList v = new NbtList();
		for (Village village : villages.values()) {
			v.add(village.toNbt());
		}
		nbt.put("villages", v);
		nbt.putInt("nextVillageId", nextVillageId);

		NbtList e = new NbtList();
		for (VillagersEvent event : events) {
			e.add(event.toNbt());
		}
		nbt.put("events", e);
		LongStrings.put(nbt, "world", world.toJson());
		NbtList gone = new NbtList();
		for (UUID id : departed) {
			gone.add(net.minecraft.nbt.NbtString.of(id.toString()));
		}
		nbt.put("departed", gone);
		return nbt;
	}

	public static WorldData fromNbt(NbtCompound nbt) {
		WorldData data = new WorldData();
		int version = nbt.getInt("dataVersion");
		if (version > DATA_VERSION) {
			Villagers.LOGGER.warn("Villagers world data is from a newer mod version ({} > {}); some data may be lost.", version, DATA_VERSION);
		}
		migrate(nbt, version);

		NbtCompound cal = nbt.getCompound("calendar");
		if (!cal.isEmpty()) {
			CalendarInstant now = VillagerProfile.instantFromNbt(cal);
			data.calendar = new CalendarState(now, cal.getLong("lastWorldDay"));
		}
		for (NbtElement el : nbt.getList("profiles", NbtElement.COMPOUND_TYPE)) {
			try {
				VillagerProfile p = VillagerProfile.fromNbt((NbtCompound) el);
				data.profiles.put(p.profileId, p);
				data.profileByEntity.put(p.entityUuid, p.profileId);
			} catch (Exception ex) {
				Villagers.LOGGER.error("Skipping unreadable villager profile", ex);
			}
		}
		for (NbtElement el : nbt.getList("villages", NbtElement.COMPOUND_TYPE)) {
			try {
				Village v = Village.fromNbt((NbtCompound) el);
				data.villages.put(v.id, v);
			} catch (Exception ex) {
				Villagers.LOGGER.error("Skipping unreadable village", ex);
			}
		}
		data.nextVillageId = Math.max(nbt.getInt("nextVillageId"), data.villages.keySet().stream().mapToInt(i -> i + 1).max().orElse(1));
		for (NbtElement el : nbt.getList("events", NbtElement.COMPOUND_TYPE)) {
			VillagersEvent e = VillagersEvent.fromNbt((NbtCompound) el);
			if (e != null) {
				data.events.addLast(e);
			}
		}
		for (NbtElement el : nbt.getList("departed", NbtElement.STRING_TYPE)) {
			try {
				data.departed.add(UUID.fromString(el.asString()));
			} catch (IllegalArgumentException ignored) {
				// not a villager's id
			}
		}
		if (nbt.contains("world")) {
			try {
				data.world = akru.villagers.world.WorldState.fromJson(LongStrings.get(nbt, "world"));
			} catch (Exception ex) {
				Villagers.LOGGER.error("The world map couldn't be read; it will be drawn again", ex);
			}
		}
		return data;
	}

	/** Upgrade older save formats in place. Version 0 = no data yet. */
	private static void migrate(NbtCompound nbt, int fromVersion) {
		// 1 -> 2 (Phase 1): profiles gain a "mind" (personality, traits, needs, skills, relationships,
		// memories, goals). Nothing to convert: profiles without one get a mind generated the next
		// time their villager is processed (VillagerMind.initialize), when the world seed is available.
	}
}
