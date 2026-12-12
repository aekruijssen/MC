package akru.villagers.world;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.village.Village;
import akru.villagers.village.VillageDetector;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.TraderLlamaEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Puts {@link Traffic} into the world near players: peddlers and caravans walking the trails in and
 * out of a village, and boats sailing in to its dock or out to sea. Boats are steered here each tick
 * ({@link Sailing}); everything we send is tagged and cleaned up when its trip is over.
 */
public final class TrafficLife {
	/** Tag on travellers, their animals and boats. */
	public static final String TAG = "villagers_traffic";
	/** How far around a village to count its travellers. */
	static final int AROUND = 128;
	/** How far out from the village a boat sets out to, or comes in from. */
	static final int SEA_REACH = 72;
	/** Ticks before a trip is given up. */
	static final int TRIP_TICKS = 20 * 150;
	/** Ticks a boat stays tied up after landing someone. */
	static final int MOORED_TICKS = 20 * 30;

	/** A boat under sail. */
	static final class Sail {
		final UUID boat;
		final UUID trader;
		final String dimension;
		final int tx;
		final int tz;
		final boolean outbound;
		final int village;
		int ticks;
		int stuck;
		boolean landed;
		/** The village the boat comes from or sails for, or -1. */
		int other = -1;
		double lastX;
		double lastZ;

		Sail(UUID boat, UUID trader, String dimension, int tx, int tz, boolean outbound, int village) {
			this.boat = boat;
			this.trader = trader;
			this.dimension = dimension;
			this.tx = tx;
			this.tz = tz;
			this.outbound = outbound;
			this.village = village;
		}
	}

	static final List<Sail> sails = new ArrayList<>();

	private TrafficLife() {
	}

	/** Every ten seconds: villages players are in may see someone come or go. */
	public static void check(MinecraftServer server, WorldData data) {
		if (!VillagersConfig.get().traffic) {
			return;
		}
		Set<Integer> seen = new HashSet<>();
		Random random = server.getOverworld().getRandom();
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			if (player.isSpectator()) {
				continue;
			}
			ServerWorld world = player.getServerWorld();
			Village v = VillageDetector.nearest(data, world.getRegistryKey().getValue().toString(), player.getBlockPos(),
					VillagersConfig.get().villageRadius * 2);
			if (v == null || !seen.add(v.id) || !data.world.nodes.containsKey(v.id)) {
				continue;
			}
			cleanUp(world, v);
			if (about(world, v) >= Traffic.MAX_ACTIVE) {
				continue;
			}
			for (Edge e : data.world.edges) {
				if (!e.known || !e.passable || (e.a != v.id && e.b != v.id)) {
					continue;
				}
				Village other = data.village(e.other(v.id));
				Relation rel = data.world.relation(e.a, e.b);
				if (other == null || !other.dimension.equals(v.dimension)) {
					continue;
				}
				double chance = Traffic.chance(rel == null ? Relation.Status.PEACE : rel.status, rel == null ? 0 : rel.tradedThisSeason);
				if (random.nextDouble() >= chance) {
					continue;
				}
				boolean sea = "by sea".equals(e.route);
				Traffic.Kind kind = Traffic.kind(sea, random.nextDouble());
				if (spawn(world, v, other, kind, Traffic.outbound(random.nextDouble())) != null) {
					break; // one at a time
				}
			}
		}
	}

	/** Travellers we sent who are about the village now. */
	static int about(ServerWorld world, Village v) {
		Box box = new Box(v.center).expand(AROUND, 64, AROUND);
		return world.getEntitiesByClass(WanderingTraderEntity.class, box, t -> t.getCommandTags().contains(TAG)).size();
	}

	/** Boats left behind by trips the server forgot (a restart), and lone pack animals. */
	static void cleanUp(ServerWorld world, Village v) {
		Box box = new Box(v.center).expand(AROUND, 64, AROUND);
		Set<UUID> sailing = new HashSet<>();
		sails.forEach(s -> sailing.add(s.boat));
		for (BoatEntity b : world.getEntitiesByClass(BoatEntity.class, box, b -> b.getCommandTags().contains(TAG))) {
			if (!sailing.contains(b.getUuid()) && b.getPassengerList().isEmpty()) {
				b.discard();
			}
		}
		for (TraderLlamaEntity l : world.getEntitiesByClass(TraderLlamaEntity.class, box, l -> l.getCommandTags().contains(TAG))) {
			if (l.getHoldingEntity() == null) {
				l.discard();
			}
		}
	}

	/** Sends a traveller along the way between the villages, coming in to {@code home} or setting out from it. */
	@Nullable
	public static WanderingTraderEntity spawn(ServerWorld world, Village home, Village other, Traffic.Kind kind, boolean outbound) {
		return kind == Traffic.Kind.BOAT ? boat(world, home, other, outbound) : walker(world, home, other, kind == Traffic.Kind.CARAVAN, outbound);
	}

	/** A peddler (or a caravan with pack llamas) on the trail. */
	@Nullable
	static WanderingTraderEntity walker(ServerWorld world, Village home, Village other, boolean caravan, boolean outbound) {
		double dx = other.center.getX() - home.center.getX();
		double dz = other.center.getZ() - home.center.getZ();
		double len = Math.max(1, Math.hypot(dx, dz));
		BlockPos from;
		BlockPos to;
		if (outbound) {
			from = ground(world, home.center.getX() + dx / len * 24, home.center.getZ() + dz / len * 24);
			to = new BlockPos((int) (home.center.getX() + dx / len * Math.min(len, 120)), home.center.getY(),
					(int) (home.center.getZ() + dz / len * Math.min(len, 120)));
		} else {
			from = WorldLife.approach(world, home, other, 56);
			to = home.center;
		}
		if (from == null || !world.getBlockState(from.down()).isSolidBlock(world, from.down())) {
			return null;
		}
		WanderingTraderEntity trader = EntityType.WANDERING_TRADER.create(world);
		if (trader == null) {
			return null;
		}
		trader.refreshPositionAndAngles(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 0, 0);
		trader.setCustomName(Text.literal(Traffic.name(caravan ? Traffic.Kind.CARAVAN : Traffic.Kind.PEDDLER, outbound, other.name)));
		trader.setDespawnDelay(outbound ? 20 * 120 : 20 * 300);
		trader.setWanderTarget(to);
		trader.addCommandTag(TAG);
		world.spawnEntity(trader);
		int animals = caravan ? 2 : 1;
		for (int i = 0; i < animals; i++) {
			TraderLlamaEntity llama = EntityType.TRADER_LLAMA.create(world);
			if (llama == null) {
				continue;
			}
			llama.refreshPositionAndAngles(from.getX() + 0.5 + (i == 0 ? 1.5 : -1.5), from.getY(), from.getZ() + 0.5, 0, 0);
			llama.addCommandTag(TAG);
			world.spawnEntity(llama);
			llama.attachLeash(trader, true);
		}
		return trader;
	}

	/** A boat with a trader aboard, sailing in to the dock from the sea or out from it. */
	@Nullable
	static WanderingTraderEntity boat(ServerWorld world, Village home, Village other, boolean outbound) {
		BlockPos harbour = harbour(world, home, other);
		BlockPos sea = seaward(world, home, other);
		if (harbour == null || sea == null) {
			return null;
		}
		WanderingTraderEntity t = launch(world, outbound ? harbour : sea, outbound ? sea : harbour, Traffic.name(Traffic.Kind.BOAT, outbound, other.name),
				outbound, home);
		if (t != null) {
			sails.get(sails.size() - 1).other = other.id;
			Building port = home.building(BuildingKind.PORT);
			if (outbound && port != null) {
				PortLife.load(world, port); // the boat takes its cargo from the ship's hold
			}
		}
		return t;
	}

	/** Puts a boat with a trader aboard on the water at {@code from}, sailing for {@code to}. */
	@Nullable
	public static WanderingTraderEntity launch(ServerWorld world, BlockPos from, BlockPos to, String name, boolean outbound, Village home) {
		BoatEntity boat = EntityType.CHEST_BOAT.create(world);
		WanderingTraderEntity trader = EntityType.WANDERING_TRADER.create(world);
		if (boat == null || trader == null) {
			return null;
		}
		float yaw = Sailing.bearing(from.getX(), from.getZ(), to.getX(), to.getZ());
		boat.refreshPositionAndAngles(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, yaw, 0);
		boat.setVariant(BoatEntity.Type.SPRUCE);
		boat.addCommandTag(TAG);
		world.spawnEntity(boat);
		trader.refreshPositionAndAngles(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, yaw, 0);
		trader.setCustomName(Text.literal(name));
		trader.setDespawnDelay(TRIP_TICKS + 20 * 240);
		trader.addCommandTag(TAG);
		world.spawnEntity(trader);
		trader.startRiding(boat, true);
		sails.add(new Sail(boat.getUuid(), trader.getUuid(), home.dimension, to.getX(), to.getZ(), outbound, home.id));
		return trader;
	}

	/** Where boats tie up: the far end of the dock, or open water near the village toward the other one. */
	@Nullable
	static BlockPos harbour(ServerWorld world, Village home, Village other) {
		Building port = home.building(BuildingKind.PORT);
		if (port != null) {
			// alongside the port's pier, across from the cargo ship
			BlockPos at = PortLife.plan(port, akru.villagers.village.build.Blueprint.PORT_LANDING[0], 0,
					akru.villagers.village.build.Blueprint.PORT_LANDING[1]);
			BlockPos w = water(world, at.getX(), at.getZ());
			if (w != null) {
				return w;
			}
		}
		Building dock = home.building(BuildingKind.DOCK);
		if (dock != null) {
			// the water just past the dock's far end (its front faces the village)
			int[] door = dock.door();
			int cx = dock.x + dock.width / 2;
			int cz = dock.z + dock.depth / 2;
			int sx = Integer.signum(cx - door[0]);
			int sz = Integer.signum(cz - door[2]);
			for (int d = 1; d <= 4; d++) {
				BlockPos w = water(world, 2 * cx - door[0] + sx * d, 2 * cz - door[2] + sz * d);
				if (w != null) {
					return w;
				}
			}
		}
		double dx = other.center.getX() - home.center.getX();
		double dz = other.center.getZ() - home.center.getZ();
		double len = Math.max(1, Math.hypot(dx, dz));
		for (int d = 6; d <= 64; d += 2) {
			BlockPos w = water(world, home.center.getX() + dx / len * d, home.center.getZ() + dz / len * d);
			if (w != null && water(world, home.center.getX() + dx / len * (d + 4), home.center.getZ() + dz / len * (d + 4)) != null) {
				return w;
			}
		}
		return null;
	}

	/** Open water out toward the other village, where boats come and go from sight. */
	@Nullable
	static BlockPos seaward(ServerWorld world, Village home, Village other) {
		double dx = other.center.getX() - home.center.getX();
		double dz = other.center.getZ() - home.center.getZ();
		double len = Math.max(1, Math.hypot(dx, dz));
		for (int d = SEA_REACH; d >= 24; d -= 8) {
			BlockPos w = water(world, home.center.getX() + dx / len * d, home.center.getZ() + dz / len * d);
			if (w != null) {
				return w;
			}
		}
		return null;
	}

	/** Standing height on loaded, ticking ground at a column, or null. */
	@Nullable
	static BlockPos ground(ServerWorld world, double x, double z) {
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		if (!world.isChunkLoaded(bx >> 4, bz >> 4) || !world.shouldTick(new BlockPos(bx, 0, bz))) {
			return null;
		}
		return new BlockPos(bx, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, bx, bz), bz);
	}

	/** The surface of open water at a column, if it's loaded water (where a boat floats). */
	@Nullable
	static BlockPos water(ServerWorld world, double x, double z) {
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		if (!world.isChunkLoaded(bx >> 4, bz >> 4) || !world.shouldTick(new BlockPos(bx, 0, bz))) {
			return null;
		}
		int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, bx, bz);
		BlockPos surface = new BlockPos(bx, top - 1, bz);
		if (!world.getBlockState(surface).isOf(Blocks.WATER) || !world.getBlockState(surface.up()).isAir()) {
			return null;
		}
		return surface.up();
	}

	/** Every tick: steer each boat, land its trader or see it off, and give up on stuck ones. */
	public static void tick(MinecraftServer server) {
		if (sails.isEmpty()) {
			return;
		}
		for (Iterator<Sail> it = sails.iterator(); it.hasNext(); ) {
			Sail s = it.next();
			ServerWorld world = WorldLife.world(server, s.dimension);
			Entity e = world == null ? null : world.getEntity(s.boat);
			if (!(e instanceof BoatEntity boat) || !boat.isAlive()) {
				it.remove();
				continue;
			}
			s.ticks++;
			Entity trader = world.getEntity(s.trader);
			if (s.landed) {
				if (s.ticks > MOORED_TICKS) {
					boat.discard();
					it.remove();
				}
				continue;
			}
			double dist = Math.hypot(boat.getX() - (s.tx + 0.5), boat.getZ() - (s.tz + 0.5));
			if (dist < Sailing.ARRIVED || s.ticks > TRIP_TICKS || trader == null || !trader.isAlive()) {
				if (s.outbound || trader == null || !trader.isAlive()) {
					// out of sight over the water
					if (trader != null) {
						trader.discard();
					}
					boat.discard();
					it.remove();
				} else {
					land(world, boat, trader, s);
				}
				continue;
			}
			float want = Sailing.steer(boat.getX(), boat.getZ(), s.tx + 0.5, s.tz + 0.5, (x, z) -> water(world, x, z) != null
					|| Math.hypot(x - s.tx, z - s.tz) < 3);
			if (Float.isNaN(want)) {
				s.stuck++;
			} else {
				float yaw = Sailing.turn(boat.getYaw(), want);
				boat.setYaw(yaw);
				boat.prevYaw = yaw;
				double[] v = Sailing.velocity(yaw, Sailing.SPEED);
				boat.setVelocity(v[0], boat.getVelocity().y, v[1]);
				boat.velocityModified = true;
				if (trader != null) {
					trader.setYaw(yaw);
					trader.setHeadYaw(yaw);
				}
			}
			if (s.ticks % 40 == 0) {
				double moved = Math.hypot(boat.getX() - s.lastX, boat.getZ() - s.lastZ);
				s.stuck = moved < 1 ? s.stuck + 20 : 0;
				s.lastX = boat.getX();
				s.lastZ = boat.getZ();
			}
			if (s.stuck > 200) {
				s.ticks = TRIP_TICKS + 1; // give up next tick
			}
		}
	}

	/** Ashore: the trader steps off onto the nearest dry land and walks into the village. */
	static void land(ServerWorld world, BoatEntity boat, Entity trader, Sail s) {
		s.landed = true;
		s.ticks = 0;
		boat.setVelocity(0, boat.getVelocity().y, 0);
		trader.stopRiding();
		BlockPos at = boat.getBlockPos();
		BlockPos best = null;
		for (BlockPos p : BlockPos.iterateOutwards(at, 4, 3, 4)) {
			if (world.getBlockState(p.down()).isSolidBlock(world, p.down()) && world.getBlockState(p).isAir() && world.getBlockState(p.up()).isAir()) {
				best = p.toImmutable();
				break;
			}
		}
		if (best != null) {
			trader.refreshPositionAndAngles(best.getX() + 0.5, best.getY(), best.getZ() + 0.5, trader.getYaw(), 0);
		}
		if (trader instanceof WanderingTraderEntity w) {
			WorldData data = WorldData.get(world.getServer());
			Village v = data.village(s.village);
			if (v != null) {
				w.setWanderTarget(v.center);
				Building port = v.building(BuildingKind.PORT);
				if (port != null && PortLife.plan(port, akru.villagers.village.build.Blueprint.PORT_LANDING[0], 0,
						akru.villagers.village.build.Blueprint.PORT_LANDING[1]).getSquaredDistance(boat.getX(), port.y, boat.getZ()) < 64) {
					PortLife.unload(world, port, data.village(s.other)); // the cargo goes into the ship's hold
				}
			}
			w.setDespawnDelay(20 * 240);
		}
	}

	/** Boats under sail now (for tests and the debug view). */
	public static int sailing() {
		return sails.size();
	}
}
