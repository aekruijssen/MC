package akru.villagers.village;

import akru.villagers.Villagers;
import akru.villagers.core.WorldData;
import akru.villagers.village.build.Builder;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Layout;
import akru.villagers.village.build.Palette;
import akru.villagers.village.build.PathFinder;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationPropertyHelper;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.noise.NoiseConfig;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Lays a village's roads in the world. See {@link Roads}. Lanes and streets in the village are
 * found on the loaded land, around its buildings, and laid by its builders as they reach them.
 * Trails between villages are found on the land as the world generates it (so the chunks needn't
 * be loaded), on a worker thread, and laid by road crews a few blocks at a time wherever the land is
 * loaded and no one is standing right there.
 */
public final class RoadLife {
	/** How close a builder must be to lay a step. */
	public static final double REACH = 3.5;
	/** Trails are for villages no further apart than this. */
	public static final int MAX_TRAIL = 900;
	/** A road crew keeps this far from players, so the road isn't seen to appear from nowhere. */
	static final double CREW_SHY = 12;
	/** Trail steps a crew lays at a time. */
	static final int CREW_STEPS = 6;

	public enum Result { LAID, SKIPPED, JOINED, WAIT }

	/** Trails being found, by "dimension:a-b". */
	private static final Map<String, CompletableFuture<List<int[]>>> FINDING = new HashMap<>();
	/** The generated land's surface, by world seed and dimension, as trail searches have read it. */
	private static final Map<String, it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap> LAND = new java.util.concurrent.ConcurrentHashMap<>();
	/** Columns of generated land kept, at most (about 20 MB). */
	static final int LAND_CACHE = 1_500_000;
	/** Trails waiting to be found at once, at most; the rest wait for another day. */
	static final int MAX_FINDING = 2;
	/**
	 * Trails are found on a thread of their own, at low priority: searching the generated land is
	 * slow, and on the game's worker threads it would starve the chunks the players are loading.
	 */
	private static final java.util.concurrent.ExecutorService TRAILS = java.util.concurrent.Executors.newSingleThreadExecutor(job -> {
		Thread t = new Thread(job, "Villagers trail finder");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private RoadLife() {
	}

	/**
	 * Each day: a lane from each door to the nearest street, a street from the middle out to where
	 * each trail leaves, and (for the lower-numbered village of each pair) a trail toward each
	 * village known by land.
	 */
	public static void plan(ServerWorld world, WorldData data, Village v) {
		if (v.center == null) {
			return;
		}
		Roads r = v.roads;
		if (r.upgrade()) {
			data.markDirty();
		}
		Building square = v.building(BuildingKind.PLAZA);
		int[] heart = square != null ? new int[]{square.x + square.width / 2, square.z + square.depth / 2} : new int[]{v.center.getX(), v.center.getZ()};
		long seed = world.getSeed() ^ v.id;
		PathFinder.Terrain land = streets(world, v);
		for (Building b : v.buildings) {
			if (b.kind == BuildingKind.PLAZA) {
				continue;
			}
			int[] door = b.door();
			String key = "door:" + door[0] + "," + door[2];
			if (r.planned.contains(key)) {
				continue;
			}
			List<int[]> lane = PathFinder.find(land, door[0], door[2], heart[0], heart[1], true, PathFinder.Options.street(seed));
			if (lane != null && lane.size() > 1) {
				r.planStreet(key, lane, 1, true, 0);
			} else {
				r.planned.add(key);
			}
		}
		for (Edge e : data.world.edges) {
			if (!e.known || !e.passable || (e.a != v.id && e.b != v.id) || "by sea".equals(e.route) || e.distance > MAX_TRAIL) {
				continue;
			}
			Village other = data.village(e.other(v.id));
			WorldState.Node n = data.world.nodes.get(e.other(v.id));
			if (other == null || other.center == null || n == null || !n.dimension.equals(v.dimension)) {
				continue;
			}
			int[] out = edge(v, other);
			// the main street out to where the trail leaves, laid from the middle outward
			String street = "street:to:" + other.id;
			if (!r.planned.contains(street)) {
				List<int[]> way = PathFinder.find(land, out[0], out[1], heart[0], heart[1], true, PathFinder.Options.street(seed));
				if (way != null && way.size() > 1) {
					java.util.Collections.reverse(way);
					r.planStreet(street, way, 2, false, Roads.STREET_LAMP_EVERY);
				} else {
					r.planned.add(street);
				}
			}
			if (v.id < other.id && !r.planned.contains("to:" + other.id)) {
				find(world, v, other, (int) Math.round(e.distance / 10) * 10);
			}
		}
	}

	/** Where the trail from one village toward another leaves it: out past its buildings, that way. */
	static int[] edge(Village v, Village toward) {
		Layout.Context c = new Layout.Context(v.center.getX(), v.center.getZ(), v.buildings, List.of(), 0);
		int r = Math.max(20, Math.min(Layout.MAX_REACH, c.radius() + 6));
		double dx = toward.center.getX() - v.center.getX();
		double dz = toward.center.getZ() - v.center.getZ();
		double len = Math.max(1, Math.hypot(dx, dz));
		return new int[]{(int) Math.round(v.center.getX() + dx / len * r), (int) Math.round(v.center.getZ() + dz / len * r)};
	}

	/** Starts finding the trail between two villages on a worker thread. */
	static void find(ServerWorld world, Village a, Village b, int distance) {
		String key = a.dimension + ":" + a.id + "-" + b.id;
		if (FINDING.containsKey(key) || FINDING.size() >= MAX_FINDING) {
			return;
		}
		int[] from = edge(a, b);
		int[] to = edge(b, a);
		PathFinder.Terrain land = generated(world);
		long seed = world.getSeed() ^ (a.id * 31L + b.id);
		FINDING.put(key, CompletableFuture.supplyAsync(() -> PathFinder.find(land, from[0], from[1], to[0], to[1], false, PathFinder.Options.trail(seed)),
				TRAILS));
	}

	/** Every tick: takes in trails that have been found, and now and then lets the road crews lay some. */
	public static void tick(MinecraftServer server) {
		if (server.getTicks() % 20 != 0) {
			return;
		}
		WorldData data = WorldData.get(server);
		if (!FINDING.isEmpty()) {
			Iterator<Map.Entry<String, CompletableFuture<List<int[]>>>> it = FINDING.entrySet().iterator();
			while (it.hasNext()) {
				var en = it.next();
				if (!en.getValue().isDone()) {
					continue;
				}
				it.remove();
				List<int[]> way;
				try {
					way = en.getValue().join();
				} catch (RuntimeException ex) {
					Villagers.LOGGER.warn("Couldn't find a trail for {}", en.getKey(), ex);
					way = null;
				}
				String[] ids = en.getKey().substring(en.getKey().lastIndexOf(':') + 1).split("-");
				Village a = data.village(Integer.parseInt(ids[0]));
				Village b = data.village(Integer.parseInt(ids[1]));
				if (a != null && b != null) {
					share(a, b, way);
					data.markDirty();
				}
			}
		}
		if (server.getTicks() % 40 != 0) {
			return;
		}
		for (Village v : data.villages()) {
			if (v.roads.trail.isEmpty()) {
				continue;
			}
			ServerWorld world = VillageLife.world(server, v);
			if (world != null && crew(world, v, CREW_STEPS, false) > 0) {
				data.markDirty();
			}
		}
	}

	/** Splits a found trail between the two villages: each lays its own half, outward. */
	static void share(Village a, Village b, @Nullable List<int[]> way) {
		if (way == null || way.size() < 8) {
			a.roads.planned.add("to:" + b.id);
			b.roads.planned.add("to:" + a.id);
			Villagers.LOGGER.info("No trail could be found between {} (#{}) and {} (#{})", a.name, a.id, b.name, b.id);
			return;
		}
		int mid = way.size() / 2;
		int distance = (int) Math.round(way.size() / 10.0) * 10;
		List<int[]> mine = new java.util.ArrayList<>(way.subList(0, mid + 1));
		List<int[]> theirs = new java.util.ArrayList<>(way.subList(mid, way.size()));
		java.util.Collections.reverse(theirs);
		a.roads.planTrail("to:" + b.id, mine, 2, b.name + "\n" + distance + " blocks");
		b.roads.planTrail("to:" + a.id, theirs, 2, a.name + "\n" + distance + " blocks");
		Villagers.LOGGER.info("Planned a {}-block trail between {} and {}", way.size(), a.name, b.name);
	}

	/**
	 * Lays up to {@code max} of the village's trail steps that are loaded (and, unless {@code anyway},
	 * not right by a player). Returns how many it laid.
	 */
	public static int crew(ServerWorld world, Village v, int max, boolean anyway) {
		int laid = 0;
		int looked = 0;
		Iterator<Roads.Step> it = v.roads.trail.iterator();
		while (it.hasNext() && laid < max && looked++ < 400) {
			Roads.Step s = it.next();
			if (!world.getChunkManager().isChunkLoaded(s.x >> 4, s.z >> 4)) {
				continue;
			}
			if (!anyway && world.getClosestPlayer(s.x + 0.5, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, s.x, s.z), s.z + 0.5, CREW_SHY,
					false) != null) {
				continue;
			}
			Result r = lay(world, v, s);
			if (r == Result.WAIT) {
				continue;
			}
			it.remove();
			if (r == Result.LAID) {
				v.roads.laid++;
				laid++;
			}
		}
		return laid;
	}

	/** The loaded land in and around a village, for its lanes and streets: they go round its buildings and anything built. */
	static PathFinder.Terrain streets(ServerWorld world, Village v) {
		Map<Long, int[]> cache = new HashMap<>();
		return new PathFinder.Terrain() {
			/** {height, kind}: kind 0 ground, 1 water, 2 road, 3 blocked. */
			private int[] look(int x, int z) {
				return cache.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> {
					if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
						return new int[]{PathFinder.UNKNOWN, 3};
					}
					int h = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
					BlockState top = world.getBlockState(new BlockPos(x, h - 1, z));
					for (Building b : v.buildings) {
						if (b.kind != BuildingKind.PLAZA && x >= b.x && x < b.x + b.width && z >= b.z && z < b.z + b.depth) {
							return new int[]{h, 3};
						}
					}
					if (top.isOf(Blocks.WATER)) {
						return new int[]{h, 1};
					}
					if (Builder.road(top)) {
						return new int[]{h, 2};
					}
					if (Builder.natural(top) || top.isOf(Blocks.SNOW)) {
						return new int[]{h, 0};
					}
					return new int[]{h, 3};
				});
			}

			@Override
			public int height(int x, int z) {
				return look(x, z)[0];
			}

			@Override
			public boolean water(int x, int z) {
				return look(x, z)[1] == 1;
			}

			@Override
			public boolean blocked(int x, int z) {
				return look(x, z)[1] == 3;
			}

			@Override
			public boolean road(int x, int z) {
				return look(x, z)[1] == 2;
			}
		};
	}

	/**
	 * The land as the world generator makes it, readable from any thread and without loading
	 * chunks: its surface (the water's, where there's water) and whether that's water.
	 */
	static PathFinder.Terrain generated(ServerWorld world) {
		ChunkGenerator gen = world.getChunkManager().getChunkGenerator();
		NoiseConfig noise = world.getChunkManager().getNoiseConfig();
		// the generated land never changes, so it's kept between searches (neighbouring trails cross
		// the same ground); only the trail thread reads or writes it
		it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap cache = LAND.computeIfAbsent(world.getSeed() + ":" + world.getRegistryKey().getValue(),
				k -> new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap());
		return new PathFinder.Terrain() {
			/** The surface height, times two, plus one where it's water. */
			private int look(int x, int z) {
				long k = BlockPos.asLong(x, 0, z);
				if (cache.containsKey(k)) {
					return cache.get(k);
				}
				if (cache.size() >= LAND_CACHE) {
					cache.clear();
				}
				int surface = gen.getHeight(x, z, Heightmap.Type.WORLD_SURFACE_WG, world, noise);
				int floor = gen.getHeight(x, z, Heightmap.Type.OCEAN_FLOOR_WG, world, noise);
				int v = surface * 2 + (surface > floor ? 1 : 0);
				cache.put(k, v);
				return v;
			}

			@Override
			public int height(int x, int z) {
				return Math.floorDiv(look(x, z), 2);
			}

			@Override
			public boolean water(int x, int z) {
				return Math.floorMod(look(x, z), 2) == 1;
			}

			@Override
			public boolean blocked(int x, int z) {
				return false;
			}

			@Override
			public boolean road(int x, int z) {
				return false;
			}
		};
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
		if (g.isOf(Blocks.SNOW)) {
			// a dusting of snow is swept off
			world.setBlockState(ground, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
			ground = ground.down();
			g = world.getBlockState(ground);
		}
		for (Building b : v.buildings) {
			// inside the walls (the strip round them is fine: the door's step is there)
			if (b.kind != BuildingKind.PLAZA && s.x >= b.x && s.x < b.x + b.width && s.z >= b.z && s.z < b.z + b.depth) {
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

	/** What a road becomes on this ground: path on earth and sand, gravel over bare rock, planks over water; null to leave it. */
	@Nullable
	static BlockState surface(BlockState g, boolean solidBelow, Palette pal) {
		if (g.isOf(Blocks.WATER)) {
			return pal.floor().getDefaultState();
		}
		if (g.isOf(Blocks.GRASS_BLOCK) || g.isOf(Blocks.DIRT) || g.isOf(Blocks.COARSE_DIRT) || g.isOf(Blocks.PODZOL) || g.isOf(Blocks.MYCELIUM)
				|| g.isOf(Blocks.ROOTED_DIRT) || g.isOf(Blocks.SAND) || g.isOf(Blocks.RED_SAND) || g.isOf(Blocks.SNOW_BLOCK)
				|| g.isOf(Blocks.MOSS_BLOCK)) {
			return Blocks.DIRT_PATH.getDefaultState();
		}
		if (g.isOf(Blocks.MUD)) {
			return Blocks.PACKED_MUD.getDefaultState();
		}
		if ((g.isIn(BlockTags.BASE_STONE_OVERWORLD) || g.isIn(BlockTags.TERRACOTTA)) && solidBelow) {
			return Blocks.GRAVEL.getDefaultState();
		}
		return null;
	}

	private static Result path(ServerWorld world, BlockPos ground, BlockState g, Palette pal, boolean joins) {
		if (Builder.road(g) || g.isOf(Blocks.GRAVEL) || g.isOf(Blocks.PACKED_MUD) || g.isOf(pal.floor()) && world.getBlockState(ground.down()).isOf(Blocks.WATER)) {
			return joins ? Result.JOINED : Result.SKIPPED;
		}
		BlockState road = surface(g, world.getBlockState(ground.down()).isSolidBlock(world, ground.down()), pal);
		if (road == null) {
			return Result.SKIPPED; // never over crops, floors or anything built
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
		world.playSound(null, ground, road.isOf(Blocks.DIRT_PATH) ? SoundEvents.ITEM_SHOVEL_FLATTEN : road.isOf(Blocks.GRAVEL)
				? SoundEvents.BLOCK_GRAVEL_PLACE : SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.8f, 1f);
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
