package akru.villagers.village;

import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Farms;
import net.minecraft.block.BeehiveBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Farm work in the world: the farmer harvesting ripe crops and sowing again, cutting cane, picking
 * berries and taking honey from the hives; the butcher milking and collecting eggs; the shepherd
 * shearing; the fisher at the pond. What they gather goes in their pockets, to be carried to the
 * stores (or the tavern, or the library) at the end of the day. Farms keep their animals: a herd
 * that's dwindled is made up again (they breed, after all).
 */
public final class FarmLife {
	/** How much a farm worker carries before they've done enough for one round. */
	static final int POCKETS = 32;

	private FarmLife() {
	}

	/** The farm of their trade nearest them, or null. */
	@Nullable
	public static Building farmFor(Village v, String profession, BlockPos near) {
		Building best = null;
		double bestD = Double.MAX_VALUE;
		for (Building b : v.buildings) {
			if (Farms.works(profession, b.kind)) {
				int[] c = b.centre();
				double d = near.getSquaredDistance(c[0], c[1], c[2]);
				if (d < bestD) {
					best = b;
					bestD = d;
				}
			}
		}
		return best;
	}

	static Box box(Building b) {
		return new Box(b.x, b.y - 2, b.z, b.x + b.width, b.y + 6, b.z + b.depth);
	}

	/** Where to work next on the farm: a ripe crop, bush or hive, else the middle of the farm. */
	public static BlockPos spot(ServerWorld world, Building b) {
		BlockPos ripe = ripe(world, b);
		if (ripe != null) {
			return ripe;
		}
		int[] c = b.centre();
		return new BlockPos(c[0], c[1], c[2]);
	}

	/** Something ready to harvest on a crop farm, orchard or apiary, or null. */
	@Nullable
	static BlockPos ripe(ServerWorld world, Building b) {
		for (int x = b.x; x < b.x + b.width; x++) {
			for (int z = b.z; z < b.z + b.depth; z++) {
				for (int y = b.y + 1; y <= b.y + 2; y++) {
					BlockPos p = new BlockPos(x, y, z);
					if (ready(world.getBlockState(p), world.getBlockState(p.down()))) {
						return p;
					}
				}
			}
		}
		return null;
	}

	static boolean ready(BlockState s, BlockState below) {
		if (s.getBlock() instanceof CropBlock c) {
			return c.isMature(s);
		}
		if (s.isOf(Blocks.SWEET_BERRY_BUSH)) {
			return s.get(SweetBerryBushBlock.AGE) >= 3;
		}
		if (s.isOf(Blocks.BEEHIVE) || s.isOf(Blocks.BEE_NEST)) {
			return s.get(BeehiveBlock.HONEY_LEVEL) >= BeehiveBlock.FULL_HONEY_LEVEL;
		}
		return s.isOf(Blocks.SUGAR_CANE) && below.isOf(Blocks.SUGAR_CANE);
	}

	/**
	 * A spell of work at the farm, where the worker stands: harvest what's ripe in reach and sow it
	 * again, tend the animals. Returns the item to hold while doing it (a hoe, shears, a bucket), or
	 * null if there was nothing to do.
	 */
	@Nullable
	public static Item work(ServerWorld world, VillagerEntity v, Building b) {
		if (pocketed(v) >= POCKETS) {
			return null; // enough for one round: off to the stores with it
		}
		return switch (b.kind) {
			case CROP_FARM, ORCHARD, BEE_FARM -> harvest(world, v, b);
			case COW_FARM -> milk(world, v, b);
			case SHEEP_FARM -> shear(world, v, b);
			case POULTRY_FARM -> eggs(world, v, b);
			case FISH_FARM -> fish(world, v, b);
			default -> null;
		};
	}

	static int pocketed(VillagerEntity v) {
		int n = 0;
		var inv = v.getInventory();
		for (int i = 0; i < inv.size(); i++) {
			n += inv.getStack(i).getCount();
		}
		return n;
	}

	static void pocket(VillagerEntity v, ItemStack s) {
		ItemStack left = v.getInventory().addStack(s);
		if (!left.isEmpty()) {
			v.dropStack(left);
		}
	}

	/** Harvests what's ripe within reach and sows again (cane is cut above the root, bushes picked, hives emptied). */
	static Item harvest(ServerWorld world, VillagerEntity v, Building b) {
		BlockPos at = v.getBlockPos();
		Item tool = null;
		int done = 0;
		for (BlockPos p : BlockPos.iterate(at.add(-2, -1, -2), at.add(2, 2, 2))) {
			if (done >= 3 || !inside(b, p)) {
				continue;
			}
			BlockState s = world.getBlockState(p);
			if (!ready(s, world.getBlockState(p.down()))) {
				continue;
			}
			BlockPos q = p.toImmutable();
			if (s.getBlock() instanceof CropBlock c) {
				for (ItemStack drop : net.minecraft.block.Block.getDroppedStacks(s, world, q, null)) {
					pocket(v, drop);
				}
				world.setBlockState(q, c.withAge(0), net.minecraft.block.Block.NOTIFY_ALL); // sown again
				world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0);
				world.playSound(null, q, SoundEvents.BLOCK_CROP_BREAK, SoundCategory.BLOCKS, 0.7f, 1f);
				tool = Items.IRON_HOE;
			} else if (s.isOf(Blocks.SWEET_BERRY_BUSH)) {
				pocket(v, new ItemStack(Items.SWEET_BERRIES, 2 + world.random.nextInt(2)));
				world.setBlockState(q, s.with(SweetBerryBushBlock.AGE, 1), net.minecraft.block.Block.NOTIFY_ALL);
				world.playSound(null, q, SoundEvents.BLOCK_SWEET_BERRY_BUSH_PICK_BERRIES, SoundCategory.BLOCKS, 0.8f, 1f);
				if (world.random.nextInt(4) == 0) {
					pocket(v, new ItemStack(Items.APPLE)); // and from the trees
				}
				tool = Items.SWEET_BERRIES;
			} else if (s.isOf(Blocks.BEEHIVE) || s.isOf(Blocks.BEE_NEST)) {
				pocket(v, new ItemStack(Items.HONEY_BOTTLE)); // the bottles are simply to hand
				if (world.random.nextInt(3) == 0) {
					pocket(v, new ItemStack(Items.HONEYCOMB)); // wax for the healer's salves
				}
				world.setBlockState(q, s.with(BeehiveBlock.HONEY_LEVEL, 0), net.minecraft.block.Block.NOTIFY_ALL);
				world.playSound(null, q, SoundEvents.ITEM_BOTTLE_FILL, SoundCategory.BLOCKS, 0.8f, 1f);
				tool = Items.GLASS_BOTTLE;
			} else if (s.isOf(Blocks.SUGAR_CANE)) {
				pocket(v, new ItemStack(Items.SUGAR_CANE));
				world.breakBlock(q, false);
				tool = Items.SUGAR_CANE;
			}
			done++;
		}
		return tool;
	}

	static boolean inside(Building b, BlockPos p) {
		return p.getX() >= b.x && p.getX() < b.x + b.width && p.getZ() >= b.z && p.getZ() < b.z + b.depth;
	}

	static Item milk(ServerWorld world, VillagerEntity v, Building b) {
		List<CowEntity> cows = world.getEntitiesByClass(CowEntity.class, box(b), c -> c.isAlive() && !c.isBaby());
		if (cows.isEmpty() || world.random.nextInt(3) != 0) {
			return cows.isEmpty() ? null : Items.WHEAT;
		}
		CowEntity c = cows.get(world.random.nextInt(cows.size()));
		v.getLookControl().lookAt(c, 30, 30);
		pocket(v, new ItemStack(Items.MILK_BUCKET));
		world.playSound(null, c.getBlockPos(), SoundEvents.ENTITY_COW_MILK, SoundCategory.NEUTRAL, 0.8f, 1f);
		return Items.BUCKET;
	}

	static Item shear(ServerWorld world, VillagerEntity v, Building b) {
		for (SheepEntity s : world.getEntitiesByClass(SheepEntity.class, box(b), s -> s.isAlive() && s.isShearable())) {
			v.getLookControl().lookAt(s, 30, 30);
			s.setSheared(true);
			Item wool = net.minecraft.registry.Registries.ITEM.get(new net.minecraft.util.Identifier("minecraft", s.getColor().getName() + "_wool"));
			pocket(v, new ItemStack(wool == Items.AIR ? Items.WHITE_WOOL : wool, 1 + world.random.nextInt(3)));
			world.playSound(null, s.getBlockPos(), SoundEvents.ENTITY_SHEEP_SHEAR, SoundCategory.NEUTRAL, 0.8f, 1f);
			return Items.SHEARS;
		}
		return null;
	}

	static Item eggs(ServerWorld world, VillagerEntity v, Building b) {
		Item tool = null;
		for (ItemEntity e : world.getEntitiesByClass(ItemEntity.class, box(b), e -> e.getStack().isOf(Items.EGG) || e.getStack().isOf(Items.FEATHER))) {
			pocket(v, e.getStack().copy());
			e.discard();
			tool = Items.EGG;
		}
		if (tool == null && world.random.nextInt(4) == 0
				&& !world.getEntitiesByClass(net.minecraft.entity.passive.ChickenEntity.class, box(b), c -> c.isAlive()).isEmpty()) {
			pocket(v, new ItemStack(Items.EGG)); // found in the straw
			tool = Items.EGG;
		}
		return tool;
	}

	static Item fish(ServerWorld world, VillagerEntity v, Building b) {
		if (world.random.nextInt(4) == 0) {
			pocket(v, new ItemStack(world.random.nextInt(3) == 0 ? Items.SALMON : Items.COD));
			int[] c = b.centre();
			world.spawnParticles(ParticleTypes.SPLASH, c[0] + 0.5, c[1] + 0.2, c[2] + 0.5, 10, 1.5, 0.1, 1.5, 0.1);
			world.playSound(null, new BlockPos(c[0], c[1], c[2]), SoundEvents.ENTITY_FISHING_BOBBER_SPLASH, SoundCategory.NEUTRAL, 0.6f, 1f);
		}
		return Items.FISHING_ROD;
	}

	/**
	 * Keeps a farm's animals: a dwindled herd made up again to its size, penned in the farm and kept
	 * from wandering off or despawning.
	 */
	public static int stock(ServerWorld world, Building b) {
		EntityType<? extends MobEntity> type = switch (b.kind) {
			case COW_FARM -> EntityType.COW;
			case SHEEP_FARM -> EntityType.SHEEP;
			case POULTRY_FARM -> EntityType.CHICKEN;
			case FISH_FARM -> EntityType.COD;
			case BEE_FARM -> EntityType.BEE;
			default -> null;
		};
		if (type == null || !world.getChunkManager().isChunkLoaded(b.x >> 4, b.z >> 4)) {
			return 0;
		}
		Box box = box(b).expand(b.kind == BuildingKind.BEE_FARM ? 12 : 1);
		List<Entity> there = new ArrayList<>(world.getEntitiesByType(type, box, Entity::isAlive));
		int added = 0;
		for (int i = there.size(); i < Farms.herd(b.kind); i++) {
			MobEntity m = type.create(world);
			if (m == null) {
				break;
			}
			BlockPos at = place(world, b, i);
			m.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, world.random.nextFloat() * 360, 0);
			m.setPersistent(); // (bees find the hives beside them for themselves)
			world.spawnEntity(m);
			added++;
		}
		return added;
	}

	@Nullable
	static BlockPos hive(ServerWorld world, Building b) {
		for (int x = b.x; x < b.x + b.width; x++) {
			for (int z = b.z; z < b.z + b.depth; z++) {
				BlockPos p = new BlockPos(x, b.y + 1, z);
				if (world.getBlockState(p).isOf(Blocks.BEEHIVE)) {
					return p;
				}
			}
		}
		return null;
	}

	/** Somewhere inside the farm for an animal: in the water for fish, on the grass for the rest. */
	static BlockPos place(ServerWorld world, Building b, int i) {
		int x = b.x + 2 + Math.floorMod(i * 3, Math.max(1, b.width - 4));
		int z = b.z + 3 + Math.floorMod(i * 2, Math.max(1, b.depth - 5));
		if (b.kind == BuildingKind.FISH_FARM) {
			return new BlockPos(x, b.y, z);
		}
		return new BlockPos(x, b.y + 1, z);
	}
}
