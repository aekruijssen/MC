package akru.villagers.gametest;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
import akru.villagers.village.RuinLife;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.VillageOrigin;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Ruins;
import akru.villagers.world.WorldState;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ruins: an emptied village falls into ruin, and a lost village's ruins are raised. */
public class VillagersRuinGameTests implements FabricGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	/** Runs the test, then puts the land back as it was (these tests reach well past their plots). */
	private static void restoring(TestContext ctx, int r, Runnable test) {
		ServerWorld world = ctx.getWorld();
		Map<BlockPos, BlockState> was = new HashMap<>();
		for (BlockPos p : BlockPos.iterate(-r, -3, -r, r + 8, 14, r + 8)) {
			BlockPos a = ctx.getAbsolutePos(p).toImmutable();
			was.put(a, world.getBlockState(a));
		}
		try {
			test.run();
		} finally {
			was.forEach((a, st) -> {
				if (world.getBlockState(a) != st) {
					world.removeBlockEntity(a);
					world.setBlockState(a, st, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
				}
			});
			Box area = new Box(ctx.getAbsolutePos(new BlockPos(-r - 2, -4, -r - 2)), ctx.getAbsolutePos(new BlockPos(r + 10, 16, r + 10)));
			world.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, area, e -> true).forEach(net.minecraft.entity.Entity::discard);
		}
	}

	private static Village village(TestContext ctx, String name) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = data.newVillage();
		v.name = name + " " + v.id;
		v.cultureId = CultureRegistry.FALLBACK;
		v.dimension = ctx.getWorld().getRegistryKey().getValue().toString();
		v.center = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		v.origin = VillageOrigin.PLAYER_BUILT;
		v.recordedOn = data.calendar.now();
		return v;
	}

	/** The written book in a chest within {@code r} of {@code at}, if any. */
	private static ItemStack bookNear(ServerWorld world, BlockPos at, int r) {
		for (BlockPos p : BlockPos.iterate(at.add(-r, -4, -r), at.add(r, 8, r))) {
			if (world.getBlockEntity(p) instanceof ChestBlockEntity chest) {
				for (int i = 0; i < chest.size(); i++) {
					if (chest.getStack(i).isOf(Items.WRITTEN_BOOK)) {
						return chest.getStack(i);
					}
				}
			}
		}
		return ItemStack.EMPTY;
	}

	private static int graves(ServerWorld world, BlockPos at, int r) {
		int n = 0;
		for (BlockPos p : BlockPos.iterate(at.add(-r, -3, -r), at.add(r, 6, r))) {
			if (world.getBlockEntity(p) instanceof SignBlockEntity s && s.getFrontText().getMessage(0, false).getString().equals("Here lies")) {
				n++;
			}
		}
		return n;
	}

	private static int count(ServerWorld world, Building b, java.util.function.Predicate<BlockState> what) {
		int n = 0;
		for (BlockPos p : BlockPos.iterate(b.x, b.y, b.z, b.x + b.width - 1, b.y + b.height + 1, b.z + b.depth - 1)) {
			n += what.test(world.getBlockState(p)) ? 1 : 0;
		}
		return n;
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_ruin_abandoned", tickLimit = 100)
	public void anEmptiedVillageFallsIntoRuinWithItsGravesAndDiary(TestContext ctx) {
		restoring(ctx, 34, () -> {
			ServerWorld world = ctx.getWorld();
			WorldData data = WorldData.get(world.getServer());
			Village v = village(ctx, "Emptybury");
			SocietyLife.found(data, v);
			v.populationHistory.put(0, 4);
			var now = data.calendar.now();
			// one of its people, long dead
			var dead = new akru.villagers.villager.VillagerProfile(java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
			dead.givenName = "Hilda";
			dead.familyName = "Moss";
			dead.villageId = v.id;
			dead.birth = now.minusSeasons(200);
			dead.death = now;
			data.putProfile(dead);
			Building house = VillageLife.build(world, data, v, BuildingKind.HOUSE, now, 0, 10);
			check(house != null, "a house");
			int doorsBefore = count(world, house, s -> s.isIn(BlockTags.DOORS));
			check(doorsBefore > 0, "the house has a door");
			int solidBefore = count(world, house, s -> !s.isAir());
			long day = VillageLife.dayIndex(now);
			RuinLife.daily(data, v, List.of(), now);
			check(v.emptySince == day && v.abandoned == null, "empty, but not given up yet");
			v.emptySince = day - Ruins.ABANDON_DAYS;
			RuinLife.daily(data, v, List.of(), now);
			check(v.abandoned != null, "given up as abandoned");
			check(v.pendingRuin.contains("abandon"), "ruin waits for its land");
			check(data.world.ruins.stream().anyMatch(r -> r.name.equals(v.name)), "the world remembers it as a ruin");
			check(RuinLife.ruin(world, data, v), "fell into ruin");
			check(count(world, house, s -> s.isIn(BlockTags.DOORS)) == 0, "the doors are gone");
			check(count(world, house, s -> s.isIn(BlockTags.BEDS)) == 0, "and the beds");
			check(count(world, house, s -> !s.isAir()) < solidBefore, "and the roof is falling in");
			ItemStack book = bookNear(world, v.center, 16);
			check(!book.isEmpty(), "a diary left behind");
			check(book.getNbt().getString("title").contains("Emptybury"), "its last days: " + book.getNbt());
			check(graves(world, v.center, 30) >= 1, "Hilda's grave");
			// people come back
			RuinLife.daily(data, v, List.of(dead), now);
			check(v.abandoned == null, "lived in again");
		});
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_ruin_lost", tickLimit = 100)
	public void aLostVillagesRuinsAreRaisedWithItsTale(TestContext ctx) {
		restoring(ctx, 40, () -> {
			ServerWorld world = ctx.getWorld();
			WorldData data = WorldData.get(world.getServer());
			Village near = village(ctx, "Stillholm");
			WorldState.Ruin ruin = new WorldState.Ruin();
			ruin.name = "Oldwick";
			ruin.dimension = near.dimension;
			BlockPos at = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
			ruin.x = at.getX();
			ruin.z = at.getZ();
			ruin.fate = "raiders from Brook burnt it";
			ruin.yearsAgo = 80;
			ruin.near = near.id;
			List<Building> built = RuinLife.raise(world, data, ruin);
			check(built.size() >= 3, "a well and houses: " + built.size());
			check(built.stream().anyMatch(b -> b.kind == BuildingKind.WATCHTOWER), "and the old watchtower, raiders being its end");
			for (Building b : built) {
				check(count(world, b, s -> s.isIn(BlockTags.DOORS) || s.isIn(BlockTags.BEDS)) == 0, "no doors or beds left in the " + b.kind);
			}
			ItemStack book = bookNear(world, at, 34);
			check(!book.isEmpty(), "a diary in the ruins");
			String pages = book.getNbt().getList("pages", 8).toString();
			check(pages.contains("Oldwick") && pages.contains("torches"), "telling of its end: " + pages);
			check(graves(world, at, 40) >= 2, "its graves");
		});
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_ruin_mend", tickLimit = 100)
	public void aLivingVillageMendsWhatsBroken(TestContext ctx) {
		restoring(ctx, 20, () -> {
			ServerWorld world = ctx.getWorld();
			WorldData data = WorldData.get(world.getServer());
			Village v = village(ctx, "Mendham");
			SocietyLife.found(data, v);
			var now = data.calendar.now();
			Building house = VillageLife.build(world, data, v, BuildingKind.HOUSE, now, 0, 10);
			check(house != null, "a house");
			check(akru.villagers.village.build.Builder.missing(world, house) == 0, "whole when built");
			// a player knocks out a wall and the door, and leaves a block of their own in the gap
			int broken = 0;
			BlockPos mine = null;
			for (BlockPos p : BlockPos.iterate(house.x, house.y + 1, house.z, house.x + house.width - 1, house.y + 2, house.z)) {
				if (!world.getBlockState(p).isAir()) {
					world.setBlockState(p, Blocks.AIR.getDefaultState());
					broken++;
					if (mine == null) {
						mine = p.toImmutable();
					}
				}
			}
			world.setBlockState(mine, Blocks.GOLD_BLOCK.getDefaultState());
			int missing = akru.villagers.village.build.Builder.missing(world, house);
			check(missing >= broken - 1 && missing > 3, "the gap is noticed: " + missing + " of " + broken);
			v.economy = new akru.villagers.village.economy.Economy();
			v.economy.add(akru.villagers.village.economy.Good.WOOD, 100);
			int done = VillageLife.mend(world, v, 4, now);
			check(done == missing, "mended: " + done + " of " + missing);
			check(akru.villagers.village.build.Builder.missing(world, house) == 0, "whole again");
			check(world.getBlockState(mine).isOf(Blocks.GOLD_BLOCK), "and the player's block is left where it is");
			check(v.economy.stock(akru.villagers.village.economy.Good.WOOD) < 100, "paid for in wood");
			// with no wood, nothing's mended
			world.setBlockState(new BlockPos(house.x + 1, house.y + 1, house.z), Blocks.AIR.getDefaultState());
			world.setBlockState(new BlockPos(house.x + 2, house.y + 1, house.z), Blocks.AIR.getDefaultState());
			world.setBlockState(new BlockPos(house.x + 3, house.y + 2, house.z), Blocks.AIR.getDefaultState());
			v.economy.stock.clear();
			check(VillageLife.mend(world, v, 4, now) == 0, "no wood, no mending");
		});
		ctx.complete();
	}
}
