package akru.villagers.village;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.village.build.Builder;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.Farms;
import akru.villagers.village.build.Palette;
import akru.villagers.village.build.Walls;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * Walls going up: a village that's grown into a town, or been raided, rings itself with a stone
 * wall (or a log palisade, in the woods), a stretch at a time, round its houses and leaving gates
 * where the roads go out.
 */
public final class WallLife {
	static final int BUILT = 1;
	static final int SKIPPED = 0;
	static final int GATE = 2;
	static final int WAIT = -1;

	private WallLife() {
	}

	/** The village's day: begin a wall if it wants one, or build the next stretches of it. */
	public static void daily(ServerWorld world, Village v, int people, CalendarInstant now) {
		if (!VillagersConfig.get().walls || v.economy == null || people == 0) {
			return;
		}
		String style = VillageLife.style(v);
		boolean palisade = Walls.palisade(style);
		Good material = palisade ? Good.WOOD : Good.STONE;
		String today = SocietyLife.date(now);
		if (v.wall == null) {
			float martial = v.society == null ? 0.5f : v.society.customs.value(CultureValue.MARTIAL);
			if (Walls.wanted(people, VillageLife.daysSinceAttack(v, now), martial, v.economy.stock(material))) {
				begin(world, v);
				v.addChronicle(today + "  The villagers began " + (palisade ? "a palisade" : "a wall") + " round " + v.name + ".");
			}
			return;
		}
		Walls.Ring r = ring(v);
		List<int[]> columns = Walls.columns(r);
		if (v.wall[4] >= columns.size()) {
			return;
		}
		Palette pal = Palette.of(style);
		int built = 0;
		boolean lightNext = false;
		while (built < Walls.PER_DAY && v.wall[4] < columns.size() && v.economy.stock(material) >= Walls.PER_COLUMN) {
			int[] c = columns.get(v.wall[4]);
			int done = raise(world, v, r, c[0], c[1], pal, palisade, lightNext);
			if (done == WAIT) {
				return; // its land isn't loaded: carry on another day
			}
			lightNext = done == GATE;
			if (done == GATE) {
				v.wall[5]++;
			}
			if (done == BUILT) {
				built++;
				v.economy.add(material, -Walls.PER_COLUMN);
			}
			v.wall[4]++;
		}
		if (v.wall[4] >= columns.size()) {
			int gates = v.wall[5];
			v.addChronicle(today + "  The " + (palisade ? "palisade" : "wall") + " round " + v.name + " was finished, with " + gates
					+ (gates == 1 ? " gate." : " gates."));
		}
	}

	/** Lays out the ring round the village: round its structure as generated, its own buildings and its bells. */
	public static void begin(ServerWorld world, Village v) {
		List<int[]> boxes = new ArrayList<>();
		StructureStart s = VillageDetector.villageStructureAt(world, v.center);
		if (s != null) {
			var bb = s.getBoundingBox();
			boxes.add(new int[]{bb.getMinX(), bb.getMinZ(), bb.getMaxX(), bb.getMaxZ()});
		}
		for (Building b : v.buildings) {
			if (!Farms.farm(b.kind) && !b.kind.waterside()) {
				boxes.add(new int[]{b.x, b.z, b.x + b.width - 1, b.z + b.depth - 1});
			}
		}
		for (BlockPos bell : v.bells) {
			boxes.add(new int[]{bell.getX(), bell.getZ(), bell.getX(), bell.getZ()});
		}
		Walls.Ring r = Walls.around(v.center.getX(), v.center.getZ(), boxes);
		v.wall = new int[]{r.minX(), r.minZ(), r.maxX(), r.maxZ(), 0, 0};
	}

	public static Walls.Ring ring(Village v) {
		return new Walls.Ring(v.wall[0], v.wall[1], v.wall[2], v.wall[3]);
	}

	/** True if the wall is finished. */
	public static boolean finished(Village v) {
		return v.wall != null && v.wall[4] >= Walls.columns(ring(v)).size();
	}

	/** Raises one stretch of wall: leaves a gate on a road, goes round water and anything built. */
	static int raise(ServerWorld world, Village v, Walls.Ring r, int x, int z, Palette pal, boolean palisade, boolean light) {
		if (!world.isChunkLoaded(x >> 4, z >> 4)) {
			return WAIT;
		}
		int h = Builder.groundHeight(world, x, z);
		BlockState under = world.getBlockState(new BlockPos(x, h - 1, z));
		if (!under.getFluidState().isEmpty()) {
			return SKIPPED;
		}
		if (Builder.road(under)) {
			return GATE;
		}
		for (Building b : v.buildings) {
			if (b.contains(x, h, z)) {
				return SKIPPED;
			}
		}
		boolean tower = Walls.tower(r, x, z);
		int height = tower ? 4 : 3;
		for (int y = 0; y < height; y++) {
			BlockState s = world.getBlockState(new BlockPos(x, h + y, z));
			if (!(s.isAir() || Builder.wildGrowth(s) || (s.isReplaceable() && s.getFluidState().isEmpty()))) {
				return SKIPPED; // something made stands here: the wall goes round it
			}
		}
		Block block = palisade ? pal.trunk() : pal.foundation();
		for (int y = 0; y < height; y++) {
			world.setBlockState(new BlockPos(x, h + y, z), block.getDefaultState(), Block.NOTIFY_LISTENERS);
		}
		if (tower || light) {
			world.setBlockState(new BlockPos(x, h + height, z), pal.light().getDefaultState(), Block.NOTIFY_LISTENERS);
		}
		return BUILT;
	}

	/** Does up the village's next building, if it can afford to (see {@link akru.villagers.village.build.Upgrades}). */
	public static boolean upgrade(ServerWorld world, Village v, CalendarInstant now) {
		if (v.economy == null) {
			return false;
		}
		Building b = akru.villagers.village.build.Upgrades.next(v.buildings, v.economy.treasury, v.economy.foodDays());
		if (b == null) {
			return false;
		}
		v.economy.treasury -= akru.villagers.village.build.Upgrades.cost(b);
		b.level++;
		Builder.repair(world, b, VillageLife.style(v), v.heraldry, 64); // what's new goes up where there's room for it
		v.addChronicle(SocietyLife.date(now) + "  " + akru.villagers.village.build.Upgrades.done(b));
		return true;
	}
}
