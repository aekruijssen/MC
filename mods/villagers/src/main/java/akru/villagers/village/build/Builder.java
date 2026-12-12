package akru.villagers.village.build;

import akru.villagers.Villagers;
import akru.villagers.village.Heraldry;
import net.minecraft.block.BannerBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.WallBannerBlock;
import net.minecraft.block.WallSignBlock;
import net.minecraft.block.entity.BannerBlockEntity;
import net.minecraft.block.entity.BannerPattern;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Puts civic buildings into the world: finds free flat land near the village centre, lays a
 * foundation down to the ground, and builds the blueprint in the village's style. Only builds on
 * natural ground in loaded chunks, never over anything already built or growing there.
 */
public final class Builder {
	/** How high above the ground a site must be free: the tallest building plus the ground's allowed step. */
	static final int CLEAR_HEIGHT = 14;

	private Builder() {
	}

	/** Reads the loaded world for the site finder. */
	public static SiteFinder.Ground ground(ServerWorld world) {
		java.util.Map<Long, Boolean> clearCache = new java.util.HashMap<>();
		java.util.Map<Long, Integer> heightCache = new java.util.HashMap<>();
		return new SiteFinder.Ground() {
			@Override
			public int height(int x, int z) {
				return heightCache.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> groundHeight(world, x, z));
			}

			@Override
			public boolean wild(int x, int z) {
				if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
					return false;
				}
				int h = height(x, z);
				for (int y = h; y < h + CLEAR_HEIGHT; y++) {
					BlockState s = world.getBlockState(new BlockPos(x, y, z));
					if (!s.isAir() && !s.isReplaceable()) {
						return true;
					}
				}
				return false;
			}

			@Override
			public boolean clear(int x, int z) {
				return clearCache.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> check(x, z));
			}

			@Override
			public boolean road(int x, int z) {
				if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
					return false;
				}
				return Builder.road(world.getBlockState(new BlockPos(x, height(x, z) - 1, z)));
			}

			@Override
			public boolean water(int x, int z) {
				if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
					return false;
				}
				int h = height(x, z);
				BlockPos top = new BlockPos(x, h - 1, z);
				return world.getBlockState(top).isOf(Blocks.WATER) && world.getBlockState(top.up()).isAir();
			}

			private boolean check(int x, int z) {
				if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
					return false;
				}
				int h = height(x, z);
				BlockState below = world.getBlockState(new BlockPos(x, h - 1, z));
				if (!natural(below)) {
					return false;
				}
				for (int y = h; y < h + CLEAR_HEIGHT; y++) {
					BlockState s = world.getBlockState(new BlockPos(x, y, z));
					if (!s.isAir() && !(s.isReplaceable() && s.getFluidState().isEmpty()) && !wildGrowth(s)) {
						return false;
					}
				}
				return true;
			}
		};
	}

	/** The ground under any trees: the first free block above the soil or rock. */
	public static int groundHeight(ServerWorld world, int x, int z) {
		int h = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
		int bottom = world.getBottomY();
		if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
			return h;
		}
		while (h > bottom + 1) {
			BlockState s = world.getBlockState(new BlockPos(x, h - 1, z));
			if (!(s.isAir() || wildGrowth(s) || (s.isReplaceable() && s.getFluidState().isEmpty()))) {
				break;
			}
			h--;
		}
		return h;
	}

	/** Trees and bushes and the like: things a builder may fell to make room, unlike anything made. */
	public static boolean wildGrowth(BlockState s) {
		return s.isIn(BlockTags.LOGS) || s.isIn(BlockTags.LEAVES) || s.isIn(BlockTags.FLOWERS) || s.isIn(BlockTags.SAPLINGS)
				|| s.isOf(Blocks.SWEET_BERRY_BUSH) || s.isOf(Blocks.BAMBOO) || s.isOf(Blocks.BAMBOO_SAPLING) || s.isOf(Blocks.VINE)
				|| s.isOf(Blocks.COCOA) || s.isOf(Blocks.BROWN_MUSHROOM) || s.isOf(Blocks.RED_MUSHROOM) || s.isOf(Blocks.BROWN_MUSHROOM_BLOCK)
				|| s.isOf(Blocks.RED_MUSHROOM_BLOCK) || s.isOf(Blocks.MUSHROOM_STEM) || s.isOf(Blocks.CACTUS) || s.isOf(Blocks.SUGAR_CANE)
				|| s.isOf(Blocks.PUMPKIN) || s.isOf(Blocks.MELON) || s.isOf(Blocks.MOSS_CARPET) || s.isOf(Blocks.SNOW)
				|| s.isOf(Blocks.MANGROVE_ROOTS) || s.isOf(Blocks.MUDDY_MANGROVE_ROOTS) || s.isOf(Blocks.AZALEA) || s.isOf(Blocks.FLOWERING_AZALEA)
				|| s.isOf(Blocks.DEAD_BUSH) || s.isOf(Blocks.GLOW_LICHEN) || s.isOf(Blocks.HANGING_ROOTS);
	}

	/**
	 * Fells what grows over a site: every tree block in the columns, and the rest of any tree whose
	 * trunk stood there, so no stumps or floating crowns are left (stray leaves fall in time).
	 */
	static void fell(ServerWorld world, int x0, int z0, int x1, int z1, int fromY, int toY) {
		java.util.ArrayDeque<BlockPos> logs = new java.util.ArrayDeque<>();
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				for (int y = fromY; y <= toY; y++) {
					BlockPos p = new BlockPos(x, y, z);
					BlockState s = world.getBlockState(p);
					if (wildGrowth(s) || (!s.isAir() && s.isReplaceable() && s.getFluidState().isEmpty())) {
						if (s.isIn(BlockTags.LOGS)) {
							logs.add(p);
						}
						world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
					}
				}
			}
		}
		java.util.Set<BlockPos> seen = new java.util.HashSet<>(logs);
		int felled = 0;
		while (!logs.isEmpty() && felled < 400) {
			BlockPos p = logs.poll();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos q = p.add(dx, dy, dz);
						if (q.getY() < fromY - 1 || !seen.add(q)) {
							continue;
						}
						BlockState s = world.getBlockState(q);
						if (s.isIn(BlockTags.LOGS) || s.isOf(Blocks.MUSHROOM_STEM) || s.isOf(Blocks.BROWN_MUSHROOM_BLOCK) || s.isOf(Blocks.RED_MUSHROOM_BLOCK)) {
							world.setBlockState(q, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
							logs.add(q);
							felled++;
						}
					}
				}
			}
		}
	}

	/** Blocks that make a road or a square: path, and every style's paving. */
	private static final java.util.Set<Block> ROADS = new java.util.HashSet<>();

	static {
		ROADS.add(Blocks.DIRT_PATH);
		for (String style : Palette.STYLES) {
			Palette p = Palette.of(style);
			ROADS.add(p.paveA());
			ROADS.add(p.paveB());
			ROADS.add(p.paveEdge());
		}
	}

	/** True for a road's surface: a path or a square's paving. */
	public static boolean road(BlockState s) {
		return ROADS.contains(s.getBlock());
	}

	public static boolean natural(BlockState s) {
		return s.isOf(Blocks.GRASS_BLOCK) || s.isOf(Blocks.DIRT) || s.isOf(Blocks.COARSE_DIRT) || s.isOf(Blocks.PODZOL) || s.isOf(Blocks.SAND)
				|| s.isOf(Blocks.RED_SAND) || s.isOf(Blocks.SNOW_BLOCK) || s.isOf(Blocks.STONE) || s.isOf(Blocks.GRAVEL) || s.isOf(Blocks.MUD)
				|| s.isOf(Blocks.MYCELIUM) || s.isOf(Blocks.ROOTED_DIRT) || s.isOf(Blocks.MOSS_BLOCK) || s.isIn(BlockTags.TERRACOTTA)
				|| s.isIn(BlockTags.BASE_STONE_OVERWORLD);
	}

	/**
	 * Finds a site and builds. Returns the building, or null if there's no free land nearby.
	 *
	 * @param signText  lines for the notice board's signs (village name etc.)
	 * @param arms      the village's arms for the town hall banner, if any
	 */
	@Nullable
	public static Building build(ServerWorld world, BlockPos center, BuildingKind kind, String style, List<String> signText,
			@Nullable Heraldry arms, String date) {
		return build(world, center, kind, style, signText, arms, date, SiteFinder.MIN_DISTANCE, SiteFinder.MAX_DISTANCE);
	}

	@Nullable
	public static Building build(ServerWorld world, BlockPos center, BuildingKind kind, String style, List<String> signText,
			@Nullable Heraldry arms, String date, int minDistance, int maxDistance) {
		return build(world, center, kind, style, signText, arms, date, minDistance, maxDistance, null);
	}

	/** As above, with the name to put on the sign by the door. */
	@Nullable
	public static Building build(ServerWorld world, BlockPos center, BuildingKind kind, String style, List<String> signText,
			@Nullable Heraldry arms, String date, int minDistance, int maxDistance, @Nullable String name) {
		return build(world, new Layout.Context(center.getX(), center.getZ(), List.of(), List.of(), world.getSeed()), kind, style, signText, arms,
				date, minDistance, maxDistance, name);
	}

	/**
	 * Finds the best site for the building given what the village already has (see {@link Layout})
	 * and builds it there.
	 */
	@Nullable
	public static Building build(ServerWorld world, Layout.Context ctx, BuildingKind kind, String style, List<String> signText,
			@Nullable Heraldry arms, String date, int minDistance, int maxDistance, @Nullable String name) {
		SiteFinder.Ground ground = ground(world);
		boolean dock = kind.waterside();
		SiteFinder.Site site = dock
				? SiteFinder.findShore(ground, ctx.cx, ctx.cz, kind, minDistance,
						maxDistance == SiteFinder.MAX_DISTANCE ? SiteFinder.MAX_SHORE_DISTANCE : maxDistance)
				: kind == BuildingKind.PLAZA ? Layout.findPlaza(ground, ctx, Math.min(maxDistance, 16))
				: Layout.grow(ground, ctx, kind, minDistance, maxDistance);
		if (site == null) {
			return null;
		}
		Palette pal = Palette.of(style);
		int variant = ctx.variant >= 0 ? ctx.variant : (int) Math.floorMod(ctx.seed, (long) Blueprint.PLAZA_VARIANTS);
		Blueprint plan = Blueprint.of(kind, variant);
		makeRoom(world, site, plan.height);
		if (kind == BuildingKind.PLAZA) {
			return square(world, site, plan, pal, kind, date, name);
		}
		int planW = kind.width();
		int planD = kind.depth();
		if (!dock) {
			int low = Integer.MAX_VALUE;
			for (int x = site.x() - 1; x <= site.x() + site.width(); x++) {
				for (int z = site.z() - 1; z <= site.z() + site.depth(); z++) {
					low = Math.min(low, ground.height(x, z));
				}
			}
			fell(world, site.x() - 1, site.z() - 1, site.x() + site.width(), site.z() + site.depth(), low, site.y() + plan.height + CLEAR_HEIGHT);
			terrace(world, site, pal);
		}
		// foundation: fill each column from the ground up to the floor, and clear plants above
		for (int x = site.x() - 1; x <= site.x() + site.width(); x++) {
			for (int z = site.z() - 1; z <= site.z() + site.depth(); z++) {
				boolean inside = x >= site.x() && x < site.x() + site.width() && z >= site.z() && z < site.z() + site.depth();
				if (dock && (!inside || ground.water(x, z))) {
					continue; // a dock stands over the water on piles, and needs no margin
				}
				int h = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
				for (int y = h; y < site.y() + plan.height + 2; y++) {
					BlockPos p = new BlockPos(x, y, z);
					BlockState s = world.getBlockState(p);
					// only grass, flowers and snow are ever cleared: the site check made sure nothing else stands here
					if (!s.isAir() && s.isReplaceable()) {
						world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
					}
				}
				if (inside) {
					for (int y = h - 1; y < site.y() - 1; y++) {
						world.setBlockState(new BlockPos(x, y, z), pal.foundation().getDefaultState(), Block.NOTIFY_LISTENERS);
					}
					int below = site.y() - 1;
					if (h - 1 < below || !natural(world.getBlockState(new BlockPos(x, below, z)))) {
						world.setBlockState(new BlockPos(x, below, z), pal.foundation().getDefaultState(), Block.NOTIFY_LISTENERS);
					}
				} else if (h < site.y()) {
					// a gentle step up to the margin, so the entrance isn't a cliff
					for (int y = h; y < site.y() - 1; y++) {
						world.setBlockState(new BlockPos(x, y, z), Blocks.DIRT.getDefaultState(), Block.NOTIFY_LISTENERS);
					}
					world.setBlockState(new BlockPos(x, site.y() - 1, z), Blocks.DIRT_PATH.getDefaultState(), Block.NOTIFY_LISTENERS);
				}
			}
		}
		// the floor sits on the foundation level for notice boards (no floor part), one above for houses
		int signIndex = 0;
		BlockPos bannerAt = null;
		Direction bannerFacing = null;
		for (Blueprint.Block b : plan.blocks) {
			int[] rc = SiteFinder.rotate(b.x(), b.z(), site.facing(), planW, planD);
			BlockPos p = new BlockPos(site.x() + rc[0], site.y() + b.y() - (kind == BuildingKind.NOTICE_BOARD ? 0 : 1), site.z() + rc[1]);
			Direction dir = direction(SiteFinder.turn(b.facing(), site.facing()));
			BlockState state = b.part() == Part.FLOWER ? flower(pal, p) : b.part() == Part.CROP ? crop(plan.crop, p) : state(b.part(), pal, dir, arms);
			if (state == null) {
				continue;
			}
			world.setBlockState(p, state, b.part() == Part.CROP || b.part() == Part.CANE || b.part() == Part.BERRY_BUSH ? Block.NOTIFY_LISTENERS
					: Block.NOTIFY_ALL);
			boolean outside = rc[0] < 0 || rc[1] < 0 || rc[0] >= site.width() || rc[1] >= site.depth();
			if (outside && b.y() == 0 && b.part() == Part.STONE) {
				// a chimney outside the walls stands on its own footing
				for (BlockPos q = p.down(); q.getY() > p.getY() - 8 && pileGoesOn(world.getBlockState(q)); q = q.down()) {
					world.setBlockState(q, state, Block.NOTIFY_LISTENERS);
				}
			}
			if (b.part() == Part.PILE) {
				for (BlockPos q = p.down(); q.getY() > p.getY() - 24 && pileGoesOn(world.getBlockState(q)); q = q.down()) {
					world.setBlockState(q, state, Block.NOTIFY_LISTENERS);
				}
			}
			if (b.part() == Part.SIGN && world.getBlockEntity(p) instanceof SignBlockEntity sign) {
				int line = signIndex++;
				String text = line < signText.size() ? signText.get(line) : "";
				sign.setText(lines(text), true);
				sign.setWaxed(true);
			}
			if (b.part() == Part.NAME_SIGN && world.getBlockEntity(p) instanceof SignBlockEntity sign) {
				sign.setText(lines(Signs.text(name != null ? name : kind.displayName())), true);
				sign.setWaxed(true);
				sign.markDirty();
			}
			if (b.part() == Part.LIGHT && world.getBlockState(p.down()).isOf(pal.fence())) {
				// a lantern set on a table
				world.setBlockState(p, Blocks.LANTERN.getDefaultState(), Block.NOTIFY_ALL);
			}
			if (b.part() == Part.BANNER) {
				bannerAt = p;
				bannerFacing = dir;
			}
		}
		if (bannerAt != null && arms != null) {
			placeBanner(world, bannerAt, bannerFacing, arms);
		}
		Building building = new Building();
		building.kind = kind;
		building.x = site.x();
		building.y = site.y() - (kind == BuildingKind.NOTICE_BOARD ? 0 : 1);
		building.z = site.z();
		building.width = site.width();
		building.depth = site.depth();
		building.height = plan.height;
		building.facing = site.facing();
		building.built = date;
		building.name = name;
		building.crop = plan.crop;
		building.variant = kind == BuildingKind.HOUSE ? variant : 0;
		Villagers.LOGGER.info("Built a {} at {} {} {}", kind.displayName(), building.x, building.y, building.z);
		return building;
	}

	/** Parts a repair leaves alone: what grows, what's written on, and what's open on purpose. */
	static boolean unrepaired(Part p) {
		return switch (p) {
			case AIR, CROP, CANE, BERRY_BUSH, FLOWER, SIGN, NAME_SIGN, BANNER, WATER, CHIMNEY_TOP, LEAVES, SOIL, FARMLAND, PATH -> true;
			default -> false;
		};
	}

	/** A flower's potted block (a poppy if there's none for it). */
	static Block potted(Block flower) {
		if (flower == Blocks.DANDELION) return Blocks.POTTED_DANDELION;
		if (flower == Blocks.CORNFLOWER) return Blocks.POTTED_CORNFLOWER;
		if (flower == Blocks.ORANGE_TULIP) return Blocks.POTTED_ORANGE_TULIP;
		if (flower == Blocks.RED_TULIP) return Blocks.POTTED_RED_TULIP;
		if (flower == Blocks.WHITE_TULIP) return Blocks.POTTED_WHITE_TULIP;
		if (flower == Blocks.PINK_TULIP) return Blocks.POTTED_PINK_TULIP;
		if (flower == Blocks.BLUE_ORCHID) return Blocks.POTTED_BLUE_ORCHID;
		if (flower == Blocks.ALLIUM) return Blocks.POTTED_ALLIUM;
		if (flower == Blocks.LILY_OF_THE_VALLEY) return Blocks.POTTED_LILY_OF_THE_VALLEY;
		if (flower == Blocks.OXEYE_DAISY) return Blocks.POTTED_OXEYE_DAISY;
		if (flower == Blocks.AZURE_BLUET) return Blocks.POTTED_AZURE_BLUET;
		if (flower == Blocks.FERN) return Blocks.POTTED_FERN;
		return Blocks.POTTED_POPPY;
	}

	/** The building's plan as it stands (a crop farm with its crop, a house as it was built and as it's been done up). */
	static Blueprint planOf(Building b) {
		int variant = b.crop != null ? Math.max(0, Farms.CROPS.indexOf(b.crop)) : b.variant;
		return Blueprint.of(b.kind, variant, b.level);
	}

	/** Where a block of the plan is in the world, for a building as placed. */
	static BlockPos at(Building b, Blueprint.Block k) {
		int[] rc = SiteFinder.rotate(k.x(), k.z(), b.facing, b.kind.width(), b.kind.depth());
		return new BlockPos(b.x + rc[0], b.y + k.y(), b.z + rc[1]);
	}

	/** How many of the building's blocks are gone (broken, burnt, fallen), not counting what grows or what's written on. */
	public static int missing(ServerWorld world, Building b) {
		if (b.kind == BuildingKind.PLAZA) {
			return 0; // paving follows the ground; nothing to mend
		}
		int n = 0;
		for (Blueprint.Block k : planOf(b).blocks) {
			if (unrepaired(k.part())) {
				continue;
			}
			BlockPos p = at(b, k);
			if (!world.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) {
				return 0;
			}
			BlockState s = world.getBlockState(p);
			n += s.isAir() || (s.isReplaceable() && s.getFluidState().isEmpty()) ? 1 : 0;
		}
		return n;
	}

	/**
	 * Mends a building: puts back up to {@code max} of its blocks that are gone, only where there's
	 * nothing now (never over what someone's put there). Returns how many were put back.
	 */
	public static int repair(ServerWorld world, Building b, String style, @Nullable Heraldry arms, int max) {
		if (b.kind == BuildingKind.PLAZA || max <= 0) {
			return 0;
		}
		Palette pal = Palette.of(style);
		int n = 0;
		// from the ground up, so walls go back before roofs
		List<Blueprint.Block> blocks = new java.util.ArrayList<>(planOf(b).blocks);
		blocks.sort(java.util.Comparator.comparingInt(Blueprint.Block::y));
		for (Blueprint.Block k : blocks) {
			if (n >= max) {
				break;
			}
			if (unrepaired(k.part())) {
				continue;
			}
			BlockPos p = at(b, k);
			BlockState s = world.getBlockState(p);
			if (!(s.isAir() || (s.isReplaceable() && s.getFluidState().isEmpty()))) {
				continue;
			}
			BlockState want = state(k.part(), pal, direction(SiteFinder.turn(k.facing(), b.facing)), arms);
			if (want == null || want.isAir()) {
				continue;
			}
			world.setBlockState(p, want, Block.NOTIFY_LISTENERS);
			n++;
		}
		return n;
	}

	/**
	 * Lays a square: paving on each column's own ground (so it follows a gentle slope) wherever the
	 * ground is open or path, round anything already standing; the middle is levelled for the
	 * fountain, tree or flower beds, and benches and lamps stand on the paving.
	 */
	private static Building square(ServerWorld world, SiteFinder.Site site, Blueprint plan, Palette pal, BuildingKind kind, String date,
			@Nullable String name) {
		int n = kind.width();
		int floor = site.y() - 1;
		java.util.Map<Long, Integer> base = new java.util.HashMap<>();
		for (int x = 0; x < n; x++) {
			for (int z = 0; z < n; z++) {
				int wx = site.x() + x;
				int wz = site.z() + z;
				boolean middle = Math.abs(x - n / 2) <= 2 && Math.abs(z - n / 2) <= 2;
				int h = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, wx, wz);
				BlockState top = world.getBlockState(new BlockPos(wx, h - 1, wz));
				if (!middle && (!(natural(top) || road(top)) || Math.abs(h - 1 - floor) > 2)) {
					continue; // something stands here already; pave round it
				}
				int y = middle ? floor : h - 1;
				for (int yy = h; yy < floor + plan.height + 2; yy++) {
					BlockPos q = new BlockPos(wx, yy, wz);
					BlockState st = world.getBlockState(q);
					if (!st.isAir() && st.isReplaceable()) {
						world.setBlockState(q, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
					}
				}
				if (middle) {
					for (int yy = h - 1; yy < floor; yy++) {
						world.setBlockState(new BlockPos(wx, yy, wz), pal.foundation().getDefaultState(), Block.NOTIFY_LISTENERS);
					}
					for (int yy = floor + 1; yy < h; yy++) {
						world.setBlockState(new BlockPos(wx, yy, wz), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
					}
				}
				base.put(BlockPos.asLong(wx, 0, wz), y);
			}
		}
		for (Blueprint.Block b : plan.blocks) {
			int wx = site.x() + b.x();
			int wz = site.z() + b.z();
			Integer y = base.get(BlockPos.asLong(wx, 0, wz));
			if (y == null) {
				continue;
			}
			BlockPos p = new BlockPos(wx, y + b.y(), wz);
			BlockState state = b.part() == Part.FLOWER ? flower(pal, p) : state(b.part(), pal, direction(b.facing()), null);
			if (state != null) {
				world.setBlockState(p, state, Block.NOTIFY_ALL);
			}
		}
		Building building = new Building();
		building.kind = kind;
		building.x = site.x();
		building.y = floor;
		building.z = site.z();
		building.width = n;
		building.depth = n;
		building.height = plan.height;
		building.facing = "south";
		building.built = date;
		building.name = name;
		Villagers.LOGGER.info("Laid a {} at {} {} {}", kind.displayName(), building.x, building.y, building.z);
		return building;
	}

	/**
	 * Cuts a sloping site down to its floor: the ground higher than the floor is dug out over the
	 * footprint and its margin, the margin is left as grass, and where the cut is deep a low wall of
	 * the village's stone holds back the bank behind, with the ground beyond stepped down to it.
	 */
	static void terrace(ServerWorld world, SiteFinder.Site site, Palette pal) {
		int floor = site.y(); // first free block: the ground's top sits at floor - 1
		for (int x = site.x() - 2; x <= site.x() + site.width() + 1; x++) {
			for (int z = site.z() - 2; z <= site.z() + site.depth() + 1; z++) {
				boolean ring = x == site.x() - 2 || z == site.z() - 2 || x == site.x() + site.width() + 1 || z == site.z() + site.depth() + 1;
				int h = groundHeight(world, x, z);
				int keep = ring ? floor + 1 : floor; // the outer ring is one step up, so the bank slopes
				if (h <= keep || (ring && !natural(world.getBlockState(new BlockPos(x, h - 1, z))))) {
					continue; // never dig into anything made
				}
				for (int y = keep; y < h; y++) {
					world.setBlockState(new BlockPos(x, y, z), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
				}
				BlockPos top = new BlockPos(x, keep - 1, z);
				if (ring && h - keep >= 2) {
					world.setBlockState(top, pal.foundation().getDefaultState(), Block.NOTIFY_LISTENERS); // a retaining wall
				} else if (natural(world.getBlockState(top)) && !world.getBlockState(top).isOf(Blocks.SAND)
						&& !world.getBlockState(top).isOf(Blocks.RED_SAND)) {
					world.setBlockState(top, Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);
				}
			}
		}
	}

	/** Moves anyone standing where the building goes out in front of it, so no one's walled in. */
	static void makeRoom(ServerWorld world, SiteFinder.Site site, int height) {
		net.minecraft.util.math.Box box = new net.minecraft.util.math.Box(site.x() - 1, site.y() - 2, site.z() - 1, site.x() + site.width() + 1,
				site.y() + height + 2, site.z() + site.depth() + 1);
		int[] out = Layout.door(site.x(), site.z(), site.width(), site.depth(), site.facing());
		int[] dir = switch (site.facing()) {
			case "north" -> new int[]{0, -1};
			case "east" -> new int[]{1, 0};
			case "west" -> new int[]{-1, 0};
			default -> new int[]{0, 1};
		};
		int x = out[0] + dir[0] * 3;
		int z = out[1] + dir[1] * 3;
		int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
		for (net.minecraft.entity.Entity e : world.getEntitiesByClass(net.minecraft.entity.Entity.class, box,
				e -> e instanceof net.minecraft.entity.LivingEntity && !e.hasVehicle())) {
			e.requestTeleport(x + 0.5, y, z + 0.5);
		}
	}

	/** One of the village's flowers, the same one each time for the same place. */
	static BlockState flower(Palette pal, BlockPos p) {
		List<Block> f = pal.flowers();
		return f.get((int) (Layout.noise(0, p.getX(), p.getZ(), 3) * f.size())).getDefaultState();
	}

	/** A pile is driven down through water, air and water plants until it meets the bed. */
	static boolean pileGoesOn(BlockState s) {
		return s.isAir() || s.isOf(Blocks.WATER) || (s.isReplaceable() && !s.getFluidState().isEmpty()) || s.isOf(Blocks.SEAGRASS)
				|| s.isOf(Blocks.TALL_SEAGRASS) || s.isOf(Blocks.KELP) || s.isOf(Blocks.KELP_PLANT);
	}

	private static SignText lines(String text) {
		SignText t = new SignText();
		String[] parts = text.split("\n");
		for (int i = 0; i < Math.min(4, parts.length); i++) {
			t = t.withMessage(i, Text.literal(parts[i]));
		}
		return t;
	}

	private static Direction direction(String s) {
		return switch (s) {
			case "north" -> Direction.NORTH;
			case "east" -> Direction.EAST;
			case "west" -> Direction.WEST;
			default -> Direction.SOUTH;
		};
	}

	@Nullable
	private static BlockState state(Part part, Palette pal, Direction dir, @Nullable Heraldry arms) {
		String colour = arms == null ? "red" : arms.field;
		return switch (part) {
			case BED_HEAD, BED_FOOT -> {
				Block bed = net.minecraft.registry.Registries.BLOCK.get(new Identifier("minecraft", colour + "_bed"));
				if (!(bed instanceof net.minecraft.block.BedBlock)) {
					bed = Blocks.RED_BED;
				}
				yield bed.getDefaultState().with(net.minecraft.block.BedBlock.FACING, dir)
						.with(net.minecraft.block.BedBlock.PART, part == Part.BED_HEAD ? net.minecraft.block.enums.BedPart.HEAD : net.minecraft.block.enums.BedPart.FOOT);
			}
			case LADDER -> Blocks.LADDER.getDefaultState().with(net.minecraft.block.LadderBlock.FACING, dir);
			case AWNING -> {
				Block wool = net.minecraft.registry.Registries.BLOCK.get(new Identifier("minecraft", colour + "_wool"));
				yield (wool == Blocks.AIR ? Blocks.RED_WOOL : wool).getDefaultState();
			}
			case FLOOR -> pal.floor().getDefaultState();
			case POTTED -> potted(pal.flowers().get(0)).getDefaultState();
			case WALL -> pal.wall().getDefaultState();
			case CORNER, PILE -> pal.corner().getDefaultState();
			case BEAM -> pal.beam().getDefaultState();
			case BOARD -> pal.floor().getDefaultState();
			case ROOF_STAIRS -> pal.stairs().getDefaultState().with(StairsBlock.FACING, dir).with(StairsBlock.HALF, BlockHalf.BOTTOM);
			case ROOF_SLAB, ROOF_TOP -> pal.slab().getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM);
			case FENCE -> pal.fence().getDefaultState();
			case DOOR_LOWER -> pal.door().getDefaultState().with(DoorBlock.FACING, dir.getOpposite()).with(DoorBlock.HALF, DoubleBlockHalf.LOWER);
			case DOOR_UPPER -> pal.door().getDefaultState().with(DoorBlock.FACING, dir.getOpposite()).with(DoorBlock.HALF, DoubleBlockHalf.UPPER);
			case WINDOW -> pal.window().getDefaultState();
			case LIGHT -> pal.light() instanceof LanternBlock ? pal.light().getDefaultState().with(LanternBlock.HANGING, false) : pal.light().getDefaultState();
			case SIGN, NAME_SIGN -> pal.wallSign().getDefaultState().with(WallSignBlock.FACING, dir);
			case TABLE_TOP -> {
				Block carpet = net.minecraft.registry.Registries.BLOCK.get(new Identifier("minecraft", colour + "_carpet"));
				yield (carpet == Blocks.AIR ? Blocks.RED_CARPET : carpet).getDefaultState();
			}
			case STONE -> pal.foundation().getDefaultState();
			case WATER -> Blocks.WATER.getDefaultState();
			case CANDLE -> Blocks.CANDLE.getDefaultState().with(net.minecraft.block.CandleBlock.CANDLES, 3).with(net.minecraft.block.CandleBlock.LIT, true);
			case BOOKSHELF -> Blocks.BOOKSHELF.getDefaultState();
			case PAVE_A -> pal.paveA().getDefaultState();
			case PAVE_B -> pal.paveB().getDefaultState();
			case PAVE_EDGE -> pal.paveEdge().getDefaultState();
			case SOIL -> Blocks.GRASS_BLOCK.getDefaultState();
			case FLOWER -> pal.flowers().get(0).getDefaultState();
			case LEAVES -> pal.leaves().getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true);
			case TRUNK -> pal.trunk().getDefaultState();
			case CHIMNEY_TOP -> Blocks.CAMPFIRE.getDefaultState().with(net.minecraft.block.CampfireBlock.LIT, true)
					.with(net.minecraft.block.CampfireBlock.SIGNAL_FIRE, false);
			case CRAFTING -> Blocks.CRAFTING_TABLE.getDefaultState();
			case SMITHING -> Blocks.SMITHING_TABLE.getDefaultState();
			case ANVIL -> facing(Blocks.ANVIL.getDefaultState(), dir);
			case GRINDSTONE -> facing(Blocks.GRINDSTONE.getDefaultState(), dir).with(Properties.WALL_MOUNT_LOCATION, net.minecraft.block.enums.WallMountLocation.FLOOR);
			case BREWING -> Blocks.BREWING_STAND.getDefaultState();
			case CAULDRON -> Blocks.WATER_CAULDRON.getDefaultState().with(net.minecraft.block.LeveledCauldronBlock.LEVEL, 3);
			case COMPOSTER -> Blocks.COMPOSTER.getDefaultState();
			case CARTOGRAPHY -> Blocks.CARTOGRAPHY_TABLE.getDefaultState();
			case FLETCHING -> Blocks.FLETCHING_TABLE.getDefaultState();
			case LOOM -> facing(Blocks.LOOM.getDefaultState(), dir);
			case SMOKER -> facing(Blocks.SMOKER.getDefaultState(), dir);
			case BLAST_FURNACE -> facing(Blocks.BLAST_FURNACE.getDefaultState(), dir);
			case STONECUTTER -> facing(Blocks.STONECUTTER.getDefaultState(), dir);
			case BARREL -> Blocks.BARREL.getDefaultState().with(Properties.FACING, dir);
			case CHEST -> Blocks.CHEST.getDefaultState().with(HorizontalFacingBlock.FACING, dir);
			case LECTERN -> Blocks.LECTERN.getDefaultState().with(HorizontalFacingBlock.FACING, dir);
			case BANNER -> null; // placed afterwards with the arms
			case TABLE -> pal.fence().getDefaultState();
			case SEAT -> pal.seat().getDefaultState().with(StairsBlock.FACING, dir);
			case AIR -> Blocks.AIR.getDefaultState();
			case FARMLAND -> Blocks.FARMLAND.getDefaultState().with(net.minecraft.block.FarmlandBlock.MOISTURE, 7);
			case CROP -> Blocks.WHEAT.getDefaultState();
			case CANE -> Blocks.SUGAR_CANE.getDefaultState();
			case BERRY_BUSH -> Blocks.SWEET_BERRY_BUSH.getDefaultState().with(net.minecraft.block.SweetBerryBushBlock.AGE, 2);
			case BEEHIVE -> Blocks.BEEHIVE.getDefaultState().with(net.minecraft.block.BeehiveBlock.FACING, dir);
			case HAY -> Blocks.HAY_BLOCK.getDefaultState();
			case HULL -> Blocks.DARK_OAK_PLANKS.getDefaultState();
			case MAST -> Blocks.STRIPPED_SPRUCE_LOG.getDefaultState();
			case SAIL -> Blocks.WHITE_WOOL.getDefaultState();
			case GATE -> gate(pal).getDefaultState().with(net.minecraft.block.FenceGateBlock.FACING, dir);
			case PATH -> Blocks.DIRT_PATH.getDefaultState();
		};
	}

	/** The fence gate that goes with the village's fence. */
	static Block gate(Palette pal) {
		Identifier id = net.minecraft.registry.Registries.BLOCK.getId(pal.fence());
		Block g = net.minecraft.registry.Registries.BLOCK.get(new Identifier(id.getNamespace(), id.getPath().replace("_fence", "_fence_gate")));
		return g instanceof net.minecraft.block.FenceGateBlock ? g : Blocks.OAK_FENCE_GATE;
	}

	/** A crop at some stage of growth (a field sown a while ago, not all ripe at once). */
	static BlockState crop(@Nullable String crop, BlockPos p) {
		Block b = switch (crop == null ? "wheat" : crop) {
			case "carrots" -> Blocks.CARROTS;
			case "potatoes" -> Blocks.POTATOES;
			case "beetroots" -> Blocks.BEETROOTS;
			default -> Blocks.WHEAT;
		};
		net.minecraft.block.CropBlock c = (net.minecraft.block.CropBlock) b;
		int age = (int) (Layout.noise(0, p.getX(), p.getZ(), 11) * (c.getMaxAge() + 1));
		return c.withAge(Math.min(c.getMaxAge(), age));
	}

	private static BlockState facing(BlockState s, Direction dir) {
		return s.contains(Properties.HORIZONTAL_FACING) ? s.with(Properties.HORIZONTAL_FACING, dir) : s;
	}

	private static void placeBanner(ServerWorld world, BlockPos pos, Direction facing, Heraldry arms) {
		DyeColor base = DyeColor.byName(arms.field, DyeColor.WHITE);
		Block banner = BannerBlock.getForColor(base);
		Block wall = wallBanner(base);
		if (wall == null) {
			return;
		}
		world.setBlockState(pos, wall.getDefaultState().with(WallBannerBlock.FACING, facing), Block.NOTIFY_ALL);
		BlockEntity be = world.getBlockEntity(pos);
		if (be instanceof BannerBlockEntity bbe) {
			bbe.readFrom(bannerItem(arms, banner), base);
			bbe.markDirty();
			world.updateListeners(pos, world.getBlockState(pos), world.getBlockState(pos), Block.NOTIFY_ALL);
		}
	}

	@Nullable
	private static Block wallBanner(DyeColor c) {
		Identifier id = new Identifier("minecraft", c.getName() + "_wall_banner");
		Block b = net.minecraft.registry.Registries.BLOCK.get(id);
		return b == Blocks.AIR ? null : b;
	}

	/** A banner item carrying the village's arms. */
	public static ItemStack bannerItem(Heraldry arms) {
		return bannerItem(arms, BannerBlock.getForColor(DyeColor.byName(arms.field, DyeColor.WHITE)));
	}

	private static ItemStack bannerItem(Heraldry arms, Block banner) {
		ItemStack stack = new ItemStack(banner.asItem());
		BannerPattern.Patterns patterns = new BannerPattern.Patterns();
		for (Heraldry.Layer l : arms.layers) {
			patterns.add(RegistryKey.of(RegistryKeys.BANNER_PATTERN, new Identifier("minecraft", l.pattern())), DyeColor.byName(l.colour(), DyeColor.WHITE));
		}
		NbtCompound be = new NbtCompound();
		be.put("Patterns", patterns.toNbt());
		stack.setSubNbt("BlockEntityTag", be);
		return stack;
	}
}
