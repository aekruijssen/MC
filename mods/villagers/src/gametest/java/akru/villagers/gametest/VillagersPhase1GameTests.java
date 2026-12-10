package akru.villagers.gametest;

import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerHooks;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.Relationship;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.VillagerProfession;

/** In-game tests for Phase 1 (the individual). */
public class VillagersPhase1GameTests implements FabricGameTest {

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

	/** Make the villager {@code seasons} old (counted back from today). */
	private static void setAge(TestContext ctx, VillagerProfile p, double seasons) {
		p.birth = data(ctx).calendar.now().minusSeasons(seasons);
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void everyVillagerGetsAMind(TestContext ctx) {
		VillagerProfile p = process(ctx, villager(ctx, 1, 1));
		check(p.hasMind(), "has a personality");
		check(!p.traits.isEmpty() && p.traits.size() <= 3, "1-3 traits: " + p.traits);
		check(!p.goals.isEmpty(), "adults have life goals");
		check(!p.lastOptions.isEmpty(), "made a decision");
		check(p.lastOptions.stream().allMatch(o -> !o.reasons().isEmpty()), "every option explains itself");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void childrenStaySmallUntilTheyAreTeenagers(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = process(ctx, v);
		setAge(ctx, p, 2); // Child
		process(ctx, v);
		check(v.isBaby(), "a Child is a small villager");
		check(p.lifeStage(data(ctx).calendar.now()).stage() == LifeStage.CHILD, "stage is Child");
		setAge(ctx, p, 5); // Teenager
		process(ctx, v);
		check(!v.isBaby(), "a Teenager is full size");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void eldersPassAwayAtTheEndOfTheirLife(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = process(ctx, v);
		setAge(ctx, p, LifeStage.LIFESPAN_SEASONS + 0.5);
		process(ctx, v);
		check(p.status == ProfileStatus.DEAD, "dead");
		check(p.deathCause != null && p.deathCause.contains("old age"), "of old age: " + p.deathCause);
		check(v.isRemoved(), "entity removed");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void onlyAdultsHaveChildren(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		v.getInventory().addStack(new ItemStack(Items.BREAD, 4));
		VillagerProfile p = process(ctx, v);
		setAge(ctx, p, 5); // Teenager
		process(ctx, v);
		check(!v.isReadyToBreed(), "teenagers can't breed");
		setAge(ctx, p, 10); // Young adult
		process(ctx, v);
		check(v.isReadyToBreed(), "young adults with food can breed (mood " + p.mood + ", age " + v.getBreedingAge() + ", baby " + v.isBaby() + ", sleeping " + v.isSleeping() + ", bread " + v.getInventory().count(Items.BREAD) + ", stage " + p.lifeStage(data(ctx).calendar.now()).stage() + ")");
		p.mood = Mood.MISERABLE;
		check(!v.isReadyToBreed(), "miserable villagers don't");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void hungryVillagersEat(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		v.getInventory().addStack(new ItemStack(Items.BREAD, 2));
		VillagerProfile p = process(ctx, v);
		p.needs.set(Need.HUNGER, 5);
		process(ctx, v);
		check(p.needs.get(Need.HUNGER) > 20, "ate: hunger " + p.needs.get(Need.HUNGER));
		check(v.getInventory().count(Items.BREAD) == 1, "one bread eaten");
		check(p.recentFoods.contains("minecraft:bread"), "diet recorded");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void neighboursGetToKnowEachOther(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		VillagerEntity a = villager(ctx, 1, 1);
		VillagerEntity b = villager(ctx, 2, 1);
		VillagerProfile pa = process(ctx, a);
		VillagerProfile pb = process(ctx, b);
		pa.personality.set(Axis.WARMTH, 1f);
		pb.personality.set(Axis.WARMTH, 1f);
		pa.lastSimTick = world.getTime() - 20_000; // 20 hours together
		process(ctx, a);
		Relationship r = pa.relationships.get(pb.profileId);
		check(r != null, "knows the neighbour; a=" + a.getBlockPos() + " b=" + b.getBlockPos() + " alive=" + pa.isAlive() + "/" + pb.isAlive() + " mind=" + pb.hasMind() + " rels=" + pa.relationships.size() + " near=" + world.getEntitiesByClass(VillagerEntity.class, a.getBoundingBox().expand(8), e -> e != a).size());
		check(r.familiarity >= 30, "familiar: " + r.familiarity);
		check(r.affinity > 0, "warm people like each other: " + r.affinity);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void familyGrieves(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		WorldData data = data(ctx);
		VillagerEntity parent = villager(ctx, 1, 1);
		VillagerEntity other = villager(ctx, 3, 1);
		VillagerProfile pp = process(ctx, parent);
		process(ctx, other);
		VillagerEntity child = parent.createChild(world, other);
		child.setBaby(true);
		BlockPos pos = ctx.getAbsolutePos(new BlockPos(2, 2, 3));
		child.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
		world.spawnEntity(child);
		VillagerProfile pc = process(ctx, child);
		check(pp.memories.has(MemoryType.BORN_CHILD), "parent remembers the birth");
		check(pp.relationships.get(pc.profileId) != null && pp.relationships.get(pc.profileId).isFamily(), "parent and child are family");

		child.kill();
		check(pp.memories.has(MemoryType.RELATIVE_DIED), "parent remembers the loss");
		check(pp.memories.isGrieving(), "parent is grieving");
		check(data.profile(pc.profileId).status == ProfileStatus.DEAD, "child recorded as dead");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void attacksByPlayersAreRemembered(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = process(ctx, v);
		PlayerEntity player = mockPlayer(ctx);
		v.damage(ctx.getWorld().getDamageSources().playerAttack(player), 1f);
		check(p.memories.has(MemoryType.ATTACKED), "remembers being attacked");
		Relationship r = p.relationships.get(player.getUuid());
		check(r != null && r.isPlayer() && r.affinity < 0, "dislikes the attacker");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void moodChangesPrices(TestContext ctx) {
		VillagerEntity v = villager(ctx, 1, 1);
		v.setVillagerData(v.getVillagerData().withProfession(VillagerProfession.FARMER));
		VillagerProfile p = process(ctx, v);
		PlayerEntity player = mockPlayer(ctx);
		check(!v.getOffers().isEmpty(), "farmer has offers");

		p.mood = Mood.MISERABLE;
		p.traits.clear();
		VillagerHooks.adjustPrices(v, player);
		boolean dearer = v.getOffers().stream().anyMatch(o -> o.getSpecialPrice() > 0);
		check(dearer, "a miserable villager charges more");
		for (TradeOffer o : v.getOffers()) {
			o.clearSpecialPrice();
		}
		p.mood = Mood.INSPIRED;
		VillagerHooks.adjustPrices(v, player);
		check(v.getOffers().stream().allMatch(o -> o.getSpecialPrice() <= 0), "an inspired villager never charges more");
		ctx.complete();
	}

	/** A survival-mode stand-in player (1.20.1 TestContext has no mock-player helper). */
	private static PlayerEntity mockPlayer(TestContext ctx) {
		return new PlayerEntity(ctx.getWorld(), BlockPos.ORIGIN, 0,
				new GameProfile(UUID.randomUUID(), "test-mock-player")) {
			@Override public boolean isSpectator() { return false; }
			@Override public boolean isCreative() { return false; }
		};
	}
}
