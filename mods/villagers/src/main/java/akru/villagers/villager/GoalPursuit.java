package akru.villagers.villager;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.event.HistoryRecorder;
import akru.villagers.core.event.VillagersEventType;
import akru.villagers.village.Village;
import akru.villagers.villager.goals.GoalAction;
import akru.villagers.villager.goals.GoalPlanner;
import akru.villagers.villager.goals.GoalProgressInputs;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.goals.Request;
import akru.villagers.villager.goals.RequestPlanner;
import akru.villagers.villager.knowledge.Rumours;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import akru.villagers.villager.social.SocialLogic;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import akru.villagers.core.SeededRandom;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Turns a villager's life goals into action in the world: what to work on, where to go, what it
 * does for them, and what to ask players for.
 */
final class GoalPursuit {
	static final int SEARCH_RANGE = 64;

	private GoalPursuit() {
	}

	/** The goal to work on now and where to go for it. */
	record Plan(@Nullable LifeGoal goal, @Nullable GoalAction action, float progress, @Nullable BlockPos target,
			@Nullable String targetName, @Nullable UUID targetProfile, boolean possible) {
		static final Plan NONE = new Plan(null, null, 0f, null, null, null, false);
	}

	static Plan plan(ServerWorld world, VillagerEntity v, VillagerProfile p, WorldData data, VillagerSimulation.Surroundings s,
			GoalProgressInputs in, boolean employed) {
		LifeGoal goal = GoalPlanner.focus(p.goals, in, p.traits, p.personality);
		if (goal == null) {
			return Plan.NONE;
		}
		Goals.Justice justice = p.goals.justice;
		GoalAction action = GoalAction.forGoal(goal, employed, justice != null && justice.againstPlayer());
		float progress = p.goals.progress(goal, in);
		BlockPos pos = v.getBlockPos();
		return switch (action) {
			case PRACTISE_CRAFT -> new Plan(goal, action, progress, s.atWork ? null : s.job, null, null, s.job != null);
			case TEND_HOME -> new Plan(goal, action, progress, s.atHome ? null : s.home, null, null, s.home != null);
			case KEEP_WATCH -> new Plan(goal, action, progress, near(s.meetingPoint, pos) ? null : s.meetingPoint, null, null, s.meetingPoint != null);
			case EXPLORE -> {
				BlockPos t = exploreTarget(world, v, p);
				yield new Plan(goal, action, progress, t, null, null, t != null);
			}
			case SEEK_CUSTOMERS -> {
				PlayerEntity customer = world.getClosestPlayer(v, 24);
				if (customer != null && !customer.isSpectator()) {
					yield new Plan(goal, action, progress, near(customer.getBlockPos(), pos) ? null : customer.getBlockPos(),
							customer.getName().getString(), null, true);
				}
				yield new Plan(goal, action, progress, near(s.meetingPoint, pos) ? null : s.meetingPoint, null, null, s.meetingPoint != null);
			}
			case AVOID_WRONGDOER -> {
				UUID wrongdoer = justice == null ? null : justice.playerId();
				PlayerEntity player = wrongdoer == null ? null : world.getPlayerByUuid(wrongdoer);
				boolean close = player != null && player.squaredDistanceTo(v) < 16 * 16;
				BlockPos away = close ? awayFrom(world, pos, player.getBlockPos(), s.home) : null;
				yield new Plan(goal, action, progress, away, close ? player.getName().getString() : null, null, close);
			}
			case COURT, MEET_PEOPLE, HELP_NEIGHBOURS -> {
				VillagerProfile other = findPerson(action, p, data, pos);
				if (other == null) {
					boolean fallback = action != GoalAction.HELP_NEIGHBOURS && s.meetingPoint != null;
					yield new Plan(goal, action, progress, fallback && !near(s.meetingPoint, pos) ? s.meetingPoint : null, null, null, fallback);
				}
				BlockPos t = other.lastKnownPos.isWithinDistance(pos, 3) ? null : other.lastKnownPos;
				yield new Plan(goal, action, progress, t, other.displayName(), other.profileId, true);
			}
		};
	}

	private static boolean near(@Nullable BlockPos a, BlockPos b) {
		return a != null && a.isWithinDistance(b, 4);
	}

	/** Someone to court / meet / help, among the villager's village (or neighbours if they have none). */
	@Nullable
	static VillagerProfile findPerson(GoalAction action, VillagerProfile p, WorldData data, BlockPos pos) {
		Village village = data.village(p.villageId);
		Iterable<UUID> pool = village != null ? village.members : p.relationships.all().keySet();
		CalendarInstant now = data.calendar.now();
		VillagerProfile best = null;
		double bestScore = -Double.MAX_VALUE;
		for (UUID id : pool) {
			VillagerProfile o = data.profile(id);
			if (o == null || o == p || !o.hasMind() || !o.isAlive() || !o.dimension.equals(p.dimension)
					|| !o.lastKnownPos.isWithinDistance(pos, SEARCH_RANGE)) {
				continue;
			}
			Relationship r = p.relationships.get(o.profileId);
			double score;
			switch (action) {
				case COURT -> {
					Relationship partner = partnerOf(p);
					if (partner != null) {
						if (r == null || !r.tags.contains(RelationTag.PARTNER)) {
							continue;
						}
						score = 1000;
					} else {
						if (!GrowthLogic.canPartner(o.lifeStage(now).stage()) || partnerOf(o) != null || (r != null && r.isFamily())) {
							continue;
						}
						float compat = SocialLogic.compatibility(p.personality, p.traits, o.personality, o.traits);
						score = (r == null ? 0 : r.affinity) + compat * 30;
						if (score < -10) {
							continue;
						}
					}
				}
				case MEET_PEOPLE -> {
					if (r != null && (r.isFamily() || r.familiarity >= 50)) {
						continue;
					}
					score = -(r == null ? 0 : r.familiarity) - o.lastKnownPos.getSquaredDistance(pos) / 400.0;
				}
				case HELP_NEIGHBOURS -> {
					if (!o.mood.isBad() && o.needs.get(Need.BELONGING) > 45) {
						continue;
					}
					score = -o.mood.ordinal() * 10 - o.needs.get(Need.BELONGING) / 10.0;
				}
				default -> {
					continue;
				}
			}
			if (score > bestScore) {
				bestScore = score;
				best = o;
			}
		}
		return best;
	}

	@Nullable
	static Relationship partnerOf(VillagerProfile p) {
		for (Relationship r : p.relationships.all().values()) {
			if (r.tags.contains(RelationTag.PARTNER)) {
				return r;
			}
		}
		return null;
	}

	/** A spot in a chunk they haven't been to yet, up to ~40 blocks away. */
	@Nullable
	static BlockPos exploreTarget(ServerWorld world, VillagerEntity v, VillagerProfile p) {
		BlockPos pos = v.getBlockPos();
		Random random = SeededRandom.of(world.getSeed() ^ (world.getTime() / 2400), p.profileId, "explore");
		int start = random.nextInt(8);
		for (int radius : new int[]{24, 40}) {
			for (int i = 0; i < 8; i++) {
				double a = Math.PI / 4 * ((start + i) % 8);
				BlockPos t = pos.add((int) (Math.cos(a) * radius), 0, (int) (Math.sin(a) * radius));
				if (!p.placesVisited.contains(new ChunkPos(t).toLong()) && world.isChunkLoaded(ChunkPos.toLong(t.getX() >> 4, t.getZ() >> 4))) {
					return world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, t);
				}
			}
		}
		return null;
	}

	private static BlockPos awayFrom(ServerWorld world, BlockPos pos, BlockPos threat, @Nullable BlockPos home) {
		if (home != null && home.getSquaredDistance(threat) > pos.getSquaredDistance(threat)) {
			return home;
		}
		int dx = Integer.signum(pos.getX() - threat.getX());
		int dz = Integer.signum(pos.getZ() - threat.getZ());
		if (dx == 0 && dz == 0) {
			dx = 1;
		}
		return world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos.add(dx * 12, 0, dz * 12));
	}

	// ------------------------------------------------------------------ effects

	/** What pursuing a goal for {@code hours} did (based on what they were doing). */
	static void applyEffects(VillagerProfile p, VillagerSimulation.Surroundings s, WorldData data, float hours) {
		if (p.intent != akru.villagers.villager.ai.Intent.PURSUE_GOAL || p.goalAction == null || hours <= 0) {
			return;
		}
		p.needs.add(Need.FULFILMENT, 1.5f * hours);
		switch (p.goalAction) {
			case TEND_HOME -> {
				if (s.atHome) {
					p.needs.add(Need.COMFORT, 2f * hours);
				}
			}
			case KEEP_WATCH -> p.needs.add(Need.SECURITY, 1f * hours);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ requests

	/** Expire old requests and ask for something new when the time is right. */
	static void updateRequest(VillagerProfile p, WorldData data, @Nullable LifeGoal focus, @Nullable Skill primary, Random random) {
		CalendarInstant now = data.calendar.now();
		Goals g = p.goals;
		if (g.request != null && focus == LifeGoal.SEEK_JUSTICE && g.request.goal != LifeGoal.SEEK_JUSTICE) {
			g.request = null; // a grievance pushes everything else aside
			g.nextRequestAfter = null;
		}
		if (g.request != null && (g.request.isExpired(now) || !g.active().contains(g.request.goal))) {
			g.request = null;
			g.nextRequestAfter = now.plusSeasons(RequestPlanner.COOLDOWN_SEASONS);
		}
		if (!VillagersConfig.get().villagerRequests || g.request != null || focus == null) {
			return;
		}
		if (g.nextRequestAfter != null && now.seasonsSince(g.nextRequestAfter) < 0) {
			return;
		}
		Request r = RequestPlanner.create(focus, primary, partnerOf(p) != null, g.justice, now, random);
		if (r != null) {
			g.request = r;
			HistoryRecorder.post(data, VillagersEventType.VILLAGER_REQUEST, List.of(p.profileId), p.villageId,
					p.displayName() + " is asking for " + r.count + " " + VillagerHooks.itemName(r.itemId) + " " + r.reason + ".");
		}
	}

	/** A player finished a request: reward, gratitude, progress, and word gets around. */
	static void completeRequest(VillagerProfile p, Request r, PlayerEntity player, WorldData data) {
		CalendarInstant now = data.calendar.now();
		String name = player.getName().getString();
		Relationship rel = p.relationships.getOrCreate(player.getUuid(), name);
		rel.tags.add(RelationTag.PLAYER);
		boolean apology = r.onlyFrom != null;
		rel.addAffinity(apology ? 45f : 20f);
		rel.addTrust(apology ? 30f : 15f);
		rel.addFamiliarity(5f);
		if (!apology) {
			p.goals.addBonus(r.goal, 0.3f);
		}
		p.needs.add(Need.FULFILMENT, 15f);
		if (!apology) {
			akru.villagers.player.PlayerLife.deed(data, data.village(p.villageId), player.getUuid(), name, "Helped " + p.displayName(),
					akru.villagers.player.Reputation.HELPED_VILLAGER);
		}
		p.needs.add(Need.RESPECT, 5f);
		p.memories.add(Memories.of(MemoryType.HELPED_BY, player.getUuid(), name, now,
				(apology ? "Accepted an apology from " : "Was helped by ") + name));
		p.knowledge.learn(Rumours.aboutPlayer("helped:" + player.getUuid() + ":" + p.profileId + ":" + now.seasonIndex() + ":" + now.day(),
				name + " " + (apology ? "made amends with " : "helped ") + p.displayName(), player.getUuid(), name, apology ? 0.3f : 0.6f, now));
		p.goals.request = null;
		p.goals.nextRequestAfter = now.plusSeasons(RequestPlanner.COOLDOWN_SEASONS);
		HistoryRecorder.post(data, VillagersEventType.VILLAGER_HELPED, List.of(p.profileId), p.villageId,
				name + (apology ? " made amends with " : " helped ") + p.displayName() + " (" + r.count + " " + VillagerHooks.itemName(r.itemId) + ").");
		data.markDirty();
	}

	/** Practice multiplier while focused on mastering the craft at work. */
	static float focusPracticeBonus(VillagerProfile p) {
		return p.intent == akru.villagers.villager.ai.Intent.PURSUE_GOAL && p.goalAction == GoalAction.PRACTISE_CRAFT ? 1.5f : 1f;
	}

	/** The skill a goal-focused villager's request should be about. */
	@Nullable
	static Skill primary(VillagerProfile p) {
		return ProfessionSkills.forProfession(p.profession);
	}
}
