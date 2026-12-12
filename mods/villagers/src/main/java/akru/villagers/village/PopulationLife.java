package akru.villagers.village;

import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.content.NameGenerator;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.core.event.HistoryRecorder;
import akru.villagers.core.event.VillagersEventType;
import akru.villagers.village.build.Building;
import akru.villagers.villager.GrowthLogic;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerMind;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestTypes;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Keeps villages going, in the record, whether or not their land is loaded: couples form, children
 * are born, settlers come. People born or come while no one is there are given their villagers when
 * the land next loads. See {@link Households} for the rules.
 */
public final class PopulationLife {
	/** Villagers made for waiting people at a time. */
	static final int EMBODY_AT_ONCE = 4;

	private PopulationLife() {
	}

	/** The day's courtships, births and settlers for one village. */
	public static void daily(@Nullable ServerWorld world, WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now, Random r) {
		if (v.center == null || !v.pendingRuin.isEmpty() && v.abandoned == null) {
			return; // (a sacked village has other things on its mind today)
		}
		double food = v.economy == null ? 20 : v.economy.foodDays();
		court(data, v, members, now, r);
		births(data, v, members, now, food, r);
		long day = VillageLife.dayIndex(now);
		if (day - v.lastSettlers >= Households.SETTLER_GAP_DAYS && r.nextDouble() < Households.settlerChance(members.size(), v.abandoned != null, food)) {
			settle(data, v, members, now, r);
			v.lastSettlers = day;
		}
		if (world != null) {
			embody(world, data, v, now);
		}
	}

	// ------------------------------------------------------------------ couples

	static void court(WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now, Random r) {
		List<VillagerProfile> single = new ArrayList<>();
		for (VillagerProfile p : members) {
			if (p.hasMind() && GrowthLogic.canPartner(p.lifeStage(now).stage()) && partner(data, p) == null) {
				single.add(p);
			}
		}
		for (VillagerProfile p : single) {
			if (partner(data, p) != null || r.nextDouble() >= Households.COURTSHIP_CHANCE) {
				continue;
			}
			VillagerProfile best = null;
			float bestLiking = Households.COURTSHIP_AFFINITY;
			for (VillagerProfile o : single) {
				if (o == p || partner(data, o) != null || related(p, o)) {
					continue;
				}
				Relationship rel = p.relationships.get(o.profileId);
				float liking = (rel == null ? 0 : rel.affinity) + r.nextFloat() * 20; // a chance meeting can be enough
				if (liking > bestLiking) {
					bestLiking = liking;
					best = o;
				}
			}
			if (best != null) {
				pair(data, v, p, best, now);
			}
		}
	}

	/** Two villagers become partners. */
	public static void pair(WorldData data, Village v, VillagerProfile a, VillagerProfile b, CalendarInstant now) {
		Relationship ab = a.relationships.getOrCreate(b.profileId, b.displayName());
		Relationship ba = b.relationships.getOrCreate(a.profileId, a.displayName());
		ab.tags.add(RelationTag.PARTNER);
		ba.tags.add(RelationTag.PARTNER);
		ab.affinity = Math.max(ab.affinity, 45);
		ba.affinity = Math.max(ba.affinity, 45);
		a.memories.add(Memories.of(MemoryType.FOUND_PARTNER, b.profileId, b.displayName(), now, "Became partners with " + b.displayName()));
		b.memories.add(Memories.of(MemoryType.FOUND_PARTNER, a.profileId, a.displayName(), now, "Became partners with " + a.displayName()));
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_PARTNERED, List.of(a.profileId, b.profileId), v.id,
				a.displayName() + " and " + b.displayName() + " became partners.");
		if (v.society != null && a.familyName != null && b.familyName != null && !a.familyName.equals(b.familyName)) {
			String ended = akru.villagers.village.society.Intrigue.wed(v.society, a.familyName, b.familyName, SocietyLife.date(now));
			if (ended != null) {
				v.addChronicle(SocietyLife.date(now) + "  " + ended);
			}
		}
		data.markDirty();
	}

	@Nullable
	public static VillagerProfile partner(WorldData data, VillagerProfile p) {
		for (var en : p.relationships.all().entrySet()) {
			if (en.getValue().tags.contains(RelationTag.PARTNER)) {
				VillagerProfile o = data.profile(en.getKey());
				if (o != null && o.isAlive()) {
					return o;
				}
			}
		}
		return null;
	}

	static boolean related(VillagerProfile a, VillagerProfile b) {
		Relationship rel = a.relationships.get(b.profileId);
		return rel != null && rel.isFamily() || a.parents.stream().anyMatch(b.parents::contains) || a.parents.contains(b.profileId)
				|| b.parents.contains(a.profileId);
	}

	// ------------------------------------------------------------------ children

	static void births(WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now, double food, Random r) {
		long today = VillageLife.dayIndex(now);
		List<VillagerProfile> born = new ArrayList<>();
		for (VillagerProfile a : members) {
			VillagerProfile b = partner(data, a);
			if (b == null || a.profileId.compareTo(b.profileId) > 0 || !b.isAlive() || b.villageId != v.id
					|| !fertile(a, now) || !fertile(b, now)) {
				continue;
			}
			int children = 0;
			long youngest = Long.MIN_VALUE;
			for (VillagerProfile c : members) {
				if (c.parents.contains(a.profileId) && c.birth != null) {
					children++;
					youngest = Math.max(youngest, VillageLife.dayIndex(c.birth));
				}
			}
			if (today - youngest < Households.BIRTH_GAP_DAYS) {
				continue;
			}
			if (r.nextDouble() < Households.birthChance(food, members.size() + born.size(), v.beds, children)) {
				born.add(child(data, v, List.of(a, b), now, r));
			}
		}
	}

	static boolean fertile(VillagerProfile p, CalendarInstant now) {
		LifeStage s = p.lifeStage(now).stage();
		return s == LifeStage.YOUNG_ADULT || s == LifeStage.ADULT;
	}

	/** A child born to the given parents, in the record; their villager comes when the land is loaded. */
	public static VillagerProfile child(WorldData data, Village v, List<VillagerProfile> parents, CalendarInstant now, Random r) {
		Culture culture = CultureRegistry.get(v.cultureId);
		VillagerProfile p = person(data, v, culture, now, r);
		p.bornObserved = true;
		p.birthVillageId = v.id;
		p.villagerType = parents.get(0).villagerType;
		for (VillagerProfile parent : parents) {
			p.parents.add(parent.profileId);
		}
		p.familyName = parents.get(0).familyName;
		VillagerMind.initialize(p, culture, parents, r, 1, now);
		VillagerMind.linkFamily(p, parents, data, now);
		List<UUID> subjects = new ArrayList<>();
		subjects.add(p.profileId);
		subjects.addAll(p.parents);
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_BORN, subjects, v.id, p.displayName() + " was born in " + v.name + " to "
				+ String.join(" and ", parents.stream().map(VillagerProfile::displayName).toList()) + ".");
		return p;
	}

	private static VillagerProfile person(WorldData data, Village v, Culture culture, CalendarInstant now, Random r) {
		VillagerProfile p = new VillagerProfile(UUID.randomUUID(), UUID.randomUUID());
		p.cultureId = culture.id();
		p.givenName = NameGenerator.pick(culture.givenNames(), r, "Villager");
		p.familyName = NameGenerator.pick(culture.familyNames(), r, "");
		p.birth = now;
		p.villageId = v.id;
		p.dimension = v.dimension;
		p.lastKnownPos = v.center;
		p.villagerType = typeFor(v);
		p.awaitingBody = true;
		p.status = ProfileStatus.ALIVE;
		data.putProfile(p);
		v.members.add(p.profileId);
		return p;
	}

	/** The villager type (plains, taiga...) most of the village has. */
	static String typeFor(Village v) {
		Culture c = CultureRegistry.get(v.cultureId);
		return c.villagerTypes() == null || c.villagerTypes().isEmpty() ? "minecraft:plains" : c.villagerTypes().get(0).toString();
	}

	// ------------------------------------------------------------------ settlers

	/** A party of settlers comes to live in the village. */
	public static List<VillagerProfile> settle(WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now, Random r) {
		Culture culture = CultureRegistry.get(v.cultureId);
		Households.Party party = Households.party(r);
		String today = akru.villagers.village.SocietyLife.date(now);
		List<VillagerProfile> adults = new ArrayList<>();
		List<VillagerProfile> came = new ArrayList<>();
		for (int i = 0; i < party.adults(); i++) {
			VillagerProfile p = person(data, v, culture, now, r);
			p.birth = now.minusSeasons(LifeStage.BABY.lengthSeasons() + LifeStage.CHILD.lengthSeasons() + LifeStage.TEENAGER.lengthSeasons() + r.nextDouble() * 12);
			if (party.couple() && i == 1) {
				p.familyName = adults.get(0).familyName;
			}
			VillagerMind.initialize(p, culture, List.of(), r, 1, now);
			adults.add(p);
			came.add(p);
		}
		if (party.couple()) {
			pair(data, v, adults.get(0), adults.get(1), now);
		}
		for (int i = 0; i < party.children(); i++) {
			VillagerProfile c = child(data, v, adults.subList(0, Math.min(2, adults.size())), now, r);
			c.birth = now.minusSeasons(r.nextDouble() * (LifeStage.BABY.lengthSeasons() + LifeStage.CHILD.lengthSeasons() + 2));
			c.bornObserved = false;
			c.birthVillageId = -1;
			came.add(c);
		}
		String names = String.join(", ", came.stream().map(VillagerProfile::displayName).toList());
		String why = members.isEmpty() ? (v.abandoned != null ? "to make a home among the ruins" : "to make a home in the empty village")
				: "to make a new start";
		for (VillagerProfile p : came) {
			p.addHistory(today + "  Came to " + v.name + " with " + (came.size() - 1) + " others, " + why + ".");
			if (p.hasMind()) {
				p.memories.add(Memories.of(MemoryType.ARRIVED, null, "", now, "Came to " + v.name));
			}
		}
		v.addChronicle(today + "  Settlers came " + why + ": " + names + ".");
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_JOINED_VILLAGE, came.stream().map(p -> p.profileId).toList(), v.id,
				"Settlers came to " + v.name + ": " + names + ".");
		data.markDirty();
		return came;
	}

	// ------------------------------------------------------------------ in the flesh

	/** Every so often: villages with people waiting for their villagers, whose land has just loaded. */
	public static void tick(net.minecraft.server.MinecraftServer server, WorldData data) {
		if (!akru.villagers.core.VillagersConfig.get().households) {
			return;
		}
		for (Village v : List.copyOf(data.villages())) {
			boolean waiting = false;
			for (UUID id : v.members) {
				VillagerProfile p = data.profile(id);
				if (p != null && p.awaitingBody && p.isAlive()) {
					waiting = true;
					break;
				}
			}
			ServerWorld world = waiting ? VillageLife.world(server, v) : null;
			if (world != null) {
				embody(world, data, v, data.calendar.now());
			}
		}
	}

	/** Makes villagers for the village's waiting people, if its land is loaded; and counts its beds. */
	public static int embody(ServerWorld world, WorldData data, Village v, CalendarInstant now) {
		if (!world.getChunkManager().isChunkLoaded(v.center.getX() >> 4, v.center.getZ() >> 4)) {
			return 0;
		}
		int radius = akru.villagers.core.VillagersConfig.get().villageRadius;
		v.beds = (int) world.getPointOfInterestStorage().count(t -> t.matchesKey(PointOfInterestTypes.HOME), v.center, radius,
				PointOfInterestStorage.OccupationStatus.ANY);
		int made = 0;
		for (UUID id : List.copyOf(v.members)) {
			VillagerProfile p = data.profile(id);
			if (p == null || !p.isAlive() || !p.awaitingBody || made >= EMBODY_AT_ONCE) {
				continue;
			}
			if (body(world, data, v, p, now) != null) {
				made++;
			}
		}
		return made;
	}

	/** A villager for a waiting person, at their home's door or the village's bell. */
	@Nullable
	static VillagerEntity body(ServerWorld world, WorldData data, Village v, VillagerProfile p, CalendarInstant now) {
		VillagerEntity e = EntityType.VILLAGER.create(world);
		if (e == null) {
			return null;
		}
		BlockPos at = home(world, v, p);
		e.setUuid(p.entityUuid);
		e.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, world.random.nextFloat() * 360f, 0);
		e.initialize(world, world.getLocalDifficulty(at), SpawnReason.EVENT, null, null);
		Identifier type = Identifier.tryParse(p.villagerType);
		if (type != null && Registries.VILLAGER_TYPE.containsId(type)) {
			e.setVillagerData(e.getVillagerData().withType(Registries.VILLAGER_TYPE.get(type)));
		}
		if (GrowthLogic.shouldBeVanillaBaby(p.lifeStage(now).stage())) {
			e.setBreedingAge(-24000);
		}
		p.awaitingBody = false;
		if (!world.spawnEntity(e)) {
			p.awaitingBody = true;
			return null;
		}
		VillagerTracker.process(world, e, data);
		data.markDirty();
		return e;
	}

	private static BlockPos home(ServerWorld world, Village v, VillagerProfile p) {
		BlockPos at = v.bells.isEmpty() ? v.center : v.bells.iterator().next();
		List<Building> houses = v.buildings.stream().filter(b -> b.kind == akru.villagers.village.build.BuildingKind.HOUSE).toList();
		if (!houses.isEmpty()) {
			int[] door = houses.get(Math.floorMod(p.profileId.hashCode(), houses.size())).door();
			at = new BlockPos(door[0], door[1], door[2]);
		}
		Random r = new Random(p.profileId.getMostSignificantBits());
		return world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at.add(r.nextInt(5) - 2, 0, r.nextInt(5) - 2));
	}
}
