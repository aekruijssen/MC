package akru.villagers.world;

import akru.villagers.village.Village;
import akru.villagers.village.WorkLife;
import akru.villagers.village.build.Blueprint;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Ports;
import akru.villagers.village.economy.Good;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A village's port in the world: rowing boats tied up along the pier, and the moored cargo ship's
 * hold, which boats in from other villages unload into and boats setting out load from.
 */
public final class PortLife {
	/** Tag on the boats tied up at a port (kept, unlike the traders' boats, which come and go). */
	public static final String MOORED = "villagers_moored";

	private PortLife() {
	}

	/** A point on the port's plan ({@code py} 0 is the deck) in the world. */
	public static BlockPos plan(Building b, int px, int py, int pz) {
		int[] rc = Ports.at(b.facing, px, pz);
		return new BlockPos(b.x + rc[0], b.y + py, b.z + rc[1]);
	}

	/** Ties a boat up at each berth that has none. Returns how many were put there. */
	public static int moor(ServerWorld world, Building b) {
		if (b.kind != BuildingKind.PORT) {
			return 0;
		}
		int n = 0;
		for (int[] berth : Blueprint.PORT_BERTHS) {
			BlockPos at = plan(b, berth[0], 0, berth[1]);
			BlockPos w = surface(world, at.getX(), at.getZ());
			if (w == null || !world.getEntitiesByClass(BoatEntity.class, new Box(w).expand(1.5, 2, 1.5), e -> true).isEmpty()) {
				continue;
			}
			BoatEntity boat = EntityType.BOAT.create(world);
			if (boat == null) {
				continue;
			}
			float yaw = switch (b.facing) {
				case "north", "south" -> 0;
				default -> 90;
			};
			boat.refreshPositionAndAngles(w.getX() + 0.5, w.getY(), w.getZ() + 0.5, yaw, 0);
			boat.setVariant(BoatEntity.Type.SPRUCE);
			boat.addCommandTag(MOORED);
			world.spawnEntity(boat);
			n++;
		}
		return n;
	}

	/** The open water's surface at a column (where a boat floats), if the land there is loaded. */
	@Nullable
	static BlockPos surface(ServerWorld world, int x, int z) {
		if (!world.isChunkLoaded(x >> 4, z >> 4)) {
			return null;
		}
		BlockPos top = new BlockPos(x, world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		return world.getBlockState(top.down()).isOf(net.minecraft.block.Blocks.WATER) && world.getBlockState(top).isAir() ? top : null;
	}

	/** Boats tied up at the port now. */
	public static int moored(ServerWorld world, Building b) {
		Box box = new Box(b.x - 2, b.y - 4, b.z - 2, b.x + b.width + 2, b.y + 4, b.z + b.depth + 2);
		return world.getEntitiesByClass(BoatEntity.class, box, e -> e.getCommandTags().contains(MOORED)).size();
	}

	/** The chests of the ship's hold. */
	public static List<Inventory> hold(ServerWorld world, Building b) {
		List<Inventory> out = new ArrayList<>();
		for (int[] h : Blueprint.PORT_HOLD) {
			BlockPos p = plan(b, h[0], 1, h[1]);
			if (!world.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) {
				continue;
			}
			BlockEntity be = world.getBlockEntity(p);
			if (be instanceof Inventory inv) {
				out.add(inv);
			}
		}
		return out;
	}

	/** Trade goods in the hold (not anything a player left there), by item. */
	public static Map<String, Integer> cargo(ServerWorld world, Building b) {
		return WorkLife.contents(hold(world, b), id -> Good.ofItem(id) != null);
	}

	/** A boat in from {@code from} unloads into the ship's hold. Returns what went in. */
	public static Map<String, Integer> unload(ServerWorld world, Building b, @Nullable Village from) {
		if (from == null || from.economy == null) {
			return Map.of();
		}
		List<Inventory> hold = hold(world, b);
		if (hold.isEmpty()) {
			return Map.of();
		}
		int held = cargo(world, b).values().stream().mapToInt(Integer::intValue).sum();
		Map<String, Integer> load = Ports.fit(Ports.cargo(from.economy.stock), held);
		if (load.isEmpty()) {
			return load;
		}
		Map<String, Integer> left = WorkLife.put(hold, new java.util.LinkedHashMap<>(load));
		left.forEach((k, n) -> load.merge(k, -n, Integer::sum));
		load.values().removeIf(n -> n <= 0);
		return load;
	}

	/** A boat setting out loads from the hold. Returns what it took. */
	public static Map<String, Integer> load(ServerWorld world, Building b) {
		List<Inventory> hold = hold(world, b);
		if (hold.isEmpty()) {
			return Map.of();
		}
		return WorkLife.take(hold, Ports.outgoing(cargo(world, b)));
	}
}
