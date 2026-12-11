package akru.villagers.gametest;

import akru.villagers.core.WorldData;
import akru.villagers.villager.VillagerHooks;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.ai.Intent;
import akru.villagers.villager.goals.GoalAction;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.goals.Request;
import akru.villagers.villager.knowledge.Rumours;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.RelationTag;
import akru.villagers.villager.social.Relationship;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.VillagerProfession;

import java.util.UUID;

/** In-game tests for goal-driven behaviour, requests, gifts, justice, partners, knowledge and specialisation. */
public class VillagersGoalsGameTests implements FabricGameTest {

	private static WorldData data(TestContext ctx) {
		return WorldData.get(ctx.getWorld().getServer());
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	private static VillagerEntity villager(TestContext ctx, int x, int z) {
		return ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(x, 2, z));
	}

	private static VillagerProfile process(TestContext ctx, VillagerEntity v) {
		return VillagerTracker.process(ctx.getWorld(), v, data(ctx));
	}

	private static void setAge(TestContext ctx, VillagerProfile p, double seasons) {
		p.birth = data(ctx).calendar.now().minusSeasons(seasons);
	}

	/** Make a villager care only about {@code goal} and keen to work on it. */
	private static void focusOn(VillagerProfile p, LifeGoal goal) {
		p.goals = new Goals();
		p.goals.active().add(goal);
		p.traits.clear();
		p.traits.add(Trait.AMBITIOUS);
		p.personality.set(Axis.DILIGENCE, 1f);
		p.personality.set(Axis.CURIOSITY, 0f);
		p.personality.set(Axis.WARMTH, 0f);
		p.personality.set(Axis.BOLDNESS, 0f);
	}

	private static PlayerEntity sneakingPlayer(TestContext ctx, ItemStack holding) {
		PlayerEntity player = new PlayerEntity(ctx.getWorld(), BlockPos.ORIGIN, 0, new GameProfile(UUID.randomUUID(), "test-mock-player")) {
			@Override public boolean isSpectator() { return false; }
			@Override public boolean isCreative() { return false; }
		};
		player.setSneaking(true);
		player.setStackInHand(Hand.MAIN_HAND, holding);
		return player;
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void villagersActOnTheirGoals(TestContext ctx) {
		ctx.getWorld().setTimeOfDay(1000);
		VillagerEntity a = villager(ctx, 1, 1);
		VillagerEntity b = villager(ctx, 7, 1);
		VillagerProfile pa = process(ctx, a);
		VillagerProfile pb = process(ctx, b);
		setAge(ctx, pa, 12);
		pa.relationships.getOrCreate(pb.profileId, pb.displayName());
		focusOn(pa, LifeGoal.MAKE_FRIENDS);
		process(ctx, a);
		check(pa.focusGoal == LifeGoal.MAKE_FRIENDS, "focuses on their goal: " + pa.focusGoal);
		check(pa.goalAction == GoalAction.MEET_PEOPLE, "goes to meet people: " + pa.goalAction);
		check(pa.intent == Intent.PURSUE_GOAL, "works on it: " + pa.intent + " " + pa.lastOptions);
		// other tests' villagers may be nearby too (tests share a world), so any stranger will do
		check(pa.goalTargetName != null, "seeks out someone they don't know well");
		if (pa.goalTarget != null) {
			check(a.getBrain().getOptionalRegisteredMemory(MemoryModuleType.WALK_TARGET)
					.map(w -> w.getLookTarget().getBlockPos().equals(pa.goalTarget)).orElse(false), "walks over to them");
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void playersCanFulfilRequests(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = process(ctx, v);
		setAge(ctx, p, 12);
		focusOn(p, LifeGoal.MAKE_FRIENDS);
		p.goals.nextRequestAfter = null;
		process(ctx, v);
		Request r = p.goals.request;
		check(r != null, "asks for help with their goal");
		check(r.goal == LifeGoal.MAKE_FRIENDS, "for the goal they focus on");

		var item = Registries.ITEM.get(new Identifier(r.itemId));
		PlayerEntity player = sneakingPlayer(ctx, new ItemStack(item, r.count + 2));
		check(VillagerHooks.onInteract(player, v, Hand.MAIN_HAND) == ActionResult.SUCCESS, "handled");
		check(p.goals.request == null, "request fulfilled");
		check(player.getMainHandStack().getCount() == 2, "took only what was needed");
		check(player.getInventory().count(Items.EMERALD) == r.rewardEmeralds, "paid " + r.rewardEmeralds + " emeralds");
		Relationship rel = p.relationships.get(player.getUuid());
		check(rel != null && rel.affinity >= 20, "grateful: " + (rel == null ? null : rel.affinity));
		check(p.memories.has(MemoryType.HELPED_BY), "remembers the help");
		check(p.knowledge.all().stream().anyMatch(f -> player.getUuid().equals(f.subject()) && f.sentiment() > 0), "good news to spread");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void giftsMakeFriends(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = process(ctx, v);
		p.goals.request = null;
		PlayerEntity player = sneakingPlayer(ctx, new ItemStack(Items.POPPY, 3));
		VillagerHooks.onInteract(player, v, Hand.MAIN_HAND);
		float first = p.relationships.get(player.getUuid()).affinity;
		check(first > 0, "likes the flower");
		check(player.getMainHandStack().getCount() == 2, "took one");
		VillagerHooks.onInteract(player, v, Hand.MAIN_HAND);
		float second = p.relationships.get(player.getUuid()).affinity - first;
		check(second > 0 && second < first, "a second gift the same day counts less");
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIRT, 5));
		VillagerHooks.onInteract(player, v, Hand.MAIN_HAND);
		check(player.getMainHandStack().getCount() == 5, "doesn't want dirt");
		player.setSneaking(false);
		check(VillagerHooks.onInteract(player, v, Hand.MAIN_HAND) == ActionResult.PASS, "without sneaking, trading works as usual");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void killingAVillagerMakesTheFamilySeekJustice(TestContext ctx) {
		VillagerEntity victim = villager(ctx, 1, 1);
		VillagerEntity sibling = villager(ctx, 3, 1);
		VillagerEntity witness = villager(ctx, 5, 1);
		VillagerProfile pv = process(ctx, victim);
		VillagerProfile ps = process(ctx, sibling);
		VillagerProfile pw = process(ctx, witness);
		setAge(ctx, ps, 12);
		ps.traits.remove(Trait.FORGIVING);
		ps.relationships.getOrCreate(pv.profileId, pv.displayName()).tags.add(RelationTag.SIBLING);
		PlayerEntity player = sneakingPlayer(ctx, new ItemStack(Items.POPPY, 6));
		victim.damage(ctx.getWorld().getDamageSources().playerAttack(player), 1000f);

		check(ps.goals.active().contains(LifeGoal.SEEK_JUSTICE), "the sibling seeks justice");
		check(ps.goals.justice.againstPlayer() && player.getUuid().equals(ps.goals.justice.playerId()), "against the killer");
		Relationship toKiller = ps.relationships.get(player.getUuid());
		check(toKiller != null && toKiller.tags.contains(RelationTag.WRONGED_BY) && toKiller.affinity < -30, "hates the killer");
		check(pw.knowledge.knows("killed:" + pv.profileId), "the witness saw it");
		check(pw.relationships.get(player.getUuid()).affinity < 0, "and thinks less of the killer");

		// making amends
		ps.goals.nextRequestAfter = null;
		process(ctx, sibling);
		Request apology = ps.goals.request;
		check(apology != null && player.getUuid().equals(apology.onlyFrom), "will accept an apology only from the killer: " + apology);
		VillagerHooks.onInteract(player, sibling, Hand.MAIN_HAND);
		check(ps.goals.request == null, "apology accepted");
		check(ps.relationships.get(player.getUuid()).affinity > toKiller.affinity - 1 && ps.relationships.get(player.getUuid()).affinity > -30,
				"feels better about them");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void monstersSlainNearbyCountTowardJustice(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = process(ctx, v);
		p.goals.seekJustice(new Goals.Justice("mob:minecraft:zombie", "zombies", "Alva", 0));
		ZombieEntity zombie = ctx.spawnEntity(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
		zombie.kill();
		check(p.goals.justice.kills() == 1, "counted: " + p.goals.justice.kills());
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void sweetheartsBecomePartners(TestContext ctx) {
		VillagerEntity a = villager(ctx, 1, 1);
		VillagerEntity b = villager(ctx, 2, 1);
		VillagerProfile pa = process(ctx, a);
		VillagerProfile pb = process(ctx, b);
		setAge(ctx, pa, 10);
		setAge(ctx, pb, 10);
		pa.traits.add(Trait.ROMANTIC);
		for (VillagerProfile[] pair : new VillagerProfile[][]{{pa, pb}, {pb, pa}}) {
			Relationship r = pair[0].relationships.getOrCreate(pair[1].profileId, pair[1].displayName());
			r.affinity = 85;
			r.trust = 70;
			r.familiarity = 60;
		}
		pa.lastSimTick = ctx.getWorld().getTime() - 500; // they've spent a while together
		process(ctx, a);
		check(pa.relationships.get(pb.profileId).tags.contains(RelationTag.PARTNER), "partners");
		check(pb.relationships.get(pa.profileId).tags.contains(RelationTag.PARTNER), "both ways");
		check(pa.memories.has(MemoryType.FOUND_PARTNER) && pb.memories.has(MemoryType.FOUND_PARTNER), "a moment to remember");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void rumoursSpreadAndChangeMinds(TestContext ctx) {
		VillagerEntity a = villager(ctx, 1, 1);
		VillagerEntity b = villager(ctx, 2, 1);
		VillagerProfile pa = process(ctx, a);
		VillagerProfile pb = process(ctx, b);
		pa.traits.add(Trait.GOSSIP);
		UUID player = UUID.randomUUID();
		pa.knowledge.learn(Rumours.aboutPlayer("killed:test", "Grim killed Alva", player, "Grim", -1f, data(ctx).calendar.now()));
		Relationship r = pa.relationships.getOrCreate(pb.profileId, pb.displayName());
		// chance is involved: keep them talking, tick after tick, until it's passed on
		// (addInstantFinalTask retries every tick until it passes; addFinalTask insists on the first tick)
		ctx.addInstantFinalTask(() -> {
			if (!pb.knowledge.knows("killed:test")) {
				r.familiarity = 60;
				r.trust = 80;
				r.affinity = 50;
				pa.lastSimTick = ctx.getWorld().getTime() - 3000;
				process(ctx, a);
			}
			check(pb.knowledge.knows("killed:test"), "heard the rumour");
			check(!pb.knowledge.get("killed:test").firsthand(), "second-hand");
			Relationship toPlayer = pb.relationships.get(player);
			check(toPlayer != null && toPlayer.affinity < 0, "now distrusts the player they never met");
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void journeymenSpecialiseAndLearnTechniques(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		v.setVillagerData(v.getVillagerData().withProfession(VillagerProfession.FARMER));
		VillagerProfile p = process(ctx, v);
		setAge(ctx, p, 12);
		p.skills.set(Skill.FARMING, 45);
		process(ctx, v);
		check(p.specialisation != null, "specialised");
		check(p.knowledge.techniques("farming") == 1, "knows journeyman techniques: " + p.knowledge.techniques("farming"));
		ctx.complete();
	}
}
