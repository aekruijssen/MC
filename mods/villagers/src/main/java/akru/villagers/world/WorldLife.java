package akru.villagers.world;

import akru.villagers.Villagers;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.net.Views;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageDetector;
import akru.villagers.village.VillageLife;
import akru.villagers.village.environment.WaterAccess;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Society;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.personality.Axis;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The world layer in the game: puts villages on the map (surveying the ways between them), turns
 * their societies into {@link Site}s for {@link WorldSim}, sends their notable events out as news,
 * and lets players' travels tell villages of each other.
 */
public final class WorldLife {
	/** A player who walks from one village to another within this many days carries word between them. */
	public static final int TRAVEL_DAYS = 10;
	/** Society events worth telling the neighbours about. */
	static final Set<HistoricalEvent.Kind> NEWSWORTHY = EnumSet.of(HistoricalEvent.Kind.RAID, HistoricalEvent.Kind.FIRE,
			HistoricalEvent.Kind.FLOOD, HistoricalEvent.Kind.FAMINE, HistoricalEvent.Kind.SICKNESS, HistoricalEvent.Kind.HARSH_WINTER,
			HistoricalEvent.Kind.DROUGHT, HistoricalEvent.Kind.STORM, HistoricalEvent.Kind.GOOD_HARVEST, HistoricalEvent.Kind.ELECTION,
			HistoricalEvent.Kind.SUCCESSION, HistoricalEvent.Kind.COUP, HistoricalEvent.Kind.SCHISM, HistoricalEvent.Kind.FESTIVAL,
			HistoricalEvent.Kind.CONSTRUCTION, HistoricalEvent.Kind.FEUD, HistoricalEvent.Kind.DISCOVERY);

	private record Visit(int village, long day) {
	}

	private static final Map<UUID, Visit> lastVisit = new HashMap<>();

	private WorldLife() {
	}

	/** Every few seconds: put one new village on the map, forget lost ones, and follow travellers. */
	public static void ensureAll(MinecraftServer server, WorldData data) {
		WorldState w = data.world;
		w.nodes.keySet().removeIf(id -> {
			if (data.village(id) == null) {
				w.edges.removeIf(e -> e.a == id || e.b == id);
				w.relations.removeIf(r -> r.a == id || r.b == id);
				w.eventsSeen.remove(id);
				w.regionsStale = true;
				return true;
			}
			return false;
		});
		for (Village v : data.villages()) {
			if (!w.nodes.containsKey(v.id) && v.center != null && v.dimension != null) {
				try {
					if (addVillage(server, data, v)) {
						data.markDirty();
						break; // one survey at a time keeps ticks smooth
					}
				} catch (RuntimeException e) {
					Villagers.LOGGER.error("Could not put village {} on the world map", v.id, e);
					break;
				}
			}
		}
		travellers(server, data);
	}

	public static boolean addVillage(MinecraftServer server, WorldData data, Village v) {
		ServerWorld world = world(server, v.dimension);
		if (world == null) {
			return false;
		}
		WorldState.Node n = new WorldState.Node();
		n.village = v.id;
		n.dimension = v.dimension;
		n.x = v.center.getX();
		n.z = v.center.getZ();
		n.coastal = v.environment != null && v.environment.samples > 0
				? v.environment.water == WaterAccess.COAST
				: TerrainProbe.coastal(world, n.x, n.z);
		String today = Views.date(data.calendar.now());
		WorldSim.addNode(data.world, n, today, (other, edge) -> TerrainProbe.survey(world, n, other, edge));
		data.world.eventsSeen.put(v.id, v.society == null ? 0 : v.society.events.size());
		return true;
	}

	@Nullable
	static ServerWorld world(MinecraftServer server, String dimension) {
		Identifier id = Identifier.tryParse(dimension);
		return id == null ? null : server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
	}

	// ------------------------------------------------------------------ each day

	public static void daily(MinecraftServer server, WorldData data) {
		CalendarInstant now = data.calendar.now();
		String today = Views.date(now);
		long day = VillageLife.dayIndex(now);
		try {
			Map<Integer, Site> sites = sites(data);
			news(data, day);
			long seed = server.getOverworld() == null ? 0 : server.getOverworld().getSeed();
			WorldSim.day(data.world, sites, today, day, new Random(seed ^ (day * 0x5DEECE66DL)));
			data.markDirty();
		} catch (RuntimeException e) {
			Villagers.LOGGER.error("The world had trouble with its day", e);
		}
	}

	/** Each village's new notable events go out as news. */
	public static void news(WorldData data, long day) {
		for (Village v : data.villages()) {
			if (v.society == null || !data.world.nodes.containsKey(v.id)) {
				continue;
			}
			List<HistoricalEvent> events = v.society.events;
			int seen = Math.min(data.world.eventsSeen.getOrDefault(v.id, events.size()), events.size());
			for (HistoricalEvent e : events.subList(seen, events.size())) {
				if (NEWSWORTHY.contains(e.kind) && e.title != null) {
					News.post(data.world, v.id, e.title, e.date == null ? "" : e.date, day);
				}
			}
			data.world.eventsSeen.put(v.id, events.size());
		}
	}

	/** The villages on the map as the world sees them. */
	public static Map<Integer, Site> sites(WorldData data) {
		Map<Integer, Site> out = new LinkedHashMap<>();
		for (int id : data.world.nodes.keySet()) {
			Village v = data.village(id);
			if (v != null) {
				out.put(id, site(data, v));
			}
		}
		return out;
	}

	public static Site site(WorldData data, Village v) {
		Site s = new Site(v.id, v.name);
		s.culture = v.cultureId == null ? "" : v.cultureId.toString();
		s.economy = v.economy;
		s.population = SocietyLife.living(data, v).size();
		s.chronicle = line -> {
			v.addChronicle(line);
			data.markDirty();
		};
		Society society = v.society;
		if (society != null) {
			s.customs = society.customs;
			Faith f = society.mainFaith();
			s.faith = f == null ? null : f.name;
			for (Organization o : society.organizations) {
				if (o.active() && o.kind == Organization.Kind.MILITIA) {
					s.militia += o.members.size();
				}
			}
			VillagerProfile leader = SocietyLife.profile(data, society.governance.leader);
			if (leader != null) {
				s.leader = society.governance.title() + " " + leader.displayName();
				if (leader.hasMind()) {
					s.boldness = leader.personality.get(Axis.BOLDNESS);
					s.warmth = leader.personality.get(Axis.WARMTH);
					s.temper = -leader.personality.get(Axis.TEMPER);
				}
			}
		}
		return s;
	}

	// ------------------------------------------------------------------ travellers

	/** Players walking between villages carry word of each to the other. */
	static void travellers(MinecraftServer server, WorldData data) {
		long day = VillageLife.dayIndex(data.calendar.now());
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			Village here = VillageDetector.nearest(data, player.getServerWorld().getRegistryKey().getValue().toString(), player.getBlockPos(),
					VillagersConfig.get().villageRadius);
			if (here == null || !data.world.nodes.containsKey(here.id)) {
				continue;
			}
			Village from = visit(data, player.getUuid(), here, day);
			if (from != null) {
				player.sendMessage(Text.literal("You've brought word of " + from.name + " to " + here.name + ".").formatted(Formatting.GOLD), false);
			}
		}
	}

	/**
	 * A player is in {@code here} today. If they came from another village recently, the two learn of
	 * each other: returns the village they came from then, else null.
	 */
	@Nullable
	public static Village visit(WorldData data, UUID player, Village here, long day) {
		Visit last = lastVisit.put(player, new Visit(here.id, day));
		if (last == null || last.village() == here.id || day - last.day() > TRAVEL_DAYS) {
			return null;
		}
		Village from = data.village(last.village());
		if (from == null || !WorldSim.travelled(data.world, sites(data), from.id, here.id, Views.date(data.calendar.now()))) {
			return null;
		}
		data.markDirty();
		return from;
	}

	/** For tests and commands: forget where players have been. */
	public static void forgetTravels() {
		lastVisit.clear();
	}

	/** Villages known to {@code v}, nearest first. */
	public static List<Edge> known(WorldState w, int v) {
		List<Edge> out = new ArrayList<>();
		for (Edge e : w.edgesOf(v)) {
			if (e.known) {
				out.add(e);
			}
		}
		out.sort((x, y) -> Double.compare(x.cost, y.cost));
		return out;
	}
}
