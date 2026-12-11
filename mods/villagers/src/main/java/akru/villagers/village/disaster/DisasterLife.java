package akru.villagers.village.disaster;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.net.Views;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.build.Building;
import akru.villagers.village.economy.Good;
import akru.villagers.village.economy.Hardship;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.needs.Need;
import akru.villagers.world.Edge;
import akru.villagers.world.Relation;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.block.Blocks;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The game side of disasters: each village's day may bring one (from its land's hazards and the
 * season), which takes from the stores, shakes its people, goes into its history and the news, brings
 * help from friendly neighbours and relief requests for players, and can be seen and heard by players
 * who are there. The rules are in {@link Disasters}.
 */
public final class DisasterLife {
	private DisasterLife() {
	}

	/** The village's day, before its economy runs. */
	public static void daily(MinecraftServer server, WorldData data, Village v, List<VillagerProfile> members, Random random) {
		long today = VillageLife.dayIndex(data.calendar.now());
		String date = Views.date(data.calendar.now());
		for (Disaster d : new ArrayList<>(v.disasters)) {
			if (d.over(today)) {
				v.disasters.remove(d);
				if (d.days > 1) {
					v.addChronicle(date + "  The " + d.kind.noun() + " was over.");
				}
			}
		}
		VillagersConfig config = VillagersConfig.get();
		if (!config.disasters || v.economy == null || members.isEmpty()) {
			return;
		}
		ServerWorld world = VillageLife.world(server, v);
		int free = world == null ? -1 : VillageLife.freeBeds(world, v);
		double crowding = free < 0 ? 0 : Math.max(0, 1 - free / 3.0);
		double food = v.economy.foodDays();
		double hunger = food < 5 ? 1 - food / 5 : 0;
		Disasters.Odds odds = new Disasters.Odds(VillageLife.environment(v).hazards, data.calendar.now().season(), data.calendar.now().seasonLength(),
				crowding, hunger, config.disasterRate, laws(v));
		Disaster d = Disasters.roll(v.disasters, odds, today, date, random);
		if (d != null) {
			strike(server, data, v, members, d);
		}
	}

	/** A disaster strikes {@code v} now. Returns what it took. */
	public static Disasters.Strike strike(MinecraftServer server, WorldData data, Village v, List<VillagerProfile> members, Disaster d) {
		String date = Views.date(data.calendar.now());
		v.disasters.removeIf(x -> x.kind == d.kind);
		if (d.days > 1) {
			v.disasters.add(d);
		}
		Disasters.Strike s = v.economy == null ? new Disasters.Strike(Map.of(), 0, 0) : Disasters.strike(d, v.economy);
		for (VillagerProfile p : members) {
			if (p.hasMind()) {
				p.needs.add(Need.SECURITY, s.security());
				p.needs.add(Need.COMFORT, s.comfort());
			}
		}
		String what = Character.toUpperCase(d.describe().charAt(0)) + d.describe().substring(1);
		String line = what + " struck " + v.name + (s.lost().isEmpty() ? "" : "; the stores lost " + losses(s.lost())) + ".";
		v.addChronicle(date + "  " + line);
		if (v.society != null) {
			SocietyLife.event(v.society, date, d.kind.event, what + " struck the village.", null);
		}
		List<String> helpers = aid(data, v, d, date);
		if (!helpers.isEmpty()) {
			v.addChronicle(date + "  " + String.join(", ", helpers) + " sent help after the " + d.kind.noun() + ".");
		}
		v.players.planned = -1000; // ask for relief now
		show(server, v, d, line);
		data.markDirty();
		return s;
	}

	/** Friendly neighbours send what they can spare. Returns their names. */
	static List<String> aid(WorldData data, Village v, Disaster d, String date) {
		List<String> names = new ArrayList<>();
		if (v.economy == null) {
			return names;
		}
		for (Edge e : data.world.edgesOf(v.id)) {
			if (!e.known) {
				continue;
			}
			Village o = data.village(e.a == v.id ? e.b : e.a);
			Relation r = o == null ? null : data.world.relation(v.id, o.id);
			if (o == null || o.economy == null || r == null || r.status == Relation.Status.WAR || r.status == Relation.Status.SKIRMISHES
					|| r.status == Relation.Status.EMBARGO) {
				continue;
			}
			List<Disasters.Aid> sent = Disasters.aid(o.economy, v.economy, d, r.opinion);
			if (sent.isEmpty()) {
				continue;
			}
			r.opinion = Math.min(100, r.opinion + Disasters.AID_GRATITUDE);
			r.remember(date, o.name + " sent help after the " + d.kind.noun() + " in " + v.name, 0.4f);
			List<String> parts = new ArrayList<>();
			sent.forEach(a -> parts.add(Math.round(a.amount()) + " " + a.good().displayName().toLowerCase(Locale.ROOT)));
			o.addChronicle(date + "  Sent " + String.join(", ", parts) + " to " + v.name + " after the " + d.kind.noun() + ".");
			names.add(o.name);
		}
		return names;
	}

	static String losses(Map<Good, Double> lost) {
		List<String> parts = new ArrayList<>();
		lost.forEach((g, n) -> parts.add(Math.round(n) + " " + g.displayName().toLowerCase(Locale.ROOT)));
		return String.join(", ", parts);
	}

	/** How the disasters under way weigh on the village's day. */
	public static Hardship hardship(Village v) {
		return v.disasters.isEmpty() ? Hardship.NONE : Disasters.hardship(v.disasters, laws(v));
	}

	static akru.villagers.village.society.Laws laws(Village v) {
		return v.society == null ? akru.villagers.village.society.Laws.NONE : akru.villagers.village.society.Laws.of(v.society.governance.laws);
	}

	/** Players in the village see and hear it, and are told. */
	static void show(MinecraftServer server, Village v, Disaster d, String line) {
		ServerWorld world = VillageLife.world(server, v);
		if (world == null || !world.getChunkManager().isChunkLoaded(v.center.getX() >> 4, v.center.getZ() >> 4)) {
			return;
		}
		int radius = VillagersConfig.get().villageRadius;
		List<ServerPlayerEntity> here = new ArrayList<>();
		for (ServerPlayerEntity p : world.getPlayers()) {
			if (p.getBlockPos().isWithinDistance(v.center, radius + 16)) {
				here.add(p);
			}
		}
		if (here.isEmpty()) {
			return;
		}
		here.forEach(p -> p.sendMessage(Text.literal(line).formatted(Formatting.RED), false));
		BlockPos at = site(world, v);
		double x = at.getX() + 0.5;
		double y = at.getY() + 1.5;
		double z = at.getZ() + 0.5;
		switch (d.kind) {
			case FIRE -> {
				world.spawnParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, x, y + 2, z, 40, 1.5, 1, 1.5, 0.02);
				world.spawnParticles(ParticleTypes.FLAME, x, y, z, 60, 1.5, 1, 1.5, 0.02);
				world.playSound(null, at, SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.BLOCKS, 2f, 1f);
			}
			case FLOOD -> {
				world.spawnParticles(ParticleTypes.SPLASH, x, y - 1, z, 200, 6, 0.3, 6, 0.1);
				world.playSound(null, at, SoundEvents.WEATHER_RAIN, SoundCategory.WEATHER, 2f, 0.8f);
			}
			case STORM -> {
				LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world);
				if (bolt != null) {
					bolt.refreshPositionAfterTeleport(x + 12, y, z + 12);
					bolt.setCosmetic(true);
					world.spawnEntity(bolt);
				}
			}
			case ROCKFALL -> {
				world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.STONE.getDefaultState()), x, y + 4, z, 120, 3, 2, 3, 0.2);
				world.playSound(null, at, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 0.6f, 0.6f);
			}
			case HARSH_WINTER -> world.spawnParticles(ParticleTypes.SNOWFLAKE, x, y + 3, z, 200, 8, 3, 8, 0.02);
			case SICKNESS -> world.spawnParticles(ParticleTypes.SNEEZE, x, y, z, 30, 3, 1, 3, 0.02);
			case DROUGHT -> world.spawnParticles(ParticleTypes.WHITE_ASH, x, y + 2, z, 120, 8, 2, 8, 0.01);
		}
	}

	/** Where to show it: a house if the village has one, else its centre, at the surface. */
	static BlockPos site(ServerWorld world, Village v) {
		BlockPos at = v.center;
		for (Building b : v.buildings) {
			if (b.kind == akru.villagers.village.build.BuildingKind.HOUSE) {
				at = new BlockPos(b.x + b.width / 2, b.y, b.z + b.depth / 2);
				break;
			}
		}
		return world.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at);
	}

	/** A short line for screens: "Drought (12 days left)". */
	public static String describe(Disaster d, long today) {
		long left = d.daysLeft(today);
		return d.kind.displayName() + (d.severity >= 0.75f ? ", terrible" : d.severity >= 0.5f ? ", bad" : "") + " (" + left + " day" + (left == 1 ? "" : "s")
				+ " left)";
	}

	@Nullable
	public static Disaster.Kind kind(String id) {
		for (Disaster.Kind k : Disaster.Kind.values()) {
			if (k.id().equalsIgnoreCase(id)) {
				return k;
			}
		}
		return null;
	}
}
