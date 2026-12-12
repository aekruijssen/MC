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
import akru.villagers.villager.goals.GoalAction;
import akru.villagers.villager.knowledge.Fact;
import akru.villagers.villager.knowledge.Gossip;
import akru.villagers.villager.knowledge.Knowledge;
import akru.villagers.villager.knowledge.Rumours;
import akru.villagers.villager.skills.Specialisations;
import akru.villagers.village.VillageDetector;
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
		boolean employed = primary != null && GrowthLogic.canWork(stageInfo);
		JobRank rankBefore = JobRank.of(employed, primary == null ? 0 : p.skills.get(primary));

		// --- needs ---
		updateHomeQuality(world, p, s.home);
		GoalProgressInputs goalIn = goalInputs(p, data, primary);
		NeedInputs in = new NeedInputs(stage, villager.isSleeping(), s.sheltered, s.raining, s.coldness, s.night,
				s.hostiles, s.hurtRecently, s.golemNearby, s.atHome, s.home != null, s.friendsNearby, s.familyInVillage,
				employed, s.atWork, rankBefore.level(), employed ? villager.getVillagerData().getLevel() : 0,
				s.playerStanding, p.homeQuality, p.dietVariety(), p.goals.averageProgress(goalIn));
		NeedsUpdate.apply(p.needs, in, p.traits, hours);
		akru.villagers.village.society.Festival festival = akru.villagers.village.SocietyLife.festivalToday(data, p);
		if (festival != null) {
			akru.villagers.village.SocietyLife.celebrate(p, festival, (float) hours);
		}

		// --- relationships with those nearby, and what working on their goal did ---
		meetNearby(world, villager, p, data, s, (float) hours, primary, employed);
		GoalPursuit.applyEffects(p, s, data, (float) hours);

		// --- skills ---
		if (employed && s.atWork && !s.night && hours > 0) {
			java.util.UUID mentorId = findMentor(world, p, data, primary);
			float mult = Skills.learningMultiplier(primary, stage, p.traits, p.personality, mentorId != null);
			VillagerProfile mentor = mentorId == null ? null : data.profile(mentorId);
			if (mentor != null && mentor.lifeStage(now).stage() == LifeStage.ELDER) {
				mult *= GrowthLogic.ELDER_TEACHING;
			}
			if (p.specialisation != null) {
				mult *= Specialisations.LEARNING_BONUS;
			}
			mult *= 1f + Knowledge.TECHNIQUE_BONUS * p.knowledge.techniques(primary.id());
			mult *= GoalPursuit.focusPracticeBonus(p);
			p.skills.practice(primary, hours, mult);
		}
		JobRank rankAfter = JobRank.of(employed, primary == null ? 0 : p.skills.get(primary));
		if (rankAfter.ordinal() > rankBefore.ordinal() && rankBefore != JobRank.NONE) {
			p.memories.add(Memories.of(MemoryType.PROMOTED, null, "", now, "Became a " + rankAfter.displayName().toLowerCase()));
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_PROMOTED, List.of(p.profileId), p.villageId,
					p.displayName() + " became a " + rankAfter.displayName().toLowerCase() + " " + Views_prettyProfession(p.profession) + ".");
			if (rankAfter == JobRank.MASTER) {
				p.knowledge.learn(Rumours.rumour("master:" + p.profileId, p.displayName() + " became a master " + Views_prettyProfession(p.profession), now));
			}
		}
		if (primary != null && rankAfter.ordinal() >= JobRank.JOURNEYMAN.ordinal()) {
			learnTechniques(p, primary, rankAfter, now);
			if (p.specialisation == null) {
				chooseSpecialisation(world, p, data);
			}
		}

		// --- slow changes: fading memories, feelings and unused skills ---
		slowUpdate(p, now, primary);

		// --- goals ---
		if (p.visited(new ChunkPos(villager.getBlockPos()).toLong())) {
			discover(world, villager, p, data, now);
		}
		GoalProgressInputs progressIn = goalInputs(p, data, primary);
		for (LifeGoal g : new ArrayList<>(p.goals.active())) {
			if (p.goals.progress(g, progressIn) >= 1f) {
				String described = p.goals.describe(g);
				if (p.goals.achieve(g)) {
					achieved(p, g, described, data, now);
				}
			}
		}
		GoalPursuit.Plan plan = stage.ordinal() >= LifeStage.TEENAGER.ordinal()
				? GoalPursuit.plan(world, villager, p, data, s, progressIn, employed) : GoalPursuit.Plan.NONE;
		GoalPursuit.updateRequest(p, data, plan.goal(), primary, random(world, p, "request"));

		// --- mood ---
		float[] weights = NeedWeights.of(stage, p.traits, p.personality);
		MoodCalculator.Result mood = MoodCalculator.calculate(p.needs, weights, p.memories.moodEffect(), p.personality);
		p.mood = mood.mood();
		List<String> reasons = new ArrayList<>(mood.reasons());
		if (p.memories.isGrieving()) {
			reasons.add(0, "Grieving");
		}
		if (festival != null) {
			reasons.add(0, "Celebrating " + festival.name);
		}
		p.moodReasons = reasons;

		// --- decide and act ---
		DecisionContext ctx = new DecisionContext(p.needs, weights, p.traits, p.personality, stage, p.goals.active(),
				hasFood(villager) || p.storesMeals >= 1, s.night, s.raining, s.coldness > 0.5f, s.sheltered, s.hostiles, s.home != null, s.atHome,
				employed, s.companyTarget != null)
				.withFocus(plan.goal(), plan.progress(), plan.action() == null ? "" : plan.action().displayName()
						+ (plan.targetName() != null ? " (" + plan.targetName() + ")" : ""), plan.possible())
				.withLifeStage(GrowthLogic.isPlayful(stageInfo), GrowthLogic.isRetired(stageInfo));
		List<DecisionMaker.Option> options = DecisionMaker.evaluate(ctx);
		DecisionMaker.Option choice = DecisionMaker.choose(options, p.intent);
		p.lastOptions = options;
		p.intent = choice.intent();
		p.focusGoal = plan.goal();
		p.goalAction = plan.action();
		p.goalTargetName = plan.targetName();
		p.goalTargetId = plan.targetProfile();
		p.goalTarget = plan.target();
		act(world, villager, p, s, choice.intent(), config, plan, data);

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

	/** The old walk a little slower. */
	static final java.util.UUID ELDER_PACE = java.util.UUID.fromString("6f1c2a0e-6c2b-4f0a-9d3e-0e1d2c3b4a59");

	static void pace(VillagerEntity villager, LifeStage stage) {
		var speed = villager.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		boolean slow = speed.getModifier(ELDER_PACE) != null;
		if (stage == LifeStage.ELDER && !slow) {
			speed.addPersistentModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(ELDER_PACE, "Elder's pace", -0.2,
					net.minecraft.entity.attribute.EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
		} else if (stage != LifeStage.ELDER && slow) {
			speed.removeModifier(ELDER_PACE);
		}
	}

	private static void applyGrowth(VillagerEntity villager, VillagerProfile p, LifeStage stage, WorldData data) {
		pace(villager, stage);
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

	private static void meetNearby(ServerWorld world, VillagerEntity v, VillagerProfile p, WorldData data, Surroundings s, float hours,
			@Nullable Skill primary, boolean employed) {
		if (hours <= 0) {
			return;
		}
		VillagersConfig config = VillagersConfig.get();
		Random random = random(world, p, "social");
		CalendarInstant now = data.calendar.now();
		boolean pursuing = p.intent == Intent.PURSUE_GOAL && p.goalAction != null;
		for (VillagerEntity other : s.nearbyVillagers) {
			VillagerProfile op = data.profileByEntity(other.getUuid());
			if (op == null || !op.hasMind() || !op.isAlive()) {
				continue;
			}
			Relationship r = p.relationships.getOrCreate(op.profileId, op.displayName());
			Relationship back = op.relationships.getOrCreate(p.profileId, p.displayName());
			boolean wasFriend = r.isFriend();
			float compat = SocialLogic.compatibility(p.personality, p.traits, op.personality, op.traits);
			boolean meeting = pursuing && p.goalAction == GoalAction.MEET_PEOPLE;
			SocialLogic.meet(r, compat, p.traits, random, meeting ? hours * 1.5f : hours);

			// working side by side, facing danger together
			Skill theirs = ProfessionSkills.forProfession(op.profession);
			if (employed && s.atWork && primary != null && primary == theirs) {
				SocialLogic.workTogether(r, compat, hours);
			}
			if (s.hostiles > 0) {
				SocialLogic.sharedHardship(r, hours);
			}

			// goal actions aimed at this person
			boolean target = pursuing && op.profileId.equals(p.goalTargetId);
			if (target && p.goalAction == GoalAction.COURT) {
				SocialLogic.court(r, compat, hours);
				SocialLogic.court(back, compat, hours);
			}
			if (target && p.goalAction == GoalAction.HELP_NEIGHBOURS) {
				op.needs.add(Need.BELONGING, 4f * hours);
				op.needs.add(Need.COMFORT, 2f * hours);
				p.needs.add(Need.RESPECT, 3f * hours);
				r.addAffinity(1f * hours);
				back.addAffinity(2f * hours);
				back.addTrust(1f * hours);
			}
			tryPartner(world, v, other, p, op, r, back, data, now);

			// tempers flare
			if (random.nextFloat() < SocialLogic.quarrelChance(p.personality, compat, r.isRival(), hours)) {
				quarrel(world, v, other, p, op, r, back, data, now);
			} else {
				int since = daysSinceFallingOut(p, op, now);
				if ((r.isRival() || since >= 0) && random.nextFloat() < SocialLogic.reconcileChance(p.personality, p.traits, compat, since < 0 ? 15 : since, hours)) {
					reconcile(world, v, other, p, op, r, back, data, now, random);
				}
			}

			// passing on what they know
			if (config.villagerGossip && random.nextFloat() < Gossip.shareChance(r, p.traits, hours)) {
				Fact f = p.knowledge.somethingToTell(op.knowledge, random);
				if (f != null && op.knowledge.learn(f.retold(p.displayName(), now)) && f.subject() != null) {
					Relationship aboutPlayer = op.relationships.getOrCreate(f.subject(), f.subjectName());
					aboutPlayer.tags.add(RelationTag.PLAYER);
					Gossip.hearAboutPlayer(aboutPlayer, f, op.traits);
				}
			}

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
		p.relationships.trim(config.maxRelationships);
	}

	/** Two villagers who care for each other, and want love or family, become partners. */
	private static void tryPartner(ServerWorld world, VillagerEntity v, VillagerEntity other, VillagerProfile p, VillagerProfile op,
			Relationship r, Relationship back, WorldData data, CalendarInstant now) {
		if (r.tags.contains(RelationTag.PARTNER)
				|| !GrowthLogic.canPartner(p.lifeStage(now).stage()) || !GrowthLogic.canPartner(op.lifeStage(now).stage())
				|| GoalPursuit.partnerOf(p) != null || GoalPursuit.partnerOf(op) != null) {
			return;
		}
		boolean wants = p.goals.active().contains(LifeGoal.START_FAMILY) || op.goals.active().contains(LifeGoal.START_FAMILY)
				|| p.traits.contains(akru.villagers.villager.personality.Trait.ROMANTIC)
				|| op.traits.contains(akru.villagers.villager.personality.Trait.ROMANTIC);
		if (!wants || !SocialLogic.readyToPartner(r, back)) {
			return;
		}
		r.tags.add(RelationTag.PARTNER);
		back.tags.add(RelationTag.PARTNER);
		p.memories.add(Memories.of(MemoryType.FOUND_PARTNER, op.profileId, op.displayName(), now, "Became partners with " + op.displayName()));
		op.memories.add(Memories.of(MemoryType.FOUND_PARTNER, p.profileId, p.displayName(), now, "Became partners with " + p.displayName()));
		Fact news = Rumours.rumour("partners:" + p.profileId + ":" + op.profileId, p.displayName() + " and " + op.displayName() + " are partners now", now);
		p.knowledge.learn(news);
		op.knowledge.learn(news);
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_PARTNERED, List.of(p.profileId, op.profileId), p.villageId,
				p.displayName() + " and " + op.displayName() + " became partners.");
		particles(world, v, ParticleTypes.HEART);
		particles(world, other, ParticleTypes.HEART);
		ChatterLife.exchange(world, v, other, op.givenName + ", I can't imagine my life without you.", "Nor I without you. *blushes*");
	}

	/** Days since they last quarrelled, or -1 if they haven't lately (or have made up since). */
	static int daysSinceFallingOut(VillagerProfile p, VillagerProfile op, CalendarInstant now) {
		double quarrel = -1;
		double madeUp = -1;
		for (akru.villagers.villager.social.Memory m : p.memories.all()) {
			if (op.profileId.equals(m.subject)) {
				double days = now.seasonsSince(m.when) * now.seasonLength();
				if (m.type == MemoryType.QUARREL && (quarrel < 0 || days < quarrel)) {
					quarrel = days;
				} else if (m.type == MemoryType.RECONCILED && (madeUp < 0 || days < madeUp)) {
					madeUp = days;
				}
			}
		}
		if (quarrel < 0 || (madeUp >= 0 && madeUp <= quarrel)) {
			return -1;
		}
		return (int) quarrel;
	}

	/** One reaches out after a falling-out, and the other takes the hand offered. */
	private static void reconcile(ServerWorld world, VillagerEntity v, VillagerEntity other, VillagerProfile p, VillagerProfile op,
			Relationship r, Relationship back, WorldData data, CalendarInstant now, Random random) {
		SocialLogic.reconcile(r);
		SocialLogic.reconcile(back);
		p.memories.add(Memories.of(MemoryType.RECONCILED, op.profileId, op.displayName(), now, "Made up with " + op.displayName()));
		op.memories.add(Memories.of(MemoryType.RECONCILED, p.profileId, p.displayName(), now, "Made up with " + p.displayName()));
		p.knowledge.learn(Rumours.rumour("reconciled:" + p.profileId + ":" + op.profileId + ":" + now.seasonIndex(),
				p.displayName() + " and " + op.displayName() + " made up", now));
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_NEW_FRIEND, List.of(p.profileId, op.profileId), p.villageId,
				p.displayName() + " and " + op.displayName() + " made up after their falling-out.");
		String[][] lines = {
				{op.givenName + ", I'm sorry about what I said.", "So am I. Let's forget it."},
				{"Can we start over, " + op.givenName + "?", "*nods* I'd like that."},
				{"I was wrong, " + op.givenName + ". There, I said it.", "Water under the bridge."},
		};
		String[] l = lines[random.nextInt(lines.length)];
		ChatterLife.exchange(world, v, other, l[0], l[1]);
		particles(world, v, ParticleTypes.HAPPY_VILLAGER);
		particles(world, other, ParticleTypes.HEART);
	}

	private static void quarrel(ServerWorld world, VillagerEntity v, VillagerEntity other, VillagerProfile p, VillagerProfile op,
			Relationship r, Relationship back, WorldData data, CalendarInstant now) {
		String[][] rows = {
				{"You always do this, " + op.givenName + "!", "Me? Look at yourself!"},
				{"Keep out of my way, " + op.givenName + ".", "Gladly!"},
				{"I've had enough of you, " + op.givenName + "!", "The feeling's mutual!"},
				{"That's mine and you know it!", "Prove it!"},
		};
		String[] row = rows[Math.floorMod((p.profileId.hashCode() ^ now.day()), rows.length)];
		ChatterLife.exchange(world, v, other, row[0], row[1]);
		SocialLogic.quarrel(r, p.traits);
		SocialLogic.quarrel(back, op.traits);
		p.memories.add(Memories.of(MemoryType.QUARREL, op.profileId, op.displayName(), now, "Quarrelled with " + op.displayName()));
		op.memories.add(Memories.of(MemoryType.QUARREL, p.profileId, p.displayName(), now, "Quarrelled with " + p.displayName()));
		p.knowledge.learn(Rumours.rumour("quarrel:" + p.profileId + ":" + op.profileId + ":" + now.seasonIndex(),
				p.displayName() + " and " + op.displayName() + " had a quarrel", now));
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_QUARREL, List.of(p.profileId, op.profileId), p.villageId,
				p.displayName() + " and " + op.displayName() + " quarrelled.");
		particles(world, v, ParticleTypes.ANGRY_VILLAGER);
		particles(world, other, ParticleTypes.ANGRY_VILLAGER);
	}

	// ------------------------------------------------------------------ knowledge, goals, specialisation

	/** A new place: learn about home, other villages and new kinds of land. */
	private static void discover(ServerWorld world, VillagerEntity v, VillagerProfile p, WorldData data, CalendarInstant now) {
		BlockPos pos = v.getBlockPos();
		Village home = data.village(p.villageId);
		if (home != null) {
			p.knowledge.learn(Rumours.place("place:village:" + home.id, "Home: " + home.name, now));
		}
		int radius = VillagersConfig.get().villageRadius;
		Village here = VillageDetector.nearest(data, p.dimension, pos, radius);
		if (here != null && home != null && here.id != home.id) {
			p.knowledge.learn(Rumours.place("place:village:" + here.id, here.name + " lies "
					+ Rumours.direction(home.center.getX(), home.center.getZ(), here.center.getX(), here.center.getZ()) + " of " + home.name, now));
		}
		if (home != null && home.center.isWithinDistance(pos, radius)) {
			return; // home ground, nothing new
		}
		String biome = world.getBiome(pos).getKey().map(k -> k.getValue().toString()).orElse(null);
		if (biome != null && !p.knowledge.knows("place:biome:" + biome)) {
			String name = akru.villagers.net.Views.prettyId(biome).toLowerCase();
			String where = home != null
					? Rumours.direction(home.center.getX(), home.center.getZ(), pos.getX(), pos.getZ()) + " of " + home.name
					: "near " + pos.toShortString();
			p.knowledge.learn(Rumours.place("place:biome:" + biome, "There is " + article(name) + " " + name + " " + where, now));
		}
	}

	private static String article(String word) {
		return !word.isEmpty() && "aeiou".indexOf(word.charAt(0)) >= 0 ? "an" : "a";
	}

	private static void achieved(VillagerProfile p, LifeGoal g, String described, WorldData data, CalendarInstant now) {
		if (g == LifeGoal.SEEK_JUSTICE) {
			Goals.Justice j = p.goals.justice;
			String text = j != null && j.againstPlayer() ? "Made peace with " + j.targetName() + " over " + j.forName()
					: "Saw " + (j != null ? j.forName() : "a loved one") + " avenged";
			if (j != null && j.playerId() != null) {
				Relationship r = p.relationships.get(j.playerId());
				if (r != null) {
					r.tags.remove(RelationTag.WRONGED_BY);
				}
			}
			p.memories.add(Memories.of(MemoryType.JUSTICE_DONE, null, "", now, text));
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_JUSTICE_DONE, List.of(p.profileId), p.villageId,
					p.displayName() + ": " + text.toLowerCase() + ".");
			p.goals.justice = null;
			return;
		}
		p.memories.add(Memories.of(MemoryType.GOAL_ACHIEVED, null, "", now, "Achieved: " + described.toLowerCase()));
		p.knowledge.learn(Rumours.rumour("achieved:" + p.profileId + ":" + g.name(),
				p.displayName() + " achieved a life goal: " + described.toLowerCase(), now));
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_GOAL_ACHIEVED, List.of(p.profileId), p.villageId,
				p.displayName() + " achieved a life goal: " + described.toLowerCase() + ".");
	}

	/** Each rank brings its techniques, which can then be passed on to apprentices. */
	static void learnTechniques(VillagerProfile p, Skill primary, JobRank rank, CalendarInstant now) {
		for (JobRank r : JobRank.values()) {
			if (r.ordinal() >= JobRank.JOURNEYMAN.ordinal() && r.ordinal() <= rank.ordinal()) {
				String key = "technique:" + primary.id() + ":" + r.name().toLowerCase();
				if (!p.knowledge.knows(key)) {
					p.knowledge.learn(Rumours.technique(primary.id(), r.name().toLowerCase(),
							r.displayName() + " techniques of " + primary.displayName().toLowerCase(), now));
				}
			}
		}
	}

	private static void chooseSpecialisation(ServerWorld world, VillagerProfile p, WorldData data) {
		var options = Specialisations.forProfession(p.profession);
		String chosen = Specialisations.choose(options, p.traits, random(world, p, "specialisation"));
		if (chosen == null) {
			return;
		}
		p.specialisation = chosen;
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_SPECIALISED, List.of(p.profileId), p.villageId,
				p.displayName() + " specialised as " + article(chosen.toLowerCase()) + " " + chosen.toLowerCase() + ".");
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

	public static GoalProgressInputs goalInputs(VillagerProfile p, WorldData data, @Nullable Skill primary) {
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
		float justice = 0f;
		Goals.Justice j = p.goals.justice;
		if (j != null) {
			java.util.UUID player = j.playerId();
			Relationship r = player == null ? null : p.relationships.get(player);
			justice = j.progress(r == null ? 0f : r.affinity, p.traits.contains(akru.villagers.villager.personality.Trait.GRUDGE_HOLDER));
		}
		return new GoalProgressInputs(primary == null ? 0 : p.skills.get(primary), children, partner,
				p.relationships.friendCount(), p.placesVisited.size(), p.playerTrades,
				p.needs.get(Need.RESPECT), p.needs.get(Need.COMFORT), p.needs.get(Need.SECURITY), justice);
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
		// nothing in their pockets: a meal from the village stores, if they still have one today
		WorldData data = WorldData.get(world.getServer());
		String meal = akru.villagers.village.VillageLife.mealFromStores(data.village(p.villageId), p, new Random(world.getTime() ^ p.profileId.hashCode()));
		if (meal != null) {
			float gain = 5 * NeedsUpdate.FOOD_VALUE_PER_HUNGER_POINT;
			p.ateFood(meal);
			p.needs.add(Need.HUNGER, gain);
			world.playSound(null, v.getBlockPos(), SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.NEUTRAL, 0.6f, 1f);
			return gain;
		}
		return 0f;
	}

	private static void act(ServerWorld world, VillagerEntity v, VillagerProfile p, Surroundings s, Intent intent, VillagersConfig config,
			GoalPursuit.Plan plan, WorldData data) {
		boolean steer = config.decisionsSteerMovement && !v.isSleeping() && !v.hasCustomer()
				&& !v.getBrain().hasActivity(net.minecraft.entity.ai.brain.Activity.PANIC);
		// their routine: school, work, the town hall, the watch, the market, the road. In its hours it
		// comes before company, wandering or their own plans; only hunger, danger and storms come first.
		boolean urgent = intent == Intent.EAT || intent == Intent.SEEK_SAFETY || intent == Intent.SEEK_SHELTER;
		BlockPos duty = steer && config.routines && !urgent && !s.night ? DutyLife.target(world, v, p, data) : DutyLife.off(v, p);
		if (intent == Intent.EAT) {
			eat(world, v, p);
			return;
		}
		if (duty != null) {
			v.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(duty, 0.5f, 1));
			DutyLife.steer(world, v, duty);
			return;
		}
		DutyLife.unsteer(v);
		if (!steer || v.isBaby()) {
			return;
		}
		BlockPos target = switch (intent) {
			case REST, STAY_HOME, SEEK_SHELTER -> s.atHome ? null : s.home;
			case SEEK_SAFETY -> s.safeSpot;
			case SOCIALIZE -> s.companyTarget;
			case WANDER -> wanderTarget(world, v);
			case PURSUE_GOAL -> plan.target();
			default -> null;
		};
		if (target != null) {
			float speed = intent == Intent.SEEK_SAFETY || plan.action() == GoalAction.AVOID_WRONGDOER && intent == Intent.PURSUE_GOAL ? 0.7f : 0.5f;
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
