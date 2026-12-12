package akru.villagers.villager;

import akru.villagers.Villagers;
import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.content.NameGenerator;
import akru.villagers.core.SeededRandom;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.event.HistoryRecorder;
import akru.villagers.core.event.VillagersEventType;
import akru.villagers.village.Village;
import akru.villagers.village.VillageDetector;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.Relationship;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps villager profiles in step with villager entities: records new villagers (born or
 * pre-existing), assigns them to villages, keeps nameplates and cached info up to date, and handles
 * death and conversion.
 * <p>
 * Work is spread over ticks: every {@link VillagersConfig#scanIntervalTicks} the loaded villagers are
 * queued, then processed {@link VillagersConfig#villagersPerTick} at a time.
 */
public final class VillagerTracker {
	/** child entity UUID -> parent entity UUIDs, filled by VillagerEntityMixin when a baby is made. */
	private static final Map<UUID, List<UUID>> PENDING_BIRTHS = new ConcurrentHashMap<>();
	private static final Deque<Queued> QUEUE = new ArrayDeque<>();
	private static long ticks;

	private record Queued(ServerWorld world, UUID entity) {
	}

	private VillagerTracker() {
	}

	public static void onChildCreated(VillagerEntity parent, Entity otherParent, VillagerEntity child) {
		List<UUID> parents = new ArrayList<>();
		parents.add(parent.getUuid());
		if (otherParent != null) {
			parents.add(otherParent.getUuid());
		}
		PENDING_BIRTHS.put(child.getUuid(), parents);
	}

	public static void onEntityLoad(Entity entity, ServerWorld world) {
		if (entity instanceof VillagerEntity) {
			QUEUE.addLast(new Queued(world, entity.getUuid()));
		}
	}

	/** Queue every loaded villager for processing now. */
	public static void queueAll(MinecraftServer server) {
		for (ServerWorld world : server.getWorlds()) {
			for (VillagerEntity v : world.getEntitiesByType(EntityType.VILLAGER, e -> e.isAlive())) {
				QUEUE.addLast(new Queued(world, v.getUuid()));
			}
		}
	}

	public static void tick(MinecraftServer server) {
		ticks++;
		VillagersConfig config = VillagersConfig.get();
		if (ticks % config.scanIntervalTicks == 0 && QUEUE.isEmpty()) {
			queueAll(server);
		}
		WorldData data = WorldData.get(server);
		for (int i = 0; i < config.villagersPerTick && !QUEUE.isEmpty(); i++) {
			Queued q = QUEUE.pollFirst();
			Entity e = q.world().getEntity(q.entity());
			if (e instanceof VillagerEntity villager && villager.isAlive()) {
				try {
					process(q.world(), villager, data);
				} catch (Exception ex) {
					// never let one bad villager break the game or the rest of the scan
					Villagers.LOGGER.error("Error while updating villager {}", q.entity(), ex);
				}
			}
		}
	}

	/** Make sure a villager has a profile and that it's up to date. Returns the profile. */
	public static VillagerProfile process(ServerWorld world, VillagerEntity villager, WorldData data) {
		if (data.departed.remove(villager.getUuid())) {
			// their person went to live elsewhere while this land wasn't loaded
			villager.discard();
			data.markDirty();
			return null;
		}
		VillagerProfile profile = data.profileByEntity(villager.getUuid());
		Identifier type = Registries.VILLAGER_TYPE.getId(villager.getVillagerData().getType());
		Culture typeCulture = CultureRegistry.forVillagerType(type);

		if (profile == null) {
			Village village = VillageDetector.assign(world, villager, data, typeCulture);
			profile = create(world, villager, data, village, typeCulture);
		} else if (profile.isAlive()) {
			Culture culture = CultureRegistry.get(profile.cultureId);
			Village village = VillageDetector.assign(world, villager, data, culture);
			if (village != null || data.village(profile.villageId) == null) {
				// (out of sight of any village - led off by a player, say - they still belong to their own)
				moveTo(profile, village, data);
			}
		} else if (profile.status == ProfileStatus.DEAD || profile.status == ProfileStatus.MOVED_AWAY) {
			// they died (in a raid, say) or moved away while their land wasn't loaded: the world catches up with the record
			villager.discard();
			return profile;
		}

		profile.profession = Registries.VILLAGER_PROFESSION.getId(villager.getVillagerData().getProfession()).toString();
		profile.villagerType = type.toString();
		profile.dimension = world.getRegistryKey().getValue().toString();
		profile.lastKnownPos = villager.getBlockPos();
		if (!profile.hasMind()) {
			// recorded before Phase 1 (or just created): give them a personality, traits, skills and goals
			List<VillagerProfile> parents = profile.parents.stream().map(data::profile).filter(x -> x != null).toList();
			VillagerMind.initialize(profile, CultureRegistry.get(profile.cultureId), parents,
					SeededRandom.of(world.getSeed(), profile.entityUuid, "mind"), villager.getVillagerData().getLevel(), data.calendar.now());
			if (profile.bornObserved) {
				VillagerMind.linkFamily(profile, parents, data, data.calendar.now());
			}
		}
		syncNameplate(villager, profile, data);
		data.markDirty();
		if (profile.isAlive() && VillagersConfig.get().simulateVillagers) {
			VillagerSimulation.update(world, villager, profile, data);
		}
		return profile;
	}

	private static VillagerProfile create(ServerWorld world, VillagerEntity villager, WorldData data, Village village, Culture typeCulture) {
		UUID entityId = villager.getUuid();
		Culture culture = village != null ? CultureRegistry.get(village.cultureId) : typeCulture;
		Random random = SeededRandom.of(world.getSeed(), entityId, "profile");
		CalendarInstant now = data.calendar.now();

		VillagerProfile p = new VillagerProfile(UUID.randomUUID(), entityId);
		p.cultureId = culture.id();
		p.profession = Registries.VILLAGER_PROFESSION.getId(villager.getVillagerData().getProfession()).toString();
		p.givenName = NameGenerator.pick(culture.givenNames(), random, "Villager");

		List<UUID> parentEntities = PENDING_BIRTHS.remove(entityId);
		if (parentEntities != null) {
			// born just now
			p.bornObserved = true;
			p.birth = now;
			for (UUID parentEntity : parentEntities) {
				VillagerProfile parent = data.profileByEntity(parentEntity);
				if (parent != null) {
					p.parents.add(parent.profileId);
				}
			}
			VillagerProfile firstParent = p.parents.isEmpty() ? null : data.profile(p.parents.get(0));
			p.familyName = firstParent != null ? firstParent.familyName : NameGenerator.pick(culture.familyNames(), random, "");
		} else {
			// already existed before we started tracking it: give it a plausible birthdate
			p.bornObserved = false;
			p.familyName = NameGenerator.pick(culture.familyNames(), random, "");
			p.birth = now.minusSeasons(InitialAge.seasonsLived(villager.isBaby(), random));
		}
		if (village != null) {
			p.villageId = village.id;
			p.birthVillageId = p.bornObserved ? village.id : -1;
			village.members.add(p.profileId);
		}
		// a name given with a name tag before we knew this villager becomes their nickname
		if (villager.hasCustomName()) {
			p.nickname = villager.getCustomName().getString();
			p.lastNameplate = p.nickname;
		}
		data.putProfile(p);

		int villageId = village != null ? village.id : -1;
		String where = village != null ? " in " + village.name : "";
		if (p.bornObserved) {
			List<String> parentNames = p.parents.stream().map(data::profile).filter(x -> x != null).map(VillagerProfile::displayName).toList();
			String to = parentNames.isEmpty() ? "" : " to " + String.join(" and ", parentNames);
			List<UUID> subjects = new ArrayList<>();
			subjects.add(p.profileId);
			subjects.addAll(p.parents);
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_BORN, subjects, villageId, p.displayName() + " was born" + where + to + ".");
		} else {
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_RECORDED, List.of(p.profileId), villageId, p.displayName() + " was first recorded" + where + ".");
		}
		return p;
	}

	private static void moveTo(VillagerProfile p, Village village, WorldData data) {
		int newId = village != null ? village.id : -1;
		if (newId == p.villageId) {
			if (village != null) {
				village.members.add(p.profileId);
			}
			return;
		}
		Village old = data.village(p.villageId);
		if (old != null) {
			old.members.remove(p.profileId);
		}
		p.villageId = newId;
		if (village != null) {
			village.members.add(p.profileId);
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_JOINED_VILLAGE, List.of(p.profileId), village.id,
					p.displayName() + " settled in " + village.name + ".");
		}
	}

	/** Shows the villager's name on its nameplate, while respecting names given with a name tag. */
	private static void syncNameplate(VillagerEntity villager, VillagerProfile p, WorldData data) {
		VillagersConfig config = VillagersConfig.get();
		String current = villager.hasCustomName() ? villager.getCustomName().getString() : null;
		NameplateLogic.Decision d = NameplateLogic.decide(current, p.lastNameplate, p.nickname, p.displayName(), config.showNameplates);

		if (d.newNickname() != null) {
			String old = p.displayName();
			p.nickname = d.newNickname();
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_RENAMED, List.of(p.profileId), p.villageId,
					old + " is now known as " + p.nickname + ".");
		}
		switch (d.action()) {
			case SET -> villager.setCustomName(Text.literal(d.name()));
			case CLEAR -> villager.setCustomName(null);
			case KEEP -> {
			}
		}
		p.lastNameplate = d.lastNameplate();
		if (config.showNameplates && villager.isCustomNameVisible() != config.nameplatesAlwaysVisible) {
			villager.setCustomNameVisible(config.nameplatesAlwaysVisible);
		}
	}

	public static void onDeath(VillagerEntity villager, DamageSource source, MinecraftServer server) {
		WorldData data = WorldData.get(server);
		VillagerProfile p = data.profileByEntity(villager.getUuid());
		if (p == null || !p.isAlive()) {
			return;
		}
		recordDeath(data, p, source.getDeathMessage(villager).getString(), villager.getBlockPos(),
				source.getAttacker() instanceof net.minecraft.entity.mob.Monster);
		VillagerHooks.onKilled(villager, p, source, data);
	}

	/** Mark a villager dead, remove them from their village, record it, and let their loved ones grieve. */
	public static void recordDeath(WorldData data, VillagerProfile p, String cause, net.minecraft.util.math.BlockPos pos) {
		recordDeath(data, p, cause, pos, false);
	}

	/** {@code byMonster}: killed by a monster (the village remembers it as an attack). */
	public static void recordDeath(WorldData data, VillagerProfile p, String cause, net.minecraft.util.math.BlockPos pos, boolean byMonster) {
		p.status = ProfileStatus.DEAD;
		p.death = data.calendar.now();
		p.deathCause = cause;
		p.lastKnownPos = pos;
		Village v = data.village(p.villageId);
		if (v != null) {
			v.members.remove(p.profileId);
		}
		data.markDirty();
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_DIED, List.of(p.profileId), p.villageId, cause + ".");
		akru.villagers.village.SocietyUpkeep.onDeath(data, p, "died", byMonster);
		grieve(data, p, p.displayName() + " died");
		// the village hears the news
		akru.villagers.villager.knowledge.Fact news = akru.villagers.villager.knowledge.Rumours.rumour("death:" + p.profileId, cause, data.calendar.now());
		if (v != null) {
			for (UUID id : v.members) {
				akru.villagers.villager.knowledge.Rumours.tell(data.profile(id), news);
			}
		}
	}

	/** Relatives and friends of {@code lost} remember the loss. */
	static void grieve(WorldData data, VillagerProfile lost, String text) {
		for (VillagerProfile other : data.profiles()) {
			if (other == lost || !other.isAlive() || !other.hasMind()) {
				continue;
			}
			Relationship r = other.relationships.get(lost.profileId);
			if (r == null) {
				continue;
			}
			if (r.isFamily()) {
				other.memories.add(Memories.of(MemoryType.RELATIVE_DIED, lost.profileId, lost.displayName(), data.calendar.now(), text));
			} else if (r.isFriend()) {
				other.memories.add(Memories.of(MemoryType.FRIEND_DIED, lost.profileId, lost.displayName(), data.calendar.now(), text));
			}
		}
	}

	public static void onConversion(MobEntity previous, MobEntity converted, MinecraftServer server) {
		WorldData data = WorldData.get(server);
		if (previous instanceof VillagerEntity) {
			VillagerProfile p = data.profileByEntity(previous.getUuid());
			if (p == null) {
				return;
			}
			boolean zombie = converted instanceof ZombieVillagerEntity;
			p.status = zombie ? ProfileStatus.ZOMBIFIED : ProfileStatus.TRANSFORMED;
			data.rekeyProfile(p, converted.getUuid());
			Village v = data.village(p.villageId);
			if (v != null) {
				v.members.remove(p.profileId);
			}
			String what = zombie ? "was turned into a zombie villager" : "was transformed into a " + converted.getType().getName().getString().toLowerCase();
			if (p.hasMind()) {
				p.memories.add(Memories.of(MemoryType.ZOMBIFIED, null, "", data.calendar.now(), "Was turned into a zombie"));
			}
			grieve(data, p, p.displayName() + " " + what);
			HistoryRecorder.post(data, zombie ? VillagersEventType.VILLAGER_ZOMBIFIED : VillagersEventType.VILLAGER_DIED,
					List.of(p.profileId), p.villageId, p.displayName() + " " + what + ".");
		} else if (previous instanceof ZombieVillagerEntity && converted instanceof VillagerEntity) {
			VillagerProfile p = data.profileByEntity(previous.getUuid());
			if (p == null) {
				return; // a zombie villager we never knew as a villager: recorded as new on the next scan
			}
			p.status = ProfileStatus.ALIVE;
			data.rekeyProfile(p, converted.getUuid());
			if (p.hasMind()) {
				p.memories.add(Memories.of(MemoryType.CURED, null, "", data.calendar.now(), "Was cured of zombification"));
			}
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_CURED, List.of(p.profileId), p.villageId, p.displayName() + " was cured of zombification.");
		}
	}
}
