package akru.villagers.villager;

import akru.villagers.Villagers;
import akru.villagers.content.CultureRegistry;
import akru.villagers.core.SeededRandom;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.core.calendar.Season;
import akru.villagers.core.event.HistoryRecorder;
import akru.villagers.core.event.VillagersEventType;
import akru.villagers.village.Village;
import akru.villagers.villager.ai.DecisionContext;
import akru.villagers.villager.ai.DecisionMaker;
import akru.villagers.villager.ai.Intent;
import akru.villagers.villager.goals.GoalProgressInputs;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.needs.MoodCalculator;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.needs.NeedInputs;
import akru.villagers.villager.needs.NeedWeights;
import akru.villagers.villager.needs.NeedsUpdate;
import akru.villagers.villager.skills.Apprenticeship;
import akru.villagers.villager.skills.JobRank;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.skills.Skills;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import akru.villagers.villager.social.SocialLogic;
import net.minecraft.block.BlockState;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.WalkTarget;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Runs one villager's life for the time since their last update: growing up, needs, mood,
 * relationships, skills, goals, and the decision of what to do next (applied to vanilla AI).
 */
public final class VillagerSimulation {
	public static final TagKey<net.minecraft.block.Block> COMFORT_BLOCKS = TagKey.of(RegistryKeys.BLOCK, new Identifier(Villagers.MOD_ID, "comfort"));
	/** Never simulate more than one in-game day at once (e.g. after a chunk was unloaded for a long time). */
	public static final long MAX_TICKS_PER_UPDATE = 24000;
	private static final int NEARBY = 8;
	private static final int DANGER_RANGE = 16;

	private VillagerSimulation() {
	}

	/** Returns false if the villager is gone afterwards (e.g. passed away). */
	public static boolean update(ServerWorld world, VillagerEntity villager, VillagerProfile p, WorldData data) {
		VillagersConfig config = VillagersConfig.get();
		CalendarInstant now = data.calendar.now();
		long tick = world.getTime();
		if (p.lastSimTick == -1 || tick < p.lastSimTick) {
			p.lastSimTick = tick;
		}
		double hours = Math.min(tick - p.lastSimTick, MAX_TICKS_PER_UPDATE) / 1000.0;
		p.lastSimTick = tick;

		LifeStage.Info stageInfo = p.lifeStage(now);
		LifeStage stage = stageInfo.stage();

		// --- life stage ---
		if (stageInfo.pastLifespan() && config.naturalDeath) {
			passAway(world, villager, p, data);
			return false;
		}
		applyGrowth(villager, p, stage, data);
		if (stage.ordinal() >= LifeStage.TEENAGER.ordinal() && p.goals.isEmpty()) {
			p.goals = Goals.choose(p.traits, p.personality, random(world, p, "goals"));
		}

		// --- surroundings ---
		Surroundings s = Surroundings.read(world, villager, p, data);
		Skill primary = ProfessionSkills.forProfession(p.profession);
		boolean employed = primary != null && GrowthLogic.canWork(stage);
		JobRank rankBefore = JobRank.of(employed, primary == null ? 0 : p.skills.get(primary));

		// --- needs ---
		updateHomeQuality(world, p, s.home);
		GoalProgressInputs goalIn = goalInputs(p, data, primary);
		NeedInputs in = new NeedInputs(stage, villager.isSleeping(), s.sheltered, s.raining, s.coldness, s.night,
				s.hostiles, s.hurtRecently, s.golemNearby, s.atHome, s.home != null, s.friendsNearby, s.familyInVillage,
				employed, s.atWork, rankBefore.level(), employed ? villager.getVillagerData().getLevel() : 0,
				s.playerStanding, p.homeQuality, p.dietVariety(), p.goals.averageProgress(goalIn));
		NeedsUpdate.apply(p.needs, in, p.traits, hours);

		// --- relationships with those nearby ---
		meetNearby(world, villager, p, data, s, (float) hours);

		// --- skills ---
		if (employed && s.atWork && !s.night && hours > 0) {
			boolean mentored = findMentor(world, p, data, primary) != null;
			p.skills.practice(primary, hours, Skills.learningMultiplier(primary, stage, p.traits, p.personality, mentored));
		}
		JobRank rankAfter = JobRank.of(employed, primary == null ? 0 : p.skills.get(primary));
		if (rankAfter.ordinal() > rankBefore.ordinal() && rankBefore != JobRank.NONE) {
			p.memories.add(Memories.of(MemoryType.PROMOTED, null, "", now, "Became a " + rankAfter.displayName().toLowerCase()));
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_PROMOTED, List.of(p.profileId), p.villageId,
					p.displayName() + " became a " + rankAfter.displayName().toLowerCase() + " " + Views_prettyProfession(p.profession) + ".");
		}

		// --- slow changes: fading memories, feelings and unused skills ---
		slowUpdate(p, now, primary);

		// --- goals ---
		p.visited(new ChunkPos(villager.getBlockPos()).toLong());
		for (LifeGoal g : new ArrayList<>(p.goals.active())) {
			if (g.progress(goalInputs(p, data, primary)) >= 1f && p.goals.achieve(g)) {
				p.memories.add(Memories.of(MemoryType.GOAL_ACHIEVED, null, "", now, "Achieved: " + g.displayName().toLowerCase()));
				HistoryRecorder.post(data, VillagersEventType.VILLAGER_GOAL_ACHIEVED, List.of(p.profileId), p.villageId,
						p.displayName() + " achieved a life goal: " + g.displayName().toLowerCase() + ".");
			}
		}

		// --- mood ---
		float[] weights = NeedWeights.of(stage, p.traits, p.personality);
		MoodCalculator.Result mood = MoodCalculator.calculate(p.needs, weights, p.memories.moodEffect(), p.personality);
		p.mood = mood.mood();
		List<String> reasons = new ArrayList<>(mood.reasons());
		if (p.memories.isGrieving()) {
			reasons.add(0, "Grieving");
		}
		p.moodReasons = reasons;

		// --- decide and act ---
		DecisionContext ctx = new DecisionContext(p.needs, weights, p.traits, p.personality, stage, p.goals.active(),
				hasFood(villager), s.night, s.raining, s.coldness > 0.5f, s.sheltered, s.hostiles, s.home != null, s.atHome,
				employed, s.companyTarget != null);
		List<DecisionMaker.Option> options = DecisionMaker.evaluate(ctx);
		DecisionMaker.Option choice = DecisionMaker.choose(options, p.intent);
		p.lastOptions = options;
		p.intent = choice.intent();
		act(world, villager, p, s, choice.intent(), config);

		// --- visible mood ---
		if (config.moodParticles && world.random.nextFloat() < 0.15f) {
			if (p.mood.isBad()) {
				particles(world, villager, ParticleTypes.ANGRY_VILLAGER);
			} else if (p.mood.isGood()) {
				particles(world, villager, ParticleTypes.HAPPY_VILLAGER);
			}
		}
		if (config.lethalNeeds && p.needs.get(Need.HUNGER) <= 0 && hours > 0) {
			villager.damage(world.getDamageSources().starve(), 1f);
		}
		return true;
	}

	private static String Views_prettyProfession(String id) {
		return akru.villagers.net.Views.prettyId(id).toLowerCase();
	}

	private static Random random(ServerWorld world, VillagerProfile p, String purpose) {
		return SeededRandom.of(world.getSeed() ^ world.getTime(), p.profileId, purpose);
	}

	// ------------------------------------------------------------------ life stage

	private static void applyGrowth(VillagerEntity villager, VillagerProfile p, LifeStage stage, WorldData data) {
		if (GrowthLogic.shouldBeVanillaBaby(stage)) {
			if (!villager.isBaby() || villager.getBreedingAge() > GrowthLogic.HOLD_BABY_AGE / 2) {
				villager.setBreedingAge(GrowthLogic.HOLD_BABY_AGE);
			}
		} else if (villager.isBaby()) {
			villager.setBreedingAge(0);
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_GREW_UP, List.of(p.profileId), p.villageId,
					p.displayName() + " grew into a " + stage.displayName().toLowerCase() + ".");
		}
	}

	private static void passAway(ServerWorld world, VillagerEntity villager, VillagerProfile p, WorldData data) {
		particles(world, villager, ParticleTypes.HAPPY_VILLAGER);
		VillagerTracker.recordDeath(data, p, p.displayName() + " passed away peacefully of old age", villager.getBlockPos());
		villager.discard();
	}

	// ------------------------------------------------------------------ surroundings

	/** What's around the villager right now. */
	static final class Surroundings {
		@Nullable BlockPos home;
		@Nullable BlockPos job;
		@Nullable BlockPos meetingPoint;
		boolean atHome;
		boolean atWork;
		boolean sheltered;
		boolean raining;
		boolean night;
		float coldness;
		int hostiles;
		boolean hurtRecently;
		boolean golemNearby;
		int friendsNearby;
		int familyInVillage;
		float playerStanding;
		final List<VillagerEntity> nearbyVillagers = new ArrayList<>();
		final List<PlayerEntity> nearbyPlayers = new ArrayList<>();
		@Nullable BlockPos companyTarget;
		@Nullable BlockPos safeSpot;

		static Surroundings read(ServerWorld world, VillagerEntity v, VillagerProfile p, WorldData data) {
			Surroundings s = new Surroundings();
			BlockPos pos = v.getBlockPos();
			s.home = memoryPos(world, v, MemoryModuleType.HOME);
			s.job = memoryPos(world, v, MemoryModuleType.JOB_SITE);
			s.meetingPoint = memoryPos(world, v, MemoryModuleType.MEETING_POINT);
			s.atHome = s.home != null && s.home.isWithinDistance(pos, 6);
			s.atWork = s.job != null && s.job.isWithinDistance(pos, 5);
			s.sheltered = !world.isSkyVisible(pos.up());
			s.raining = world.hasRain(pos.up());
			s.night = world.isNight();
			float temperature = world.getBiome(pos).value().getTemperature();
			Season season = data.calendar.now().season();
			float seasonal = season == Season.WINTER ? 0.35f : season == Season.FALL ? 0.1f : 0f;
			s.coldness = Math.max(0f, Math.min(1f, (0.8f - temperature) + seasonal));

			Box danger = v.getBoundingBox().expand(DANGER_RANGE);
			s.hostiles = world.getEntitiesByClass(HostileEntity.class, danger, e -> e.isAlive()).size();
			s.golemNearby = !world.getEntitiesByClass(IronGolemEntity.class, danger, e -> e.isAlive()).isEmpty();
			s.hurtRecently = v.getBrain().getOptionalRegisteredMemory(MemoryModuleType.HURT_BY).isPresent();

			Box near = v.getBoundingBox().expand(NEARBY);
			s.nearbyVillagers.addAll(world.getEntitiesByClass(VillagerEntity.class, near, e -> e != v && e.isAlive()));
			for (VillagerEntity other : s.nearbyVillagers) {
				VillagerProfile op = data.profileByEntity(other.getUuid());
				Relationship r = op == null ? null : p.relationships.get(op.profileId);
				if (r != null && (r.isFriend() || r.isFamily())) {
					s.friendsNearby++;
				}
			}
			s.nearbyPlayers.addAll(world.getEntitiesByClass(PlayerEntity.class, near, e -> e.isAlive() && !e.isSpectator()));

			// family in the village, and someone to visit
			double bestAffinity = 0;
			for (var e : p.relationships.all().entrySet()) {
				Relationship r = e.getValue();
				if (r.isPlayer()) {
					continue;
				}
				VillagerProfile other = data.profile(e.getKey());
				if (other == null || !other.isAlive() || other.villageId != p.villageId || p.villageId < 0) {
					continue;
				}
				if (r.isFamily()) {
					s.familyInVillage++;
				}
				if (r.affinity > bestAffinity && !other.lastKnownPos.isWithinDistance(pos, 4)
						&& other.dimension.equals(p.dimension) && other.lastKnownPos.isWithinDistance(pos, 48)) {
					bestAffinity = r.affinity;
					s.companyTarget = other.lastKnownPos;
				}
			}
			if (s.companyTarget == null && s.meetingPoint != null && !s.meetingPoint.isWithinDistance(pos, 4)) {
				s.companyTarget = s.meetingPoint;
			}

			// how players treat them
			float sum = 0;
			int n = 0;
			for (Relationship r : p.relationships.all().values()) {
				if (r.isPlayer() && r.familiarity >= 5) {
					sum += r.affinity / 100f;
					n++;
				}
			}
			s.playerStanding = n == 0 ? 0f : sum / n;

			s.safeSpot = s.home != null ? s.home : s.meetingPoint;
			return s;
		}
	}

	@Nullable
	static BlockPos memoryPos(ServerWorld world, VillagerEntity v, MemoryModuleType<GlobalPos> type) {
		return v.getBrain().getOptionalRegisteredMemory(type)
				.filter(g -> g.getDimension() == world.getRegistryKey())
				.map(GlobalPos::getPos).orElse(null);
	}

	// ------------------------------------------------------------------ comfort

	private static void updateHomeQuality(ServerWorld world, VillagerProfile p, @Nullable BlockPos home) {
		long day = world.getTimeOfDay() / 24000L;
		if (home == null || p.homeQualityCheckedDay == day) {
			return;
		}
		p.homeQualityCheckedDay = day;
		int count = 0;
		int light = world.getLightLevel(home.up());
		for (BlockPos b : BlockPos.iterate(home.add(-4, -1, -4), home.add(4, 3, 4))) {
			BlockState state = world.getBlockState(b);
			if (state.isIn(COMFORT_BLOCKS)) {
				count++;
			}
		}
		p.homeQuality = Math.min(100f, count * 7f + Math.min(light, 12) * 2f);
	}

	// ------------------------------------------------------------------ social

	private static void meetNearby(ServerWorld world, VillagerEntity v, VillagerProfile p, WorldData data, Surroundings s, float hours) {
		if (hours <= 0) {
			return;
		}
		Random random = random(world, p, "social");
		CalendarInstant now = data.calendar.now();
		for (VillagerEntity other : s.nearbyVillagers) {
			VillagerProfile op = data.profileByEntity(other.getUuid());
			if (op == null || !op.hasMind() || !op.isAlive()) {
				continue;
			}
			Relationship r = p.relationships.getOrCreate(op.profileId, op.displayName());
			boolean wasFriend = r.isFriend();
			float compat = SocialLogic.compatibility(p.personality, p.traits, op.personality, op.traits);
			SocialLogic.meet(r, compat, p.traits, random, hours);
			if (!wasFriend && r.isFriend() && !r.isFamily()) {
				p.memories.add(Memories.of(MemoryType.NEW_FRIEND, op.profileId, op.displayName(), now, "Became friends with " + op.displayName()));
				HistoryRecorder.post(data, VillagersEventType.VILLAGER_NEW_FRIEND, List.of(p.profileId), p.villageId,
						p.displayName() + " became friends with " + op.displayName() + ".");
			}
		}
		for (PlayerEntity player : s.nearbyPlayers) {
			Relationship r = p.relationships.getOrCreate(player.getUuid(), player.getName().getString());
			r.tags.add(RelationTag.PLAYER);
			r.addFamiliarity(1f * hours);
			// lean toward vanilla's reputation (gossip) for this player
			float vanilla = Math.max(-100f, Math.min(100f, v.getReputation(player) / 2f));
			r.affinity += (vanilla - r.affinity) * Math.min(1f, 0.05f * hours);
		}
		p.relationships.trim(VillagersConfig.get().maxRelationships);
	}

	@Nullable
	private static java.util.UUID findMentor(ServerWorld world, VillagerProfile p, WorldData data, Skill primary) {
		long day = world.getTimeOfDay() / 24000L;
		if (p.mentorCheckedDay == day) {
			return p.mentor;
		}
		p.mentorCheckedDay = day;
		p.mentor = null;
		JobRank rank = JobRank.of(true, p.skills.get(primary));
		Village village = data.village(p.villageId);
		if (village == null || !Apprenticeship.wantsMentor(rank)) {
			return null;
		}
		List<Apprenticeship.Candidate> candidates = new ArrayList<>();
		for (java.util.UUID id : village.members) {
			VillagerProfile o = data.profile(id);
			if (o == null || !o.hasMind() || !o.isAlive()) {
				continue;
			}
			Skill os = ProfessionSkills.forProfession(o.profession);
			if (os != null) {
				candidates.add(new Apprenticeship.Candidate(o.profileId, os, o.skills.get(os), o.lifeStage(data.calendar.now()).stage().isAdult()));
			}
		}
		p.mentor = Apprenticeship.findMentor(p.profileId, primary, candidates);
		if (p.mentor != null) {
			VillagerProfile m = data.profile(p.mentor);
			p.relationships.getOrCreate(m.profileId, m.displayName()).tags.add(RelationTag.MENTOR);
			m.relationships.getOrCreate(p.profileId, p.displayName()).tags.add(RelationTag.APPRENTICE);
		}
		return p.mentor;
	}

	private static void slowUpdate(VillagerProfile p, CalendarInstant now, @Nullable Skill primary) {
		if (p.lastSlowUpdate == null) {
			p.lastSlowUpdate = now;
			return;
		}
		double seasons = now.seasonsSince(p.lastSlowUpdate);
		if (seasons < 0.1) { // about every 3 days
			return;
		}
		p.lastSlowUpdate = now;
		p.memories.fade(seasons, p.traits);
		p.relationships.decay(seasons, p.traits);
		Set<Skill> practised = EnumSet.of(Skill.TRADING);
		if (primary != null) {
			practised.add(primary);
		}
		p.skills.decay(seasons, practised);
	}

	private static GoalProgressInputs goalInputs(VillagerProfile p, WorldData data, @Nullable Skill primary) {
		int children = 0;
		boolean partner = false;
		for (Relationship r : p.relationships.all().values()) {
			if (r.tags.contains(RelationTag.CHILD)) {
				children++;
			}
			if (r.tags.contains(RelationTag.PARTNER)) {
				partner = true;
			}
		}
		return new GoalProgressInputs(primary == null ? 0 : p.skills.get(primary), children, partner,
				p.relationships.friendCount(), p.placesVisited.size(), p.playerTrades,
				p.needs.get(Need.RESPECT), p.needs.get(Need.COMFORT), p.needs.get(Need.SECURITY));
	}

	// ------------------------------------------------------------------ acting

	static boolean hasFood(VillagerEntity v) {
		var inv = v.getInventory();
		for (int i = 0; i < inv.size(); i++) {
			if (inv.getStack(i).isFood()) {
				return true;
			}
		}
		return false;
	}

	/** Eat one food item from the inventory. Returns the hunger gained (0 if no food). */
	static float eat(ServerWorld world, VillagerEntity v, VillagerProfile p) {
		var inv = v.getInventory();
		for (int i = 0; i < inv.size(); i++) {
			ItemStack stack = inv.getStack(i);
			if (!stack.isFood() || stack.getItem().getFoodComponent() == null) {
				continue;
			}
			float gain = stack.getItem().getFoodComponent().getHunger() * NeedsUpdate.FOOD_VALUE_PER_HUNGER_POINT;
			p.ateFood(Registries.ITEM.getId(stack.getItem()).toString());
			inv.removeStack(i, 1);
			p.needs.add(Need.HUNGER, gain);
			world.playSound(null, v.getBlockPos(), SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.NEUTRAL, 0.6f, 1f);
			return gain;
		}
		return 0f;
	}

	private static void act(ServerWorld world, VillagerEntity v, VillagerProfile p, Surroundings s, Intent intent, VillagersConfig config) {
		if (intent == Intent.EAT) {
			eat(world, v, p);
			return;
		}
		if (!config.decisionsSteerMovement || v.isSleeping() || v.hasCustomer() || v.isBaby()
				|| v.getBrain().hasActivity(net.minecraft.entity.ai.brain.Activity.PANIC)) {
			return;
		}
		BlockPos target = switch (intent) {
			case REST, STAY_HOME, SEEK_SHELTER -> s.atHome ? null : s.home;
			case SEEK_SAFETY -> s.safeSpot;
			case SOCIALIZE -> s.companyTarget;
			case WANDER -> wanderTarget(world, v);
			default -> null;
		};
		if (target != null) {
			float speed = intent == Intent.SEEK_SAFETY ? 0.7f : 0.5f;
			v.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(target, speed, 2));
		}
	}

	private static BlockPos wanderTarget(ServerWorld world, VillagerEntity v) {
		BlockPos pos = v.getBlockPos();
		int dx = world.random.nextInt(49) - 24;
		int dz = world.random.nextInt(49) - 24;
		return world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos.add(dx, 0, dz));
	}

	private static void particles(ServerWorld world, VillagerEntity v, net.minecraft.particle.ParticleEffect type) {
		world.spawnParticles(type, v.getX(), v.getY() + v.getHeight() + 0.3, v.getZ(), 3, 0.3, 0.2, 0.3, 0.02);
	}

	/** Culture lookup helper for callers that only have the profile. */
	static akru.villagers.content.Culture culture(VillagerProfile p) {
		return CultureRegistry.get(p.cultureId);
	}
}
