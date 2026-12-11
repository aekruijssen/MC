package akru.villagers.state;

import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarDate;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.village.Village;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerMind;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.knowledge.Fact;
import akru.villagers.villager.knowledge.FactKind;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.skills.Skills;
import akru.villagers.villager.social.Memory;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Puts a {@link Scenario} into the world: binds its villages to real villages and its living people
 * to real villagers, creates records for the dead and departed, and fills in families, pasts,
 * relationships, memories and knowledge.
 */
public final class ScenarioApplier {
	private ScenarioApplier() {
	}

	public record Result(int villages, int bound, int spawned, int created, List<String> notes) {
	}

	public static Result apply(ServerWorld world, Scenario s, BlockPos anchor, boolean spawnMissing) {
		WorldData data = WorldData.get(world.getServer());
		List<String> notes = new ArrayList<>();
		if (s.version > Scenario.FORMAT_VERSION) {
			notes.add("This file is from a newer version (" + s.version + "); some parts may be ignored.");
		}
		int[] counts = new int[4]; // villages, bound, spawned, created
		Set<Integer> usedVillages = new HashSet<>();
		Map<String, VillagerProfile> byKey = new HashMap<>();
		Map<VillagerProfile, Scenario.Person> touched = new HashMap<>();
		Map<VillagerProfile, Village> homeOf = new HashMap<>();
		Map<Village, Scenario.ScenarioVillage> societies = new java.util.LinkedHashMap<>();
		Map<String, Integer> villageByKey = new HashMap<>();

		// pass 1: villages and who is who
		for (Scenario.ScenarioVillage sv : s.villages) {
			Village v = bindVillage(data, sv, world, anchor, usedVillages);
			if (v == null) {
				notes.add("No village found for " + (sv.name != null ? sv.name : sv.key) + "; skipped.");
				continue;
			}
			usedVillages.add(v.id);
			counts[0]++;
			if (sv.key != null) {
				villageByKey.put(sv.key, v.id);
			}
			villageFields(v, sv, data);
			if (sv.economy != null) {
				v.economy = akru.villagers.village.economy.Economy.fromJson(akru.villagers.village.economy.Economy.GSON.toJson(sv.economy));
				v.economy.lastDay = akru.villagers.village.VillageLife.dayIndex(data.calendar.now());
			}
			if (sv.project != null && sv.project.kind != null) {
				v.project = ScenarioIO.GSON.fromJson(ScenarioIO.GSON.toJson(sv.project), akru.villagers.village.build.Project.class);
			}
			if (sv.heraldry != null && sv.heraldry.layers != null && !sv.heraldry.layers.isEmpty()) {
				v.heraldry = sv.heraldry;
			}
			if (sv.society != null) {
				societies.put(v, sv);
			}
			Set<UUID> boundHere = new HashSet<>();
			for (Scenario.Person person : sv.people) {
				VillagerProfile p = bindPerson(world, data, v, person, boundHere, spawnMissing, counts, notes);
				if (p != null) {
					byKey.put(person.key, p);
					touched.put(p, person);
					homeOf.put(p, v);
					boundHere.add(p.profileId);
				}
			}
		}

		// societies: person keys become profile ids
		for (Map.Entry<Village, Scenario.ScenarioVillage> e : societies.entrySet()) {
			akru.villagers.village.society.Society society = e.getValue().society.copy();
			society.remap(key -> {
				VillagerProfile p = byKey.get(key);
				if (p != null) {
					return p.profileId.toString();
				}
				try {
					return UUID.fromString(key).toString();
				} catch (IllegalArgumentException ex) {
					return null;
				}
			});
			if (society.origin == null) {
				society.origin = "loaded";
			}
			e.getKey().society = society;
		}

		// pass 2: everything about each person (parents first, so inheritance works)
		List<VillagerProfile> order = new ArrayList<>(touched.keySet());
		order.sort(Comparator.comparing(p -> parseOr(touched.get(p).born, data, p.birth).asSeasons()));
		for (VillagerProfile p : order) {
			fill(world, data, p, touched.get(p), homeOf.get(p), byKey);
		}
		// pass 3: family ties from parent links
		linkFamilies(touched, byKey, data);
		// the world: how the villages stand with each other, regions, the world's history
		if (s.world != null) {
			try {
				notes.addAll(akru.villagers.world.WorldSection.fromJson(s.world).apply(data.world, villageByKey::get,
						akru.villagers.village.VillageLife.dayIndex(data.calendar.now())));
			} catch (RuntimeException ex) {
				notes.add("The world section couldn't be read: " + ex.getMessage());
			}
		}
		VillagerTracker.queueAll(world.getServer());
		data.markDirty();
		return new Result(counts[0], counts[1], counts[2], counts[3], notes);
	}

	@Nullable
	private static Village bindVillage(WorldData data, Scenario.ScenarioVillage sv, ServerWorld world, BlockPos anchor, Set<Integer> used) {
		if (sv.bindVillage != null) {
			Village v = data.village(sv.bindVillage);
			if (v != null && !used.contains(v.id)) {
				return v;
			}
		}
		String dim = world.getRegistryKey().getValue().toString();
		if (sv.at != null) {
			return placeVillage(data, sv, world, anchor.add(sv.at.x, 0, sv.at.z), used);
		}
		Village best = null;
		double bestD = Double.MAX_VALUE;
		for (Village v : data.villages()) {
			if (used.contains(v.id) || !v.dimension.equals(dim)) {
				continue;
			}
			double d = v.center.getSquaredDistance(anchor);
			if (d < bestD) {
				bestD = d;
				best = v;
			}
		}
		return best;
	}

	/** The village at {@code target}, or a new one there (a player-built settlement with a bell at its centre). */
	private static Village placeVillage(WorldData data, Scenario.ScenarioVillage sv, ServerWorld world, BlockPos target, Set<Integer> used) {
		String dim = world.getRegistryKey().getValue().toString();
		int radius = akru.villagers.core.VillagersConfig.get().villageRadius;
		for (Village v : data.villages()) {
			if (!used.contains(v.id) && v.isNear(dim, target, radius)) {
				return v;
			}
		}
		world.getChunk(target.getX() >> 4, target.getZ() >> 4); // the land must be there to find the ground
		BlockPos ground = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, target);
		Village v = data.newVillage();
		v.name = sv.name != null && !sv.name.isBlank() ? sv.name : "Village " + v.id;
		v.cultureId = sv.culture != null && Identifier.tryParse(sv.culture) != null ? Identifier.tryParse(sv.culture) : akru.villagers.content.CultureRegistry.FALLBACK;
		v.dimension = dim;
		v.center = ground;
		v.origin = akru.villagers.village.VillageOrigin.PLAYER_BUILT;
		v.recordedOn = data.calendar.now();
		if (world.getBlockState(ground).isReplaceable() && world.getFluidState(ground).isEmpty()) {
			world.setBlockState(ground, net.minecraft.block.Blocks.BELL.getDefaultState());
		}
		v.bells.add(ground);
		v.addChronicle(akru.villagers.net.Views.date(data.calendar.now()) + "  " + v.name + " was founded (from a state file).");
		return v;
	}

	private static void villageFields(Village v, Scenario.ScenarioVillage sv, WorldData data) {
		if (sv.name != null && !sv.name.isBlank()) {
			v.name = sv.name;
		}
		if (sv.culture != null) {
			Identifier id = Identifier.tryParse(sv.culture);
			if (id != null) {
				v.cultureId = id;
			}
		}
		if (sv.founded != null) {
			v.founded = parseOr(sv.founded, data, null);
		}
		v.past.clear();
		v.past.addAll(sv.past);
		if (!sv.chronicle.isEmpty()) {
			v.chronicle.clear();
			v.chronicle.addAll(sv.chronicle);
		}
		for (Map.Entry<String, Integer> e : sv.population.entrySet()) {
			try {
				v.populationHistory.put(Integer.parseInt(e.getKey()), e.getValue());
			} catch (NumberFormatException ignored) {
				// skip
			}
		}
	}

	@Nullable
	private static VillagerProfile bindPerson(ServerWorld world, WorldData data, Village v, Scenario.Person person, Set<UUID> boundHere,
			boolean spawnMissing, int[] counts, List<String> notes) {
		if (person.profile != null) {
			try {
				VillagerProfile p = data.profile(UUID.fromString(person.profile));
				if (p != null) {
					counts[1]++;
					return p;
				}
			} catch (IllegalArgumentException ignored) {
				// not a UUID: treat as unbound
			}
		}
		if (person.isAlive()) {
			// the unbound living member closest in age
			CalendarInstant born = parseOr(person.born, data, data.calendar.now());
			VillagerProfile best = null;
			double bestD = Double.MAX_VALUE;
			for (UUID id : v.members) {
				VillagerProfile m = data.profile(id);
				if (m == null || !m.isAlive() || boundHere.contains(m.profileId) || m.generated) {
					continue;
				}
				double d = Math.abs(m.birth.asSeasons() - born.asSeasons());
				if (d < bestD) {
					bestD = d;
					best = m;
				}
			}
			if (best != null) {
				counts[1]++;
				return best;
			}
			if (!spawnMissing) {
				notes.add("No villager left in " + v.name + " for " + person.given + "; skipped (use spawn to create them).");
				return null;
			}
			VillagerEntity e = EntityType.VILLAGER.create(world);
			if (e == null) {
				return null;
			}
			BlockPos at = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, v.center);
			e.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, world.random.nextFloat() * 360f, 0f);
			e.initialize(world, world.getLocalDifficulty(at), SpawnReason.COMMAND, null, null);
			world.spawnEntity(e);
			VillagerProfile p = VillagerTracker.process(world, e, data);
			if (p != null) {
				counts[2]++;
			}
			return p;
		}
		// the dead and departed: a record only
		VillagerProfile p = new VillagerProfile(UUID.randomUUID(), UUID.randomUUID());
		p.generated = true;
		p.givenName = person.given != null ? person.given : "Unknown";
		p.familyName = person.family != null ? person.family : "";
		p.birth = parseOr(person.born, data, data.calendar.now());
		p.cultureId = v.cultureId;
		p.villageId = v.id;
		p.birthVillageId = v.id;
		p.dimension = v.dimension;
		p.lastKnownPos = v.center;
		p.status = "moved_away".equalsIgnoreCase(person.status) ? ProfileStatus.MOVED_AWAY : ProfileStatus.DEAD;
		data.putProfile(p);
		counts[3]++;
		return p;
	}

	private static void fill(ServerWorld world, WorldData data, VillagerProfile p, Scenario.Person person, Village v, Map<String, VillagerProfile> byKey) {
		if (person.given != null) {
			p.givenName = person.given;
		}
		if (person.family != null) {
			p.familyName = person.family;
		}
		if (person.nickname != null) {
			p.nickname = person.nickname.isBlank() ? null : person.nickname;
		}
		if (person.born != null) {
			p.birth = parseOr(person.born, data, p.birth);
			p.bornObserved = true;
		}
		if (person.parents != null && !person.parents.isEmpty()) {
			p.parents.clear();
			for (String key : person.parents) {
				VillagerProfile parent = byKey.get(key);
				if (parent != null && parent != p) {
					p.parents.add(parent.profileId);
				}
			}
		}
		if (!p.isAlive() && person.died != null) {
			p.death = parseOr(person.died, data, null);
			p.deathCause = person.deathCause;
		}
		if (p.birthVillageId < 0 && !p.parents.isEmpty()) {
			p.birthVillageId = v.id; // born here to parents who lived here
		}
		if (person.profession != null) {
			p.profession = person.profession;
			if (p.isAlive()) {
				setProfession(world, p, person.profession);
			}
		}
		if (person.specialisation != null) {
			p.specialisation = person.specialisation;
		}
		if (person.faith != null) {
			p.faith = person.faith.isBlank() ? null : person.faith;
		}

		// the mind: given values, else inherited/generated
		Culture culture = CultureRegistry.get(p.cultureId);
		if (!p.hasMind()) {
			List<VillagerProfile> parents = p.parents.stream().map(data::profile).filter(x -> x != null).toList();
			VillagerMind.initialize(p, culture, parents, new Random(p.profileId.getLeastSignificantBits()), 1, data.calendar.now());
		}
		if (person.personality != null) {
			Personality pers = new Personality();
			for (Axis a : Axis.values()) {
				pers.set(a, person.personality.getOrDefault(a.name().toLowerCase(), p.personality.get(a)));
			}
			p.personality = pers;
		}
		if (person.traits != null) {
			p.traits.clear();
			for (String t : person.traits) {
				Trait trait = Trait.byId(t);
				if (trait != null) {
					p.traits.add(trait);
				}
			}
		}
		if (person.skills != null) {
			p.skills = new Skills();
			for (Map.Entry<String, Float> e : person.skills.entrySet()) {
				Skill skill = Skill.byId(e.getKey());
				if (skill != null) {
					p.skills.set(skill, e.getValue());
				}
			}
		}
		if (person.goals != null || person.achievedGoals != null) {
			Goals g = new Goals();
			for (String name : person.goals != null ? person.goals : List.<String>of()) {
				LifeGoal goal = goal(name);
				if (goal != null && !g.active().contains(goal)) {
					g.active().add(goal);
				}
			}
			for (String name : person.achievedGoals != null ? person.achievedGoals : List.<String>of()) {
				LifeGoal goal = goal(name);
				if (goal != null) {
					if (!g.active().contains(goal)) {
						g.active().add(goal);
					}
					g.achieve(goal);
				}
			}
			p.goals = g;
		}
		for (Scenario.Relation rel : person.relationships) {
			UUID to = resolve(rel.to, byKey);
			if (to == null || to.equals(p.profileId)) {
				continue;
			}
			VillagerProfile other = data.profile(to);
			Relationship r = p.relationships.getOrCreate(to, other != null ? other.displayName() : rel.name != null ? rel.name : "Someone");
			r.affinity = rel.affinity;
			r.trust = rel.trust;
			r.familiarity = rel.familiarity;
			for (String t : rel.tags) {
				try {
					r.tags.add(RelationTag.valueOf(t.toUpperCase()));
				} catch (IllegalArgumentException ignored) {
					// unknown tag
				}
			}
			if (other == null) {
				r.tags.add(RelationTag.PLAYER);
			}
		}
		if (!person.memories.isEmpty()) {
			p.memories = new akru.villagers.villager.social.Memories();
			for (Scenario.MemoryEntry m : person.memories) {
				MemoryType type;
				try {
					type = MemoryType.valueOf(m.type.toUpperCase());
				} catch (IllegalArgumentException | NullPointerException e) {
					continue;
				}
				UUID about = m.about == null ? null : resolve(m.about, byKey);
				VillagerProfile who = about == null ? null : data.profile(about);
				CalendarInstant when = parseOr(m.date, data, data.calendar.now());
				p.memories.add(new Memory(type, about, who != null ? who.displayName() : "", when,
						m.weight != null ? m.weight : type.defaultWeight(), m.text != null ? m.text : type.name().toLowerCase()));
			}
		}
		for (Scenario.FactEntry f : person.knowledge) {
			FactKind kind;
			try {
				kind = FactKind.valueOf(f.kind.toUpperCase());
			} catch (IllegalArgumentException | NullPointerException e) {
				continue;
			}
			p.knowledge.learn(new Fact(kind, f.key, f.text, parseOr(f.date, data, data.calendar.now()), f.heardFrom, null, "", 0f));
		}
		p.past.clear();
		p.past.addAll(person.past);
		if (!person.history.isEmpty()) {
			p.history.clear();
			p.history.addAll(person.history);
		}
		p.lastNameplate = p.isAlive() ? p.lastNameplate : null;
	}

	/** Parents and children, siblings and partners, from the parent links. */
	private static void linkFamilies(Map<VillagerProfile, Scenario.Person> touched, Map<String, VillagerProfile> byKey, WorldData data) {
		for (Map.Entry<VillagerProfile, Scenario.Person> e : touched.entrySet()) {
			VillagerProfile child = e.getKey();
			for (UUID parentId : child.parents) {
				VillagerProfile parent = data.profile(parentId);
				if (parent == null || !parent.hasMind()) {
					continue;
				}
				family(child, parent, RelationTag.PARENT);
				family(parent, child, RelationTag.CHILD);
			}
			if (child.parents.size() == 2) {
				VillagerProfile a = data.profile(child.parents.get(0));
				VillagerProfile b = data.profile(child.parents.get(1));
				if (a != null && b != null && a.hasMind() && b.hasMind()) {
					family(a, b, RelationTag.PARTNER);
					family(b, a, RelationTag.PARTNER);
				}
			}
			String partnerKey = e.getValue().partner;
			VillagerProfile partner = partnerKey == null ? null : byKey.get(partnerKey);
			if (partner != null && partner.hasMind()) {
				family(child, partner, RelationTag.PARTNER);
				family(partner, child, RelationTag.PARTNER);
			}
		}
		Map<UUID, List<VillagerProfile>> kids = akru.villagers.villager.FamilyTree.childrenIndex(touched.keySet());
		for (List<VillagerProfile> siblings : kids.values()) {
			for (VillagerProfile a : siblings) {
				for (VillagerProfile b : siblings) {
					if (a != b && a.hasMind() && b.hasMind()) {
						family(a, b, RelationTag.SIBLING);
					}
				}
			}
		}
	}

	private static void family(VillagerProfile owner, VillagerProfile other, RelationTag tag) {
		boolean known = owner.relationships.get(other.profileId) != null;
		Relationship r = owner.relationships.getOrCreate(other.profileId, other.displayName());
		if (!known) {
			r.affinity = 60f;
			r.trust = 70f;
			r.familiarity = 100f;
		}
		r.tags.add(tag);
	}

	private static void setProfession(ServerWorld world, VillagerProfile p, String professionId) {
		Entity e = world.getEntity(p.entityUuid);
		if (!(e instanceof VillagerEntity villager)) {
			return;
		}
		Identifier id = Identifier.tryParse(professionId);
		if (id == null || !Registries.VILLAGER_PROFESSION.containsId(id)) {
			return;
		}
		var profession = Registries.VILLAGER_PROFESSION.get(id);
		if (villager.getVillagerData().getProfession() != profession) {
			villager.setVillagerData(villager.getVillagerData().withProfession(profession));
			villager.setExperience(Math.max(1, villager.getExperience())); // keeps the job without a workstation
		}
	}

	@Nullable
	private static UUID resolve(String key, Map<String, VillagerProfile> byKey) {
		if (key == null) {
			return null;
		}
		VillagerProfile p = byKey.get(key);
		if (p != null) {
			return p.profileId;
		}
		try {
			return UUID.fromString(key);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	@Nullable
	private static LifeGoal goal(String name) {
		try {
			return LifeGoal.valueOf(name.toUpperCase());
		} catch (IllegalArgumentException | NullPointerException e) {
			return null;
		}
	}

	/** "22Sp17" as a calendar instant, or {@code fallback} if missing or malformed. */
	public static CalendarInstant parseOr(@Nullable String date, WorldData data, CalendarInstant fallback) {
		if (date == null) {
			return fallback;
		}
		try {
			CalendarDate d = CalendarDate.parse(date.trim());
			if (d == null) {
				return fallback;
			}
			return CalendarInstant.of(d, VillagersConfig.get().startingYear, data.calendar.now().seasonLength());
		} catch (RuntimeException e) {
			return fallback;
		}
	}
}
