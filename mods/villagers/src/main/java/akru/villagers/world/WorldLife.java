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
import akru.villagers.village.VillageOrigin;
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
			HistoricalEvent.Kind.CONSTRUCTION, HistoricalEvent.Kind.FEUD, HistoricalEvent.Kind.DISCOVERY, HistoricalEvent.Kind.RECONCILIATION);
	/** Tag on raiders and caravans the mod spawned. */
	public static final String TAG = "villagers_world";
	/** Days between caravans on the same route. */
	static final int CARAVAN_DAYS = 3;
	/** Goods worth at least this many emeralds in a day make a caravan worth showing. */
	static final double CARAVAN_WORTH = 4;

	private record Visit(int village, long day) {
	}

	private static final Map<UUID, Visit> lastVisit = new HashMap<>();

	private WorldLife() {
	}

	/** Every few seconds: put one new village on the map, forget lost ones, and follow travellers. */
	public static void ensureAll(MinecraftServer server, WorldData data) {
		WorldState w = data.world;
		for (int id : new ArrayList<>(w.nodes.keySet())) {
			if (data.village(id) == null) {
				w.remove(id);
			}
		}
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
		TrafficLife.check(server, data);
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
		n.harbour = v.building(akru.villagers.village.build.BuildingKind.DOCK) != null
				|| v.building(akru.villagers.village.build.BuildingKind.PORT) != null || (v.society != null && v.society.establishments.stream()
				.anyMatch(e -> e.open() && e.kind == akru.villagers.village.society.Establishment.Kind.DOCK));
		String today = Views.date(data.calendar.now());
		WorldSim.addNode(data.world, n, today, (other, edge) -> TerrainProbe.survey(world, n, other, edge));
		data.world.eventsSeen.put(v.id, v.society == null ? 0 : v.society.events.size());
		akru.villagers.village.RuinLife.remember(data, v, world.getSeed(), today);
		return true;
	}

	@Nullable
	public static ServerWorld world(MinecraftServer server, String dimension) {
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
			WorldSim.day(data.world, sites, today, day, new Random(seed ^ (day * 0x5DEECE66DL)), intensity(), new GameEvents(server, data, day));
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
			s.laws = society.governance.laws;
			Faith f = society.mainFaith();
			s.faith = f == null ? null : f.name;
			for (Organization o : society.organizations) {
				if (o.active() && o.kind == Organization.Kind.MILITIA) {
					s.militia += o.members.size();
				}
			}
			VillagerProfile leader = SocietyLife.profile(data, society.governance.leader);
			if (leader == null && akru.villagers.player.Citizenship.isPlayer(society.governance.leader)) {
				s.leader = society.governance.title() + " " + society.governance.leader.name;
				s.leaderName = society.governance.leader.name;
			}
			if (leader != null) {
				s.leader = society.governance.title() + " " + leader.displayName();
				s.leaderName = leader.displayName();
				if (leader.hasMind()) {
					s.boldness = leader.personality.get(Axis.BOLDNESS);
					s.warmth = leader.personality.get(Axis.WARMTH);
					s.temper = -leader.personality.get(Axis.TEMPER);
				}
			}
		}
		return s;
	}

	/**
	 * Invents the world's past for {@code years} before today: the villages meet, trade, quarrel,
	 * ally and fight, and today's relations, memories, wars and vassals are what's left of it. Works on
	 * copies of the villages' stores and customs, so the present is unchanged; lines go into each
	 * village's earlier history. Villages that already have dealings are left alone unless
	 * {@code replace}.
	 */
	public static List<String> inventPast(MinecraftServer server, WorldData data, List<Village> targets, double years, boolean replace, long seed) {
		List<String> lines = new ArrayList<>();
		WorldState w = data.world;
		for (Village v : targets) {
			if (!w.nodes.containsKey(v.id) && v.center != null && v.dimension != null) {
				addVillage(server, data, v);
			}
		}
		Set<Integer> ids = new java.util.HashSet<>();
		targets.forEach(v -> ids.add(v.id));
		boolean dealings = w.relations.stream().anyMatch(r -> ids.contains(r.a) || ids.contains(r.b));
		if (dealings && !replace) {
			lines.add("The villages already have dealings with each other; add 'replace' to invent the world's past again.");
			return lines;
		}
		w.relations.removeIf(r -> ids.contains(r.a) || ids.contains(r.b));
		w.reindex();
		Map<Integer, Site> sites = new LinkedHashMap<>();
		for (int id : w.nodes.keySet()) {
			Village v = data.village(id);
			if (v == null) {
				continue;
			}
			Site s = site(data, v);
			s.customs = Society.GSON.fromJson(Society.GSON.toJson(s.customs), akru.villagers.village.society.Customs.class);
			s.economy = s.economy == null ? null : akru.villagers.village.economy.Economy.fromJson(s.economy.toJson());
			s.chronicle = v.past::add;
			sites.put(id, s);
		}
		CalendarInstant now = data.calendar.now();
		int seasonLength = now.seasonLength();
		long today = VillageLife.dayIndex(now);
		long days = Math.round(Math.max(0, Math.min(200, years)) * 4 * seasonLength);
		Random r = new Random(seed ^ 0x77A11DL);
		long lastDay = w.lastDay;
		w.lastDay = Long.MIN_VALUE;
		for (long ago = days; ago >= 1; ago--) {
			String date = Views.date(now.minusSeasons(ago / (double) seasonLength));
			WorldSim.day(w, sites, date, today - ago, r, intensity(), WorldEvents.NONE);
		}
		w.lastDay = lastDay;
		long wars = w.chronicle.stream().filter(l -> l.contains("made war on")).count();
		long pacts = w.relations.stream().filter(x -> x.has(Relation.Treaty.ALLIANCE)).count();
		long trade = w.relations.stream().filter(x -> x.has(Relation.Treaty.TRADE)).count();
		long vassals = w.relations.stream().filter(x -> x.overlord != null).count();
		lines.add("Invented " + Math.round(years) + " years of the world's past: " + w.relations.size() + " pairs of villages with dealings, "
				+ trade + " trade agreements, " + pacts + " alliances, " + wars + " wars" + (vassals > 0 ? ", " + vassals + " vassals" : "") + ".");
		data.markDirty();
		return lines;
	}

	public enum Debug {
		RAID, CARAVAN, WAR, PEACE
	}

	/**
	 * For testing: {@code other} raids {@code here} (in the flesh, whatever the settings), sends it a
	 * caravan, makes war on it, or makes peace with it. Returns what happened.
	 */
	public static String debug(MinecraftServer server, WorldData data, Village here, Village other, Debug what) {
		for (Village v : List.of(here, other)) {
			if (!data.world.nodes.containsKey(v.id)) {
				addVillage(server, data, v);
			}
		}
		Map<Integer, Site> sites = sites(data);
		Site h = sites.get(here.id);
		Site o = sites.get(other.id);
		if (h == null || o == null) {
			return "Those villages aren't on the world map (is the other in a loaded dimension?).";
		}
		ServerWorld world = world(server, here.dimension);
		CalendarInstant now = data.calendar.now();
		String today = Views.date(now);
		long day = VillageLife.dayIndex(now);
		Relation rel = data.world.relationOrNew(here.id, other.id, today);
		Edge e = data.world.edge(here.id, other.id);
		if (e != null && !e.known) {
			e.known = true;
			e.discovered = today;
			e.how = "an op's command";
		}
		GameEvents ev = new GameEvents(server, data, day);
		data.markDirty();
		switch (what) {
			case RAID -> {
				Conflict.Raid raid = Conflict.fight(data.world, sites, o, h, false, new Random(), intensity());
				rel.raids++;
				Conflict.report(data.world, rel, o, h, raid, today, intensity());
				ev.raid(o, h, raid, today);
				int shown = 0;
				boolean eventShowsIt = VillagersConfig.get().liveRaids
						&& (here.origin != VillageOrigin.PLAYER_BUILT || VillagersConfig.get().conflictInvolvesPlayerBuilds);
				if (world != null && !eventShowsIt) {
					shown = spawnRaiders(world, here, other, 2 + Math.min(4, o.militia / 2), false).size();
				}
				return other.name + " raided " + here.name + ": " + (raid.won() ? "the raiders won" : "they were beaten off")
						+ (raid.plunder() >= 1 ? ", carrying off " + Math.round(raid.plunder()) + " emeralds' worth" : "") + "."
						+ (shown > 0 ? " (" + shown + " raiders sent in the flesh.)" : "");
			}
			case CARAVAN -> {
				var trader = world == null ? null : spawnCaravan(world, here, other);
				return trader == null ? "No loaded ground for a caravan on the way from " + other.name + "." : "A caravan from " + other.name + " is on its way in.";
			}
			case WAR -> {
				if (rel.status == Relation.Status.WAR) {
					return "They're already at war.";
				}
				Conflict.declare(data.world, sites, rel, o, h, "an op's command", today, day, ev);
				return other.name + " made war on " + here.name + "."
						+ (intensity().atLeast(Conflict.Intensity.CONQUEST) ? "" : " (The conflict setting is " + intensity().name().toLowerCase()
						+ ", so it will end at the next weekly check.)");
			}
			case PEACE -> {
				Conflict.peace(data.world, rel, o, h, today, day, "%s and %s made peace.", "an op's command", Conflict.RAID_TRUCE_DAYS, ev);
				return other.name + " and " + here.name + " made peace.";
			}
		}
		return "";
	}

	public static Conflict.Intensity intensity() {
		return Conflict.Intensity.parse(VillagersConfig.get().conflict);
	}

	// ------------------------------------------------------------------ what the world tells the game

	/** Raids, wars and caravans, as the game sees them. */
	static final class GameEvents implements WorldEvents {
		final MinecraftServer server;
		final WorldData data;
		final long day;

		GameEvents(MinecraftServer server, WorldData data, long day) {
			this.server = server;
			this.data = data;
			this.day = day;
		}

		@Override
		public void marriage(Site a, Site b, String today) {
			Village va = data.village(a.id);
			Village vb = data.village(b.id);
			if (va != null && vb != null && va.dimension.equals(vb.dimension)) {
				marry(server, data, va, vb, new java.util.Random(day * 31 + a.id * 7L + b.id));
			}
		}

		@Override
		public void raid(Site attacker, Site defender, Conflict.Raid raid, String today) {
			Village a = data.village(attacker.id);
			Village d = data.village(defender.id);
			if (a == null || d == null) {
				return;
			}
			boolean total = intensity() == Conflict.Intensity.TOTAL;
			int killed = 0;
			if (total) {
				killed += casualties(server, data, d, raid.defenderLosses(), p -> p.displayName() + " was killed when " + a.name + " attacked " + d.name);
				casualties(server, data, a, raid.attackerLosses(), p -> p.displayName() + " fell fighting " + d.name);
			}
			if (d.society != null) {
				HistoricalEvent e = new HistoricalEvent(today, HistoricalEvent.Kind.RAID, (raid.battle() ? "Battle with " : "Raiders from ") + a.name
						+ (raid.won() ? (raid.battle() ? ": we lost" : " carried off our goods") : (raid.battle() ? ": we held" : " were beaten off")));
				e.deaths = killed;
				d.society.events.add(e);
				d.society.lastAttack = today;
			}
			if (a.society != null && raid.battle()) {
				a.society.events.add(new HistoricalEvent(today, HistoricalEvent.Kind.RAID, "Battle with " + d.name + (raid.won() ? ": we won" : ": we were beaten")));
			}
			if (VillagersConfig.get().liveRaids && (d.origin != VillageOrigin.PLAYER_BUILT || VillagersConfig.get().conflictInvolvesPlayerBuilds)) {
				ServerWorld world = world(server, d.dimension);
				if (world != null && watched(world, d)) {
					int n = 2 + Math.min(4, attacker.militia / 2);
					spawnRaiders(world, d, a, n, total && VillagersConfig.get().conflictBlockDamage);
				}
			}
			data.markDirty();
		}

		@Override
		public void war(Site attacker, Site defender, String cause, String today) {
			event(attacker.id, today, HistoricalEvent.Kind.FEUD, "War with " + defender.name + " (" + cause + ")");
			event(defender.id, today, HistoricalEvent.Kind.FEUD, "War with " + attacker.name + " (" + cause + ")");
		}

		@Override
		public void peace(Site a, Site b, String terms, String today) {
			if (terms.contains(" sacked ")) {
				Village loser = data.village(b.id);
				if (loser != null) {
					akru.villagers.village.RuinLife.sacked(loser); // shown on its buildings when its land is next loaded
				}
			}
			event(a.id, today, HistoricalEvent.Kind.RECONCILIATION, "Peace with " + b.name + ": " + terms);
			event(b.id, today, HistoricalEvent.Kind.RECONCILIATION, "Peace with " + a.name + ": " + terms);
		}

		void event(int village, String today, HistoricalEvent.Kind kind, String title) {
			Village v = data.village(village);
			if (v != null && v.society != null) {
				v.society.events.add(new HistoricalEvent(today, kind, title));
			}
		}

		@Override
		public void trade(Site from, Site to, double worth, Relation rel) {
			if (!VillagersConfig.get().caravans || worth < CARAVAN_WORTH || day - rel.lastCaravan < CARAVAN_DAYS) {
				return;
			}
			Village f = data.village(from.id);
			Village t = data.village(to.id);
			if (f == null || t == null) {
				return;
			}
			ServerWorld world = world(server, t.dimension);
			if (world != null && watched(world, t) && spawnCaravan(world, t, f) != null) {
				rel.lastCaravan = day;
				t.addChronicle(Views.date(data.calendar.now()) + "  A caravan came from " + f.name + ".");
			}
		}
	}

	/**
	 * A marriage between two villages: an unpartnered grown villager from each (the leader's kin if
	 * there are any) become partners, and the one from the smaller village goes to live in the
	 * larger. Returns the one who moved, or null if there was no one to wed.
	 */
	@org.jetbrains.annotations.Nullable
	public static VillagerProfile marry(MinecraftServer server, WorldData data, Village a, Village b, java.util.Random r) {
		CalendarInstant now = data.calendar.now();
		VillagerProfile x = suitor(data, a, now, r);
		VillagerProfile y = suitor(data, b, now, r);
		if (x == null || y == null) {
			return null;
		}
		akru.villagers.village.PopulationLife.pair(data, a, x, y, now);
		boolean aBigger = a.members.size() >= b.members.size();
		Village to = aBigger ? a : b;
		Village from = aBigger ? b : a;
		VillagerProfile mover = aBigger ? y : x;
		VillagerProfile stays = aBigger ? x : y;
		String today = SocietyLife.date(now);
		move(server, data, mover, from, to);
		String line = mover.displayName() + " of " + from.name + " married " + stays.displayName() + " of " + to.name + ", and went to live in " + to.name + ".";
		from.addChronicle(today + "  " + line);
		to.addChronicle(today + "  " + line);
		mover.addHistory(today + "  Married " + stays.displayName() + " and went to live in " + to.name + ".");
		stays.addHistory(today + "  Married " + mover.displayName() + " of " + from.name + ".");
		return mover;
	}

	/** Who a village would put forward to marry: unpartnered and grown, the leader's kin first. */
	@org.jetbrains.annotations.Nullable
	static VillagerProfile suitor(WorldData data, Village v, CalendarInstant now, java.util.Random r) {
		VillagerProfile leader = v.society == null || v.society.governance.leader == null ? null : SocietyLife.profile(data, v.society.governance.leader);
		VillagerProfile best = null;
		double bestScore = -1;
		for (VillagerProfile p : SocietyLife.living(data, v)) {
			akru.villagers.core.calendar.LifeStage s = p.lifeStage(now).stage();
			if (!p.hasMind() || (s != akru.villagers.core.calendar.LifeStage.YOUNG_ADULT && s != akru.villagers.core.calendar.LifeStage.ADULT) || akru.villagers.village.PopulationLife.partner(data, p) != null) {
				continue;
			}
			boolean kin = leader != null && p != leader && (p.parents.contains(leader.profileId) || leader.parents.stream().anyMatch(p.parents::contains)
					|| leader.familyName != null && leader.familyName.equals(p.familyName));
			double score = (kin ? 10 : 0) + r.nextDouble();
			if (score > bestScore) {
				best = p;
				bestScore = score;
			}
		}
		return best;
	}

	/** A villager goes to live in another village: their villager leaves this one, and comes to the other when its land is loaded. */
	public static void move(MinecraftServer server, WorldData data, VillagerProfile p, Village from, Village to) {
		from.members.remove(p.profileId);
		to.members.add(p.profileId);
		p.villageId = to.id;
		p.lastKnownPos = to.center;
		ServerWorld world = world(server, from.dimension);
		net.minecraft.entity.Entity e = world == null || p.entityUuid == null ? null : world.getEntity(p.entityUuid);
		if (e != null) {
			world.spawnParticles(net.minecraft.particle.ParticleTypes.POOF, e.getX(), e.getY() + 1, e.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
			e.discard();
		} else if (p.entityUuid != null && !p.awaitingBody) {
			// their villager is somewhere unloaded: it's gone when that land loads; a new one comes to the new home
			data.departed.add(p.entityUuid);
			data.rekeyProfile(p, java.util.UUID.randomUUID());
		}
		p.awaitingBody = true;
		data.markDirty();
	}

	/** Kill up to {@code n} grown villagers of the village who aren't in loaded land (those nearby fight it out in the flesh). */
	public static int casualties(MinecraftServer server, WorldData data, Village v, int n, java.util.function.Function<VillagerProfile, String> cause) {
		if (n <= 0) {
			return 0;
		}
		ServerWorld world = world(server, v.dimension);
		CalendarInstant now = data.calendar.now();
		List<VillagerProfile> fighters = new ArrayList<>();
		for (VillagerProfile p : SocietyLife.living(data, v)) {
			boolean grown = p.lifeStage(now).stage().ordinal() >= akru.villagers.core.calendar.LifeStage.ADULT.ordinal();
			boolean present = world != null && world.getEntity(p.entityUuid) != null;
			if (grown && !present) {
				fighters.add(p);
			}
		}
		// the militia stands in front
		Set<String> militia = new java.util.HashSet<>();
		if (v.society != null) {
			for (Organization o : v.society.organizations) {
				if (o.active() && o.kind == Organization.Kind.MILITIA) {
					o.members.forEach(m -> militia.add(m.id));
				}
			}
		}
		fighters.sort((x, y) -> Boolean.compare(militia.contains(y.profileId.toString()), militia.contains(x.profileId.toString())));
		int killed = 0;
		for (VillagerProfile p : fighters) {
			if (killed >= n) {
				break;
			}
			akru.villagers.villager.VillagerTracker.recordDeath(data, p, cause.apply(p), v.center);
			killed++;
		}
		return killed;
	}

	/** Someone is near enough to see it, and the land is loaded. */
	static boolean watched(ServerWorld world, Village v) {
		if (!world.isChunkLoaded(v.center.getX() >> 4, v.center.getZ() >> 4)) {
			return false;
		}
		double r = VillagersConfig.get().villageRadius * 2.0;
		return !world.getPlayers(p -> !p.isSpectator() && p.squaredDistanceTo(v.center.getX(), p.getY(), v.center.getZ()) <= r * r).isEmpty();
	}

	/**
	 * A spot on the ground {@code distance} blocks from the village toward the other village (or nearer),
	 * where mobs move: land that's merely loaded would leave raiders or a caravan standing frozen.
	 */
	@Nullable
	public static net.minecraft.util.math.BlockPos approach(ServerWorld world, Village to, Village from, int distance) {
		double dx = from.center.getX() - to.center.getX();
		double dz = from.center.getZ() - to.center.getZ();
		double len = Math.max(1, Math.hypot(dx, dz));
		for (int d = distance; d >= 0; d -= 8) { // the centre itself as a last resort: they've just arrived
			int x = to.center.getX() + (int) Math.round(dx / len * d);
			int z = to.center.getZ() + (int) Math.round(dz / len * d);
			if (world.isChunkLoaded(x >> 4, z >> 4) && world.shouldTick(new net.minecraft.util.math.BlockPos(x, 0, z))) {
				int y = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
				net.minecraft.util.math.BlockPos p = new net.minecraft.util.math.BlockPos(x, y, z);
				if (world.getBlockState(p.down()).isSolidBlock(world, p.down()) || world.getBlockState(p.down()).isOf(net.minecraft.block.Blocks.WATER)) {
					return p;
				}
			}
		}
		return null;
	}

	/** A raiding party (pillagers, and in total war with block damage a ravager) comes for the village. */
	public static List<net.minecraft.entity.mob.MobEntity> spawnRaiders(ServerWorld world, Village target, Village from, int n, boolean ravager) {
		List<net.minecraft.entity.mob.MobEntity> out = new ArrayList<>();
		net.minecraft.util.math.BlockPos at = approach(world, target, from, 32);
		if (at == null) {
			return out;
		}
		for (int i = 0; i < n + (ravager ? 1 : 0); i++) {
			boolean beast = ravager && i == n;
			net.minecraft.entity.mob.MobEntity m = beast ? net.minecraft.entity.EntityType.RAVAGER.create(world) : net.minecraft.entity.EntityType.PILLAGER.create(world);
			if (m == null) {
				continue;
			}
			m.refreshPositionAndAngles(at.getX() + 0.5 + (i % 3) - 1, at.getY(), at.getZ() + 0.5 + (i / 3) - 1, 0, 0);
			m.initialize(world, world.getLocalDifficulty(at), net.minecraft.entity.SpawnReason.EVENT, null, null);
			m.setCustomName(Text.literal((beast ? "Warbeast of " : "Raider from ") + from.name));
			m.addCommandTag(TAG);
			if (m instanceof net.minecraft.entity.mob.PatrolEntity p) {
				p.setPatrolTarget(target.center);
				p.setPatrolLeader(i == 0);
			}
			world.spawnEntityAndPassengers(m);
			out.add(m);
		}
		return out;
	}

	/** A caravan: a trader with two pack llamas walks into the village from the other one. */
	@Nullable
	public static net.minecraft.entity.passive.WanderingTraderEntity spawnCaravan(ServerWorld world, Village to, Village from) {
		net.minecraft.util.math.BlockPos at = approach(world, to, from, 40);
		if (at == null) {
			return null;
		}
		var trader = net.minecraft.entity.EntityType.WANDERING_TRADER.create(world);
		if (trader == null) {
			return null;
		}
		trader.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		trader.setCustomName(Text.literal("Caravan from " + from.name));
		trader.setDespawnDelay(4800);
		trader.setWanderTarget(to.center);
		trader.addCommandTag(TAG);
		world.spawnEntity(trader);
		for (int i = 0; i < 2; i++) {
			var llama = net.minecraft.entity.EntityType.TRADER_LLAMA.create(world);
			if (llama == null) {
				continue;
			}
			llama.refreshPositionAndAngles(at.getX() + 0.5 + (i == 0 ? 1.5 : -1.5), at.getY(), at.getZ() + 0.5, 0, 0);
			llama.addCommandTag(TAG);
			world.spawnEntity(llama);
			llama.attachLeash(trader, true);
		}
		return trader;
	}

	// ------------------------------------------------------------------ travellers

	/** Players walking between villages carry word of each to the other. */
	static void travellers(MinecraftServer server, WorldData data) {
		long day = VillageLife.dayIndex(data.calendar.now());
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			Village here = VillageDetector.nearest(data, player.getServerWorld().getRegistryKey().getValue().toString(), player.getBlockPos(),
					VillagersConfig.get().villageRadius);
			if (here != null && akru.villagers.player.CivicLife.on()) {
				akru.villagers.player.CivicLife.present(data, here, player);
			}
			if (here != null) {
				akru.villagers.village.justice.JusticeLife.guard(server, data, player, here);
			}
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
