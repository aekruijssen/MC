package akru.villagers.village;

import akru.villagers.core.WorldData;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.Palette;
import akru.villagers.village.build.Roads;
import akru.villagers.world.Edge;
import akru.villagers.world.WorldState;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SignBlock;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationPropertyHelper;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

/** Lays a village's roads in the world as its builders reach each step. See {@link Roads}. */
public final class RoadLife {
	/** How close a builder must be to lay a step. */
	public static final double REACH = 3.5;

	public enum Result { LAID, SKIPPED, JOINED, WAIT }

	private RoadLife() {
	}

	/** Each day: a path for each building to the centre, and a trail toward each village known by land. */
	public static void plan(WorldData data, Village v) {
		if (v.center == null) {
			return;
		}
		Roads r = v.roads;
		for (Building b : v.buildings) {
			int[] door = b.door();
			r.planDoor(door[0], door[2], v.center.getX(), v.center.getZ());
		}
		for (Edge e : data.world.edges) {
			if (!e.known || !e.passable || (e.a != v.id && e.b != v.id) || "by sea".equals(e.route)) {
				continue;
			}
			Village other = data.village(e.other(v.id));
			WorldState.Node n = data.world.nodes.get(e.other(v.id));
			if (other == null || n == null || !n.dimension.equals(v.dimension)) {
				continue;
			}
			r.planTrail(other.id, other.name, v.center.getX(), v.center.getZ(), n.x, n.z, (int) Math.round(e.distance / 10) * 10);
		}
	}

	/** Where the next step is, standing height, or null if there's nothing to lay (or it isn't loaded). */
	@Nullable
	public static BlockPos next(ServerWorld world, Village v) {
		Roads.Step s = v.roads.next();
		if (s == null || !world.getChunkManager().isChunkLoaded(s.x >> 4, s.z >> 4)) {
			return null;
		}
		return new BlockPos(s.x, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, s.x, s.z), s.z);
	}

	/** A builder at work: lays the next step or two if they're close enough. True if they did. */
	public static boolean work(ServerWorld world, VillagerEntity builder, Village v, WorldData data) {
		boolean any = false;
		for (int i = 0; i < 3; i++) {
			BlockPos at = next(world, v);
			if (at == null || !at.isWithinDistance(builder.getPos(), REACH + i)) {
				break;
			}
			Roads.Step s = v.roads.next();
			Result r = lay(world, v, s);
			if (r == Result.WAIT) {
				break;
			}
			v.roads.done(r == Result.LAID);
			if (r == Result.JOINED) {
				v.roads.joined(s.road);
			}
			if (r == Result.LAID) {
				builder.swingHand(Hand.MAIN_HAND);
				any = true;
				if (s.kind == Roads.Kind.SIGN) {
					break;
				}
			}
		}
		if (any) {
			data.markDirty();
		}
		return any;
	}

	/** Lays one step: a path block, a bridge plank over water, a lamp post or a signpost. */
	public static Result lay(ServerWorld world, Village v, Roads.Step s) {
		if (!world.getChunkManager().isChunkLoaded(s.x >> 4, s.z >> 4)) {
			return Result.WAIT;
		}
		int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, s.x, s.z);
		BlockPos ground = new BlockPos(s.x, top - 1, s.z);
		BlockState g = world.getBlockState(ground);
		for (Building b : v.buildings) {
			if (b.contains(s.x, ground.getY(), s.z)) {
				return Result.SKIPPED;
			}
		}
		Palette pal = Palette.of(VillageLife.style(v));
		return switch (s.kind) {
			case PATH -> path(world, ground, g, pal, s.joins);
			case LAMP -> post(world, ground, g, pal, null, 0);
			case SIGN -> post(world, ground, g, pal, s.text, s.yaw);
		};
	}

	private static Result path(ServerWorld world, BlockPos ground, BlockState g, Palette pal, boolean joins) {
		if (g.isOf(Blocks.DIRT_PATH) || g.isOf(pal.floor()) && world.getBlockState(ground.down()).isOf(Blocks.WATER)) {
			return joins ? Result.JOINED : Result.SKIPPED;
		}
		BlockState road;
		if (g.isOf(Blocks.WATER) && g.getFluidState().isStill()) {
			road = pal.floor().getDefaultState(); // a plank bridge at the water's surface
		} else if (g.isOf(Blocks.GRASS_BLOCK) || g.isOf(Blocks.DIRT) || g.isOf(Blocks.COARSE_DIRT) || g.isOf(Blocks.PODZOL) || g.isOf(Blocks.MYCELIUM)
				|| g.isOf(Blocks.ROOTED_DIRT)) {
			road = Blocks.DIRT_PATH.getDefaultState();
		} else if (g.isOf(Blocks.SAND) || g.isOf(Blocks.RED_SAND)) {
			road = Blocks.SMOOTH_SANDSTONE.getDefaultState();
		} else if (g.isOf(Blocks.SNOW_BLOCK) || g.isOf(Blocks.MUD)) {
			road = Blocks.PACKED_MUD.getDefaultState();
		} else {
			return Result.SKIPPED; // stone, gravel and the like are road enough; never over crops or floors
		}
		BlockPos above = ground.up();
		BlockState a = world.getBlockState(above);
		if (!a.isAir()) {
			if (!a.isReplaceable() || !a.getFluidState().isEmpty()) {
				return Result.SKIPPED;
			}
			world.setBlockState(above, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
			// tall grass and flowers have a top half too
			if (!world.getBlockState(above.up()).isAir() && world.getBlockState(above.up()).isReplaceable()) {
				world.setBlockState(above.up(), Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
			}
		}
		world.setBlockState(ground, road, Block.NOTIFY_ALL);
		world.playSound(null, ground, road.isOf(Blocks.DIRT_PATH) ? SoundEvents.ITEM_SHOVEL_FLATTEN : SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.8f, 1f);
		return Result.LAID;
	}

	/** A fence post with a lantern on it, or with a sign pointing the way. */
	private static Result post(ServerWorld world, BlockPos ground, BlockState g, Palette pal, @Nullable String text, float yaw) {
		if (!g.isSolidBlock(world, ground) || g.isIn(BlockTags.LEAVES) || g.isIn(BlockTags.LOGS)) {
			return Result.SKIPPED;
		}
		BlockPos post = ground.up();
		BlockPos head = post.up();
		for (BlockPos p : new BlockPos[]{post, head}) {
			BlockState st = world.getBlockState(p);
			if (!st.isAir() && !(st.isReplaceable() && st.getFluidState().isEmpty())) {
				return Result.SKIPPED;
			}
		}
		world.setBlockState(post, pal.fence().getDefaultState(), Block.NOTIFY_ALL);
		if (text == null) {
			world.setBlockState(head, Blocks.LANTERN.getDefaultState(), Block.NOTIFY_ALL);
			world.playSound(null, head, SoundEvents.BLOCK_LANTERN_PLACE, SoundCategory.BLOCKS, 0.8f, 1f);
			return Result.LAID;
		}
		Block sign = standingSign(pal);
		world.setBlockState(head, sign.getDefaultState().with(SignBlock.ROTATION, RotationPropertyHelper.fromYaw(yaw + 180)), Block.NOTIFY_ALL);
		if (world.getBlockEntity(head) instanceof SignBlockEntity se) {
			SignText t = new SignText();
			String[] lines = text.split("\n");
			t = t.withMessage(0, Text.literal("To"));
			for (int i = 0; i < Math.min(3, lines.length); i++) {
				t = t.withMessage(i + 1, Text.literal(lines[i]));
			}
			se.setText(t, true);
			se.setText(t, false);
			se.setWaxed(true);
			se.markDirty();
		}
		world.playSound(null, head, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.8f, 1f);
		return Result.LAID;
	}

	static Block standingSign(Palette pal) {
		Identifier id = Registries.BLOCK.getId(pal.wallSign());
		Block b = Registries.BLOCK.get(new Identifier(id.getNamespace(), id.getPath().replace("_wall_sign", "_sign")));
		return b instanceof SignBlock ? b : Blocks.OAK_SIGN;
	}
}
