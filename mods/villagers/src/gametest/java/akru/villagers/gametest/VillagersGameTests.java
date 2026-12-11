package akru.villagers.gametest;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.village.Village;
import akru.villagers.village.VillageOrigin;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;

/**
 * In-game tests for Phase 0. Run with {@code ./gradlew runGametest} (also part of {@code ./gradlew check}).
 * Each test spawns real entities on a headless server and checks what the mod recorded.
 */
public class VillagersGameTests implements FabricGameTest {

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

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void newVillagerGetsProfileAndName(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = VillagerTracker.process(world, v, data(ctx));

		check(p != null, "profile created");
		check(p.isAlive(), "alive");
		check(!p.bornObserved, "existing villager is recorded, not born");
		check(!p.givenName.isBlank() && !p.givenName.equals("Villager"), "name comes from culture data: " + p.givenName);
		check(p.cultureId.equals(CultureRegistry.forVillagerType(new Identifier(p.villagerType)).id()),
				"culture matches villager type " + p.villagerType + ": " + p.cultureId);
		check(p.lifeStage(data(ctx).calendar.now()).stage().isAdult(), "adult villager gets an adult life stage");
		check(v.hasCustomName() && v.getCustomName().getString().equals(p.displayName()), "name shown on nameplate");
		check(p.history.stream().anyMatch(l -> l.contains("first recorded")), "history records it");

		VillagerProfile again = VillagerTracker.process(world, v, data(ctx));
		check(again == p, "processing again keeps the same profile");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void bornVillagerGetsParentsAndFamilyName(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		WorldData data = data(ctx);
		VillagerEntity a = villager(ctx, 1, 1);
		VillagerEntity b = villager(ctx, 3, 1);
		VillagerProfile pa = VillagerTracker.process(world, a, data);
		VillagerProfile pb = VillagerTracker.process(world, b, data);

		VillagerEntity child = a.createChild(world, b);
		check(child != null, "child created");
		child.setBaby(true);
		BlockPos pos = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
		child.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
		world.spawnEntity(child);
		VillagerProfile pc = VillagerTracker.process(world, child, data);

		check(pc.bornObserved, "seen being born");
		check(pc.parents.contains(pa.profileId) && pc.parents.contains(pb.profileId), "both parents recorded");
		check(pc.familyName.equals(pa.familyName), "takes a parent's family name");
		check(pc.birth.equals(data.calendar.now()), "born today");
		check(pc.lifeStage(data.calendar.now()).stage() == LifeStage.BABY, "is a Baby");
		check(pa.history.stream().anyMatch(l -> l.contains("was born")), "birth is in the parent's history");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void deathIsRecorded(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = VillagerTracker.process(world, v, data(ctx));
		v.kill();

		check(p.status == ProfileStatus.DEAD, "marked dead");
		check(p.death != null && p.deathCause != null && !p.deathCause.isBlank(), "death date and cause recorded");
		check(data(ctx).profile(p.profileId) == p, "kept as a historical record");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void nameTagBecomesNickname(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = VillagerTracker.process(world, v, data(ctx));
		String fullName = p.fullName();

		v.setCustomName(Text.literal("Bob"));
		VillagerTracker.process(world, v, data(ctx));

		check("Bob".equals(p.nickname), "nickname stored");
		check(p.displayName().equals("Bob"), "shown as Bob");
		check(p.fullName().equals(fullName), "real name kept");
		check(v.getCustomName().getString().equals("Bob"), "name tag not overwritten");
		check(p.history.stream().anyMatch(l -> l.contains("now known as Bob")), "rename in history");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void bellMakesAVillage(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		WorldData data = data(ctx);
		BlockPos bellRel = new BlockPos(4, 2, 4);
		ctx.setBlockState(bellRel, Blocks.BELL);
		BlockPos bell = ctx.getAbsolutePos(bellRel);
		// earlier batches reuse this plot: forget villages they left here, so the bell founds a new one
		String dim = world.getRegistryKey().getValue().toString();
		for (Village old : new java.util.ArrayList<>(data.villages())) {
			if (old.isNear(dim, bell, 64)) {
				data.removeVillage(old.id);
			}
		}
		GlobalPos meeting = GlobalPos.create(world.getRegistryKey(), bell);

		VillagerEntity a = villager(ctx, 1, 1);
		VillagerEntity b = villager(ctx, 6, 6);
		a.getBrain().remember(MemoryModuleType.MEETING_POINT, meeting);
		b.getBrain().remember(MemoryModuleType.MEETING_POINT, meeting);
		VillagerProfile pa = VillagerTracker.process(world, a, data);
		VillagerProfile pb = VillagerTracker.process(world, b, data);

		check(pa.villageId >= 0, "villager joined a village");
		check(pa.villageId == pb.villageId, "same bell, same village");
		Village v = data.village(pa.villageId);
		check(v.bells.contains(bell), "bell recorded");
		check(v.members.contains(pa.profileId) && v.members.contains(pb.profileId), "both are members");
		check(v.origin == VillageOrigin.PLAYER_BUILT, "no village structure in the test world: player-built");
		check(v.name != null && !v.name.isBlank(), "village is named");
		check(v.chronicle.stream().anyMatch(l -> l.contains("first recorded")), "chronicle records it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void zombieConversionAndCureKeepIdentity(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		WorldData data = data(ctx);
		VillagerEntity v = villager(ctx, 1, 1);
		VillagerProfile p = VillagerTracker.process(world, v, data);

		ZombieVillagerEntity zombie = v.convertTo(EntityType.ZOMBIE_VILLAGER, false);
		check(zombie != null, "converted");
		check(data.profileByEntity(zombie.getUuid()) == p, "profile follows the zombie");
		check(p.status == ProfileStatus.ZOMBIFIED, "marked zombified");

		VillagerEntity cured = zombie.convertTo(EntityType.VILLAGER, false);
		check(cured != null, "cured");
		check(data.profileByEntity(cured.getUuid()) == p, "same person after curing");
		check(p.status == ProfileStatus.ALIVE, "alive again");
		check(p.history.stream().anyMatch(l -> l.contains("cured")), "cure in history");
		ctx.complete();
	}
}
