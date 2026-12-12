package akru.villagers.village;

import akru.villagers.Villagers;
import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.village.build.Builder;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.economy.Economy;
import akru.villagers.village.economy.EconomyDay;
import akru.villagers.village.economy.Good;
import akru.villagers.village.environment.EnvironmentProfile;
import akru.villagers.village.environment.EnvironmentSampler;
import akru.villagers.village.environment.WaterAccess;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Festival;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Society;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.Relationship;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestTypes;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The village as a place that works: surveying its land, drawing up its arms, running its stores day
 * by day, people moving in and out, and civic buildings going up. {@link SocietyLife} runs its
 * politics and customs; this runs its land, economy and people's comings and goings.
 */
public final class VillageLife {
	/** Days between attempts to find land for a building when none was free. */
	static final int BUILD_RETRY_DAYS = 7;

	private VillageLife() {
	}

	public static long dayIndex(CalendarInstant now) {
		return now.seasonIndex() * now.seasonLength() + now.day();
	}

	@Nullable
	public static ServerWorld world(MinecraftServer server, Village v) {
		Identifier id = Identifier.tryParse(v.dimension);
		return id == null ? null : server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
	}

	/** Every few seconds: survey new villages' land, draw up arms, open the stores. Cheap when nothing's missing. */
	public static void ensureAll(MinecraftServer server, WorldData data) {
		for (Village v : data.villages()) {
			ensure(server, data, v);
		}
	}

	public static void ensure(MinecraftServer server, WorldData data, Village v) {
		ServerWorld world = world(server, v);
		if ((v.environment == null || v.environment.samples == 0) && world != null
				&& world.getChunkManager().isChunkLoaded(v.center.getX() >> 4, v.center.getZ() >> 4)) {
			EnvironmentProfile e = EnvironmentSampler.survey(world, v.center);
			if (e != null) {
				v.environment = e;
				data.markDirty();
			}
		}
		if (v.heraldry == null && v.society != null) {
			v.heraldry = arms(v, server.getOverworld() == null ? 0 : server.getOverworld().getSeed());
			data.markDirty();
		}
		if (v.economy == null && VillagersConfig.get().villageEconomy && !v.members.isEmpty()) {
			EnvironmentProfile env = environment(v);
			v.economy = Economy.starting(SocietyLife.living(data, v).size(), env.abundance(Good.GRAIN) >= env.abundance(Good.PRODUCE) ? 0.6 : 0.4);
			v.economy.lastDay = dayIndex(data.calendar.now());
			data.markDirty();
		}
	}

	public static Heraldry arms(Village v, long seed) {
		Culture c = CultureRegistry.get(v.cultureId);
		List<String> types = new ArrayList<>();
		c.villagerTypes().forEach(t -> types.add(t.toString()));
		types.add(v.cultureId.toString());
		CultureValue top = null;
		if (v.society != null) {
			float best = -1;
			for (CultureValue cv : CultureValue.values()) {
				float x = v.society.customs.value(cv);
				if (x > best) {
					best = x;
					top = cv;
				}
			}
		}
		boolean water = v.environment != null && (v.environment.water == WaterAccess.RIVER || v.environment.water == WaterAccess.COAST);
		return Heraldry.generate(Heraldry.style(v.structureId, types), top, water, new Random(seed ^ (v.id * 0x9E3779B97F4A7C15L)));
	}

	public static EnvironmentProfile environment(Village v) {
		return v.environment != null ? v.environment : new EnvironmentProfile();
	}

	// ------------------------------------------------------------------ each day

	public static void daily(MinecraftServer server, WorldData data) {
		CalendarInstant now = data.calendar.now();
		VillagersConfig config = VillagersConfig.get();
		for (Village v : new ArrayList<>(data.villages())) {
			try {
				ensure(server, data, v);
				List<VillagerProfile> members = SocietyLife.living(data, v);
				RuinLife.daily(data, v, members, now);
				moods(members);
				akru.villagers.village.disaster.DisasterLife.daily(server, data, v, members, new Random(v.id * 7_919L + dayIndex(now) * 31));
				akru.villagers.village.justice.JusticeLife.daily(server, data, v, members, new Random(v.id * 104_729L + dayIndex(now) * 17));
				if (config.households) {
					PopulationLife.daily(world(server, v), data, v, members, now, new Random(v.id * 15_485_863L + dayIndex(now) * 13));
					members = SocietyLife.living(data, v);
				}
				if (config.villageEconomy && v.economy != null) {
					economy(data, v, members, now);
				}
				ServerWorld world = world(server, v);
				if (world == null) {
					continue;
				}
				if (v.economy != null) {
					// the stores set out afresh in the storehouse; what's gone missing (or been left) since is noticed
					java.util.Map<akru.villagers.village.economy.Good, Integer> changed = WorkLife.setOutStores(world, v);
					changed.forEach((g, d) -> {
						if (d <= -16) {
							v.addChronicle(SocietyLife.date(now) + "  " + Math.abs(d) + " of the village's " + g.displayName().toLowerCase()
									+ " went missing from the storehouse.");
						} else if (d >= 16) {
							v.addChronicle(SocietyLife.date(now) + "  Someone left " + d + " " + g.displayName().toLowerCase() + " in the storehouse for the village.");
						}
					});
				}
				Building tavernHere = v.building(BuildingKind.TAVERN);
				if (tavernHere != null) {
					WorkLife.toHand(world, tavernHere);
				}
				for (Building farm : v.buildings) {
					if (akru.villagers.village.build.Farms.farm(farm.kind)) {
						if (config.villageEconomy && v.economy != null && !members.isEmpty()) {
							akru.villagers.village.build.Farms.yield(farm.kind, farm.crop).forEach(v.economy::add);
						}
						FarmLife.stock(world, farm);
					}
					if (farm.kind == BuildingKind.PORT) {
						akru.villagers.world.PortLife.moor(world, farm); // boats taken in the night are replaced
					}
				}
				if (config.placeCivicBuildings && !members.isEmpty() && v.abandoned == null && v.pendingRuin.isEmpty()) {
					mend(world, v, members.size(), now);
				}
				Random random = new Random(v.id * 1_000_003L + dayIndex(now));
				if (config.migration && !members.isEmpty()) {
					migrate(world, data, v, members, now, random);
				}
				if (now.day() == 1 && v.society != null) {
					reviewPolicies(world, data, v, members, now);
				}
				boolean generated = v.origin == VillageOrigin.VANILLA || v.origin == VillageOrigin.MODDED;
				if (config.placeCivicBuildings && generated && !members.isEmpty()) {
					if (!buildNext(world, data, v, now)) {
						projects(world, data, v, members, now);
					}
				}
				if (config.roads && !members.isEmpty() && (generated || !v.buildings.isEmpty())) {
					RoadLife.plan(world, data, v);
				}
				if (config.placeCivicBuildings && generated && v.abandoned == null && v.pendingRuin.isEmpty()) {
					WallLife.daily(world, v, members.size(), now);
					if (config.walls && random.nextDouble() < 0.2) {
						WallLife.upgrade(world, v, now);
					}
				}
				akru.villagers.player.PlayerLife.requests(server, data, v);
			} catch (RuntimeException e) {
				Villagers.LOGGER.error("Village {} had trouble with its day", v.id, e);
			}
		}
		data.markDirty();
	}

	/** Counts days spent unhappy, which is what makes people think of leaving. */
	static void moods(List<VillagerProfile> members) {
		for (VillagerProfile p : members) {
			if (!p.hasMind()) {
				continue;
			}
			if (p.mood == Mood.MISERABLE || p.mood == Mood.STRESSED) {
				p.unhappyDays++;
			} else {
				p.unhappyDays = Math.max(0, p.unhappyDays - 2);
			}
		}
	}

	// ------------------------------------------------------------------ economy

	public static EconomyDay.Result economy(WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now) {
		Economy e = v.economy;
		long day = dayIndex(now);
		if (e.lastDay == day) {
			return null;
		}
		e.lastDay = day;
		if (e.seasonIndex != now.seasonIndex()) {
			if (e.season.days > 0) {
				e.lastSeason = e.season;
			}
			e.season = new akru.villagers.village.economy.Ledger();
			e.seasonIndex = now.seasonIndex();
		}
		Society s = v.society;
		List<EconomyDay.Person> people = new ArrayList<>();
		for (VillagerProfile p : members) {
			people.add(person(s, p, now));
		}
		Governance g = s == null ? new Governance() : s.governance;
		boolean festival = false;
		if (s != null) {
			for (Festival f : s.festivals) {
				if (f.isOn(now)) {
					festival = true;
				}
			}
		}
		EconomyDay.Result r = EconomyDay.run(e, new EconomyDay.Inputs(people, environment(v), now.season(),
				g.policy(Governance.Policy.TAXES), g.policy(Governance.Policy.TRADE), g.policy(Governance.Policy.DEFENCE), g.policy(Governance.Policy.FESTIVALS),
				festival, open(s, Establishment.Kind.GRANARY), open(s, Establishment.Kind.SCHOOL) || open(s, Establishment.Kind.LIBRARY),
				open(s, Establishment.Kind.MARKET), open(s, Establishment.Kind.DOCK), akru.villagers.village.disaster.DisasterLife.hardship(v)));
		apply(v, members, r, e);
		String today = SocietyLife.date(now);
		boolean noted = e.lastShortageNoted != null && recent(e.lastShortageNoted, now, 10);
		if (!noted && r.fed() < 0.6) {
			v.addChronicle(today + "  Food ran short: the stores fed only " + Math.round(r.fed() * 100) + "% of what was needed.");
			if (s != null && r.fed() < 0.35) {
				SocietyLife.event(s, today, HistoricalEvent.Kind.FAMINE, "Famine: the stores ran nearly empty.", null);
			}
			e.lastShortageNoted = today;
		} else if (!noted && r.cold() > 0.3f && r.warmth() < 0.5) {
			v.addChronicle(today + "  Firewood ran short in the cold.");
			e.lastShortageNoted = today;
		}
		return r;
	}

	static EconomyDay.Person person(@Nullable Society s, VillagerProfile p, CalendarInstant now) {
		LifeStage stage = p.lifeStage(now).stage();
		float work = switch (stage) {
			case BABY, CHILD -> 0f;
			case TEENAGER, ELDER -> 0.5f;
			default -> 1f;
		};
		float appetite = switch (stage) {
			case BABY -> 0.4f;
			case CHILD -> 0.6f;
			case TEENAGER -> 0.9f;
			case ELDER -> 0.8f;
			default -> 1f;
		};
		Skill primary = ProfessionSkills.forProfession(p.profession);
		String id = p.profileId.toString();
		boolean militia = s != null && s.organizations.stream()
				.anyMatch(o -> o.active() && o.kind == Organization.Kind.MILITIA && o.members.stream().anyMatch(r -> r.is(id)));
		return new EconomyDay.Person(p.profession, work, appetite, primary == null ? 0 : p.skills.get(primary),
				p.hasMind() ? p.mood.typicalScore() : 50, militia, stage == LifeStage.ELDER);
	}

	/** What the stores did for people today: meals they can eat, warmth, clothing. */
	static void apply(Village v, List<VillagerProfile> members, EconomyDay.Result r, Economy e) {
		for (VillagerProfile p : members) {
			if (!p.hasMind()) {
				continue;
			}
			p.storesMeals = (float) (r.fed() * 4); // four meals of 25 cover a day's hunger (84)
			if (r.cold() > 0.2f && r.warmth() < 0.999) {
				p.needs.add(Need.WARMTH, (float) (-30 * r.cold() * (1 - r.warmth())));
			}
			if (e.met(Good.WOOL) < 0.5 || e.met(Good.LEATHER) < 0.5) {
				p.needs.add(Need.COMFORT, -3f);
			}
		}
	}

	/** A meal from the village stores, for a hungry villager with nothing in their pockets. Returns the food item eaten, or null. */
	@Nullable
	public static String mealFromStores(@Nullable Village v, VillagerProfile p, Random random) {
		if (v == null || v.economy == null || p.storesMeals < 1 || !VillagersConfig.get().villageEconomy) {
			return null;
		}
		p.storesMeals -= 1;
		Economy e = v.economy;
		double total = e.food();
		if (total <= 0) {
			return "minecraft:bread";
		}
		double pick = random.nextDouble() * total;
		for (Good g : Good.values()) {
			if (!g.food()) {
				continue;
			}
			pick -= e.stock(g);
			if (pick <= 0) {
				return g.mealItem();
			}
		}
		return "minecraft:bread";
	}

	static boolean open(@Nullable Society s, Establishment.Kind kind) {
		return s != null && s.establishments.stream().anyMatch(x -> x.open() && x.kind == kind);
	}

	static boolean recent(String date, CalendarInstant now, int days) {
		try {
			CalendarInstant then = CalendarInstant.of(akru.villagers.core.calendar.CalendarDate.parse(date), VillagersConfig.get().startingYear, now.seasonLength());
			return dayIndex(now) - dayIndex(then) < days;
		} catch (RuntimeException ex) {
			return false;
		}
	}

	// ------------------------------------------------------------------ moving in and out

	static void migrate(ServerWorld world, WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now, Random random) {
		long day = dayIndex(now);
		String today = SocietyLife.date(now);
		if (!world.getChunkManager().isChunkLoaded(v.center.getX() >> 4, v.center.getZ() >> 4)) {
			return;
		}
		// leaving
		if (day - v.lastDeparture >= Migration.COOLDOWN_DAYS) {
			for (VillagerProfile p : members) {
				if (p.unhappyDays < Migration.UNHAPPY_DAYS) {
					continue;
				}
				int family = 0;
				int friends = 0;
				for (var en : p.relationships.all().entrySet()) {
					if (!v.members.contains(en.getKey())) {
						continue;
					}
					Relationship r = en.getValue();
					if (r.isFamily()) {
						family++;
					} else if (r.affinity > 40) {
						friends++;
					}
				}
				boolean leader = v.society != null && v.society.governance.leader != null && v.society.governance.leader.is(p.profileId.toString());
				LifeStage stage = p.lifeStage(now).stage();
				double chance = Migration.leaveChance(p.unhappyDays, family, friends, leader, stage.ordinal() < LifeStage.YOUNG_ADULT.ordinal());
				if (chance > 0 && random.nextDouble() < chance) {
					Entity entity = p.entityUuid == null ? null : world.getEntity(p.entityUuid);
					if (entity instanceof VillagerEntity villager && villager.isAlive()) {
						leave(world, data, v, p, villager, today, now);
						v.lastDeparture = day;
						break;
					}
				}
			}
		}
		// arriving
		if (day - v.lastArrival >= Migration.COOLDOWN_DAYS) {
			int freeBeds = (int) world.getPointOfInterestStorage().count(t -> t.matchesKey(PointOfInterestTypes.HOME), v.center,
					VillagersConfig.get().villageRadius, PointOfInterestStorage.OccupationStatus.HAS_SPACE);
			if (freeBeds <= 0) {
				return;
			}
			var stats = VillageReport.stats(world.getServer(), v, data, now, members);
			float prosperity = stat(stats, "Prosperity");
			float happiness = stat(stats, "Happiness");
			float safety = stat(stats, "Safety");
			float outsiders = v.society == null ? 50 : v.society.governance.policy(Governance.Policy.OUTSIDERS);
			float openness = v.society == null ? 0.5f : v.society.customs.outsiders;
			double attract = Migration.attractiveness(prosperity, happiness, safety, v.economy == null ? 20 : v.economy.foodDays(), outsiders, openness);
			if (random.nextDouble() < Migration.arrivalChance(attract, freeBeds, members.size())) {
				if (arrive(world, data, v, now, today, "drawn by its good name") != null) {
					v.lastArrival = day;
				}
			}
		}
	}

	private static float stat(List<VillageStats.Stat> stats, String name) {
		for (VillageStats.Stat s : stats) {
			if (s.name().equals(name)) {
				return s.value();
			}
		}
		return 50;
	}

	/** A villager leaves for distant lands: their entity goes, their record stays. */
	public static void leave(ServerWorld world, WorldData data, Village v, VillagerProfile p, @Nullable VillagerEntity villager, String today,
			CalendarInstant now) {
		leave(world, data, v, p, villager, today, now, p.moodReasons.isEmpty() ? "unhappy" : "unhappy (" + p.moodReasons.get(0).toLowerCase() + ")");
	}

	/** As above, for a given reason ("unhappy", "exiled for theft"). */
	public static void leave(ServerWorld world, WorldData data, Village v, VillagerProfile p, @Nullable VillagerEntity villager, String today,
			CalendarInstant now, String reason) {
		p.addHistory(today + "  Left " + v.name + " for distant lands, " + reason + ".");
		p.status = ProfileStatus.MOVED_AWAY;
		v.members.remove(p.profileId);
		SocietyUpkeep.onDeath(data, p, "moved away");
		for (var en : p.relationships.all().entrySet()) {
			VillagerProfile other = data.profile(en.getKey());
			if (other != null && other.isAlive() && other.hasMind() && (en.getValue().isFamily() || en.getValue().affinity > 30)) {
				other.memories.add(Memories.of(MemoryType.SAW_FRIEND_LEAVE, p.profileId, p.displayName(), now, p.displayName() + " moved away"));
			}
		}
		v.addChronicle(today + "  " + p.displayName() + " left the village for distant lands, " + reason + ".");
		if (villager != null) {
			world.spawnParticles(net.minecraft.particle.ParticleTypes.POOF, villager.getX(), villager.getY() + 1, villager.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
			villager.discard();
		}
		data.markDirty();
	}

	/** A newcomer arrives at the village bell (or centre). */
	@Nullable
	public static VillagerProfile arrive(ServerWorld world, WorldData data, Village v, CalendarInstant now, String today, String why) {
		BlockPos at = v.bells.isEmpty() ? v.center : v.bells.iterator().next();
		BlockPos ground = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at.add(2, 0, 2));
		VillagerEntity villager = EntityType.VILLAGER.create(world);
		if (villager == null) {
			return null;
		}
		villager.refreshPositionAndAngles(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, world.random.nextFloat() * 360f, 0);
		villager.initialize(world, world.getLocalDifficulty(ground), SpawnReason.EVENT, null, null);
		if (!world.spawnEntity(villager)) {
			return null;
		}
		VillagerProfile p = VillagerTracker.process(world, villager, data);
		if (p.villageId != v.id) {
			Village old = data.village(p.villageId);
			if (old != null) {
				old.members.remove(p.profileId);
			}
			p.villageId = v.id;
			v.members.add(p.profileId);
		}
		p.addHistory(today + "  Arrived in " + v.name + " from distant lands, " + why + ".");
		if (p.hasMind()) {
			p.memories.add(Memories.of(MemoryType.ARRIVED, null, "", now, "Came to " + v.name));
		}
		v.addChronicle(today + "  " + p.displayName() + " arrived from distant lands, " + why + ".");
		data.markDirty();
		return p;
	}

	// ------------------------------------------------------------------ civic buildings

	static final BuildingKind[] ORDER = {BuildingKind.NOTICE_BOARD, BuildingKind.STOREHOUSE, BuildingKind.TOWN_HALL};

	/** @return true while starter buildings are still to come (so projects wait) */
	static boolean buildNext(ServerWorld world, WorldData data, Village v, CalendarInstant now) {
		long day = dayIndex(now);
		for (BuildingKind kind : ORDER) {
			if (v.building(kind) == null) {
				if (day - v.lastBuildAttempt >= BUILD_RETRY_DAYS) {
					v.lastBuildAttempt = day;
					build(world, data, v, kind, now);
				}
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ projects and policies

	public static int freeBeds(ServerWorld world, Village v) {
		if (!world.getChunkManager().isChunkLoaded(v.center.getX() >> 4, v.center.getZ() >> 4)) {
			return -1;
		}
		return (int) world.getPointOfInterestStorage().count(t -> t.matchesKey(PointOfInterestTypes.HOME), v.center,
				VillagersConfig.get().villageRadius, PointOfInterestStorage.OccupationStatus.HAS_SPACE);
	}

	/** Days since monsters or raiders last attacked the village (a large number if never). */
	public static int daysSinceAttack(Village v, CalendarInstant now) {
		return daysSinceRaid(v.society, now);
	}

	static int daysSinceRaid(@Nullable Society s, CalendarInstant now) {
		if (s == null || s.lastAttack == null) {
			return 100_000;
		}
		try {
			CalendarInstant then = CalendarInstant.of(akru.villagers.core.calendar.CalendarDate.parse(s.lastAttack), VillagersConfig.get().startingYear, now.seasonLength());
			return (int) Math.max(0, dayIndex(now) - dayIndex(then));
		} catch (RuntimeException e) {
			return 100_000;
		}
	}

	/** At the start of each season the leader looks over the village and nudges its policies. */
	public static List<PolicyReview.Change> reviewPolicies(ServerWorld world, WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now) {
		Society s = v.society;
		Governance g = s.governance;
		VillagerProfile leader = SocietyLife.profile(data, g.leader);
		if (leader == null || !leader.hasMind() || members.isEmpty()) {
			return List.of();
		}
		var stats = VillageReport.stats(world.getServer(), v, data, now, members);
		int beds = freeBeds(world, v);
		PolicyReview.Situation sit = new PolicyReview.Situation(v.economy == null ? 20 : v.economy.foodDays(),
				v.economy == null ? 2 : v.economy.treasury / members.size(), daysSinceRaid(s, now), beds < 0 ? 1 : beds,
				stat(stats, "Happiness"), g.legitimacy, leader.personality.get(akru.villagers.villager.personality.Axis.BOLDNESS),
				leader.personality.get(akru.villagers.villager.personality.Axis.WARMTH));
		List<PolicyReview.Change> changes = PolicyReview.review(g, sit);
		if (!changes.isEmpty()) {
			List<String> parts = new ArrayList<>();
			changes.forEach(c -> parts.add(PolicyReview.describe(c)));
			v.addChronicle(SocietyLife.date(now) + "  " + g.title() + " " + leader.displayName() + " " + String.join(", ", parts) + ".");
		}
		return changes;
	}

	/** Decide on, supply, work on and finish construction projects. */
	public static void projects(ServerWorld world, WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now) {
		if (v.economy == null) {
			return;
		}
		Society s = v.society;
		Governance g = s == null ? new Governance() : s.governance;
		String today = SocietyLife.date(now);
		long day = dayIndex(now);
		if (v.project == null) {
			if (day % 7 != v.id % 7) {
				return;
			}
			int beds = freeBeds(world, v);
			if (beds < 0) {
				return;
			}
			int stalls = (int) v.buildings.stream().filter(b -> b.kind == BuildingKind.MARKET_STALL).count();
			boolean tower = v.building(BuildingKind.WATCHTOWER) != null || open(s, Establishment.Kind.WATCHTOWER);
			boolean dock = v.building(BuildingKind.DOCK) != null || open(s, Establishment.Kind.DOCK);
			var choice = akru.villagers.village.build.Project.choose(members.size(), beds, v.economy.foodDays(), daysSinceRaid(s, now),
					g.policy(Governance.Policy.DEFENCE), tower, g.policy(Governance.Policy.TRADE), stalls, g.policy(Governance.Policy.BUILDING),
					shore(data, v), seaRoutes(data, v), dock, v.building(BuildingKind.PORT) != null);
			if (choice == null && members.size() >= 4 && v.building(BuildingKind.PLAZA) == null && v.economy.foodDays() >= 5) {
				choice = java.util.Map.entry(BuildingKind.PLAZA, "to give the village a heart");
			}
			if (choice == null) {
				// a farm, if the village is short of what one would give it
				akru.villagers.village.build.Farms.Plan farm = farmWanted(data, v, members.size());
				if (farm != null) {
					v.project = akru.villagers.village.build.Project.of(farm.kind(), farm.why(), today);
					v.project.crop = farm.crop();
					v.addChronicle(today + "  The village set out to build " + (farm.kind() == BuildingKind.ORCHARD ? "an " : "a ")
							+ farm.kind().displayName().toLowerCase() + ", " + farm.why() + ".");
					return;
				}
			}
			long gardens = v.buildings.stream().filter(b -> b.kind == BuildingKind.GARDEN).count();
			if (choice != null) {
				v.project = akru.villagers.village.build.Project.of(choice.getKey(), choice.getValue(), today);
				v.addChronicle(today + "  The village set out to build a " + choice.getKey().displayName().toLowerCase() + ", " + choice.getValue() + ".");
			} else if (members.size() >= 6 && g.policy(Governance.Policy.BUILDING) >= 30 && gardens < v.buildings.size() / 8
					&& v.economy.foodDays() >= 10 && day % 3 == 0) {
				v.project = akru.villagers.village.build.Project.of(BuildingKind.GARDEN, "for flowers among the houses", today);
				v.addChronicle(today + "  The village set out to plant a flower garden among the houses.");
			} else if (s != null && members.size() >= 3 && g.policy(Governance.Policy.BUILDING) >= 20 && v.economy.foodDays() >= 5) {
				// otherwise give one of the village's places a building of its own
				List<Establishment> waiting = akru.villagers.village.build.Places.unhoused(s.establishments, v.buildings, shore(data, v));
				if (!waiting.isEmpty()) {
					Establishment e = waiting.get(0);
					BuildingKind kind = akru.villagers.village.build.Places.kindFor(e.kind);
					v.project = akru.villagers.village.build.Project.of(kind, "to give " + e.name + " a home of its own", today);
					v.project.establishment = e.key;
					v.addChronicle(today + "  The village set out to build " + (kind == BuildingKind.WELL ? "a well" : "a " + kind.displayName().toLowerCase())
							+ " for " + e.name + ".");
				}
			}
			return;
		}
		akru.villagers.village.build.Project p = v.project;
		int builders = 0;
		for (VillagerProfile m : members) {
			LifeStage st = m.lifeStage(now).stage();
			builders += st.ordinal() >= LifeStage.YOUNG_ADULT.ordinal() && st != LifeStage.ELDER ? 1 : 0;
		}
		p.day(v.economy, builders, g.policy(Governance.Policy.BUILDING));
		if (!p.ready()) {
			return;
		}
		Building b = p.kind.waterside() ? build(world, data, v, p.kind, now)
				: build(world, data, v, p.kind, now, akru.villagers.village.build.SiteFinder.MIN_DISTANCE, akru.villagers.village.build.SiteFinder.MAX_DISTANCE
						+ 8 * p.failedSites, p.establishment, p.crop);
		if (b != null) {
			v.project = null;
			return;
		}
		p.failedSites++;
		if (p.failedSites >= akru.villagers.village.build.Project.MAX_FAILED_SITES) {
			p.refund(v.economy);
			v.project = null;
			v.addChronicle(today + "  The " + p.kind.displayName().toLowerCase() + " was given up: there was no free land for it.");
		}
	}

	/** Blocks a village can put back in a day, at most. */
	static final int MEND_PER_DAY = 80;
	/** Wood a mended block costs. */
	static final double MEND_WOOD = 0.2;

	/**
	 * Mends the village's most damaged building a little each day (broken by players, fallen in a
	 * sacking, burnt): a few blocks for each of its people, paid for in wood from the stores.
	 * Returns how many blocks were put back.
	 */
	public static int mend(ServerWorld world, Village v, int people, CalendarInstant now) {
		Building worst = null;
		int most = 0;
		for (Building b : v.buildings) {
			int m = akru.villagers.village.build.Builder.missing(world, b);
			if (m > most) {
				most = m;
				worst = b;
			}
		}
		if (worst == null || most < 3) {
			return 0;
		}
		int can = Math.min(MEND_PER_DAY, 12 + 6 * people);
		if (v.economy != null) {
			can = (int) Math.min(can, v.economy.stock(akru.villagers.village.economy.Good.WOOD) / MEND_WOOD);
		}
		int done = akru.villagers.village.build.Builder.repair(world, worst, style(v), v.heraldry, can);
		if (done > 0 && v.economy != null) {
			v.economy.add(akru.villagers.village.economy.Good.WOOD, -done * MEND_WOOD);
		}
		if (done > 0 && done >= most && most >= 10) {
			v.addChronicle(SocietyLife.date(now) + "  The villagers mended the " + (worst.name != null ? worst.name : worst.kind.displayName().toLowerCase()) + ".");
		}
		return done;
	}

	/** The farm the village is short of, if any. */
	@Nullable
	static akru.villagers.village.build.Farms.Plan farmWanted(WorldData data, Village v, int people) {
		java.util.Map<BuildingKind, Integer> have = new java.util.EnumMap<>(BuildingKind.class);
		List<String> crops = new ArrayList<>();
		for (Building b : v.buildings) {
			if (akru.villagers.village.build.Farms.farm(b.kind)) {
				have.merge(b.kind, 1, Integer::sum);
				if (b.crop != null) {
					crops.add(b.crop);
				}
			}
		}
		java.util.Map<akru.villagers.village.economy.Good, Double> days = new java.util.EnumMap<>(akru.villagers.village.economy.Good.class);
		for (akru.villagers.village.economy.Good g : akru.villagers.village.economy.Good.values()) {
			days.put(g, v.economy.daysOf(g));
		}
		return akru.villagers.village.build.Farms.wanted(people, have, crops, days, v.building(BuildingKind.TAVERN) != null,
				v.building(BuildingKind.LIBRARY) != null, shore(data, v));
	}

	/** The village is on the coast or a river, so it could have a dock. */
	static boolean shore(WorldData data, Village v) {
		if (v.environment != null && v.environment.samples > 0) {
			return v.environment.water == WaterAccess.COAST || v.environment.water == WaterAccess.RIVER;
		}
		akru.villagers.world.WorldState.Node n = data.world.nodes.get(v.id);
		return n != null && n.coastal;
	}

	/** Known routes from the village that go by sea. */
	static int seaRoutes(WorldData data, Village v) {
		int n = 0;
		for (akru.villagers.world.Edge e : data.world.edges) {
			if ((e.a == v.id || e.b == v.id) && e.known && "by sea".equals(e.route)) {
				n++;
			}
		}
		return n;
	}

	/** Builds one civic building for the village now, if there's free land. */
	@Nullable
	public static Building build(ServerWorld world, WorldData data, Village v, BuildingKind kind, CalendarInstant now) {
		return build(world, data, v, kind, now, akru.villagers.village.build.SiteFinder.MIN_DISTANCE, akru.villagers.village.build.SiteFinder.MAX_DISTANCE);
	}

	/** As {@link #build(ServerWorld, WorldData, Village, BuildingKind, CalendarInstant)}, searching only between these distances from the centre. */
	@Nullable
	public static Building build(ServerWorld world, WorldData data, Village v, BuildingKind kind, CalendarInstant now, int minDistance, int maxDistance) {
		return build(world, data, v, kind, now, minDistance, maxDistance, null);
	}

	/**
	 * As above, as the home of an establishment: the given one, else the first of its kind still
	 * without a building, else a new one founded with it.
	 */
	@Nullable
	public static Building build(ServerWorld world, WorldData data, Village v, BuildingKind kind, CalendarInstant now, int minDistance, int maxDistance,
			@Nullable String establishment) {
		return build(world, data, v, kind, now, minDistance, maxDistance, establishment, null);
	}

	/** As above; a crop farm sown with {@code crop} (see {@link akru.villagers.village.build.Farms#CROPS}). */
	@Nullable
	public static Building build(ServerWorld world, WorldData data, Village v, BuildingKind kind, CalendarInstant now, int minDistance, int maxDistance,
			@Nullable String establishment, @Nullable String crop) {
		String today = SocietyLife.date(now);
		if (v.heraldry == null) {
			v.heraldry = arms(v, world.getServer().getOverworld().getSeed());
		}
		String style = style(v);
		List<String> signs = List.of(v.name + "\nNotice board", "Right-click\nto read", "News\nand laws", "Market\nprices", "Wanted\ngoods", "Village\nledger");
		Society s = v.society;
		Establishment.Kind ek = akru.villagers.village.build.Places.placeFor(kind);
		Establishment home = null;
		if (s != null && ek != null) {
			for (Establishment e : s.establishments) {
				if (establishment != null ? e.key.equals(establishment) : e.open() && akru.villagers.village.build.Places.kindFor(e.kind) == kind
						&& akru.villagers.village.build.Places.unhoused(List.of(e), v.buildings, true).contains(e)) {
					home = e;
					break;
				}
			}
		}
		String name = home != null ? home.name : ek != null ? akru.villagers.village.build.Places.name(kind, v.name)
				: kind == BuildingKind.PLAZA ? v.name + " Square" : null;
		akru.villagers.village.build.Layout.Context ctx = layout(world, v);
		if (crop != null && akru.villagers.village.build.Farms.CROPS.contains(crop)) {
			ctx.variant = akru.villagers.village.build.Farms.CROPS.indexOf(crop);
		}
		int reachBefore = ctx.radius();
		Building b = Builder.build(world, ctx, kind, style, signs, v.heraldry, today, minDistance, maxDistance, name);
		if (b == null) {
			return null;
		}
		String quarter = quarter(v, b, reachBefore);
		v.buildings.add(b);
		if (quarter != null) {
			v.addChronicle(today + "  " + quarter);
		}
		String line = home != null ? "The villagers built " + (kind == BuildingKind.WELL ? "a well" : "a " + kind.displayName().toLowerCase())
				+ " for " + home.name + "." : switch (kind) {
			case NOTICE_BOARD -> "A notice board went up near the centre of " + v.name + ".";
			case STOREHOUSE -> "The villagers built a storehouse for the village stores.";
			case TOWN_HALL -> "A town hall was built" + (s != null ? " for the " + s.governance.title().toLowerCase() : "") + ".";
			case HOUSE -> "A new house was finished, with a bed for a newcomer.";
			case WATCHTOWER -> "A watchtower was raised to watch for monsters.";
			case MARKET_STALL -> "A market stall went up.";
			case DOCK -> "A dock was built out over the water, for the boats and the catch.";
			case PORT -> "A port was built: a wharf, a long pier, and a great cargo ship moored alongside it for the trade by sea.";
			case PLAZA -> "The villagers paved a square in the middle of " + v.name + ".";
			case GARDEN -> "A flower garden was planted among the houses.";
			case CROP_FARM -> "A new field was fenced and sown with " + akru.villagers.village.build.Farms.cropName(b.crop) + ".";
			case ORCHARD -> "An orchard of fruit trees and berry bushes was planted.";
			case BEE_FARM -> "Hives were set out among the flowers: the village keeps bees now.";
			case COW_FARM -> "A cow farm was fenced, and cows brought in.";
			case SHEEP_FARM -> "A sheep farm was fenced, and a flock brought in.";
			case POULTRY_FARM -> "A coop and run went up for the hens.";
			case FISH_FARM -> "A fish pond was dug and stocked.";
			default -> name + " opened its doors.";
		};
		v.addChronicle(today + "  " + line);
		if (s != null) {
			SocietyLife.event(s, today, HistoricalEvent.Kind.CONSTRUCTION, line, null);
			if (home != null) {
				b.establishment = home.key;
			} else if (ek != null && (kind == BuildingKind.MARKET_STALL ? s.establishments.stream().noneMatch(x -> x.open() && x.kind == ek) : true)) {
				Establishment est = new Establishment();
				est.key = kind.id() + "-" + v.id + (s.establishments.stream().anyMatch(x -> x.key.equals(kind.id() + "-" + v.id)) ? "-" + v.buildings.size() : "");
				est.name = name;
				est.kind = ek;
				est.description = akru.villagers.village.build.Places.description(kind);
				est.founded = today;
				est.founder = s.governance.leader;
				s.establishments.add(est);
				b.establishment = est.key;
			}
		}
		if (kind == BuildingKind.PORT) {
			akru.villagers.world.PortLife.moor(world, b); // boats tied up along the pier
		}
		if (kind.waterside()) {
			int routes = akru.villagers.world.WorldSim.harbour(data.world, v.id);
			if (routes > 0) {
				v.addChronicle(today + "  With the dock, " + routes + (routes == 1 ? " voyage" : " voyages") + " to other villages got easier.");
			}
		}
		if (kind == BuildingKind.STOREHOUSE && v.economy != null) {
			WorkLife.setOutStores(world, v); // the stores moved in
		}
		if (kind == BuildingKind.TAVERN) {
			WorkLife.toHand(world, b);
		}
		if (akru.villagers.village.build.Farms.farm(kind)) {
			FarmLife.stock(world, b); // the animals brought in
		}
		if (VillagersConfig.get().roads) {
			RoadLife.plan(world, data, v); // a lane to the new door, straight away
		}
		data.markDirty();
		return b;
	}

	/**
	 * A line for the chronicle when a building is the first of a new quarter: out past the rest, or
	 * the first of its district with none of its kind near.
	 */
	@Nullable
	static String quarter(Village v, Building b, int reachBefore) {
		if (v.buildings.size() < 4 || b.kind.waterside() || b.kind == BuildingKind.WATCHTOWER) {
			return null;
		}
		int[] c = b.centre();
		double dx = c[0] - v.center.getX();
		double dz = c[2] - v.center.getZ();
		boolean beyond = Math.hypot(dx, dz) > reachBefore + 4;
		akru.villagers.village.build.Layout.Zone z = akru.villagers.village.build.Layout.zone(b.kind);
		boolean alone = true;
		for (Building o : v.buildings) {
			int[] oc = o.centre();
			if (akru.villagers.village.build.Layout.zone(o.kind) == z && Math.hypot(oc[0] - c[0], oc[2] - c[2]) < 30) {
				alone = false;
				break;
			}
		}
		if (!beyond && !alone) {
			return null;
		}
		String side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
		String what = switch (z) {
			case HOMES -> "a new neighbourhood of houses";
			case CRAFT -> "a new quarter of workshops";
			case FARM -> "new farmsteads";
			case LEARNING -> "a new quarter of learning";
			case MARKET -> "a new market quarter";
			case SACRED -> "a new holy quarter";
			default -> "new building land";
		};
		return v.name + " grew out to the " + side + ", and " + what + " was begun there.";
	}

	/** What the village already has, for deciding where a new building goes. */
	public static akru.villagers.village.build.Layout.Context layout(ServerWorld world, Village v) {
		return new akru.villagers.village.build.Layout.Context(v.center.getX(), v.center.getZ(), v.buildings, anchors(world, v),
				world.getServer().getOverworld().getSeed() ^ (v.id * 0x9E3779B97F4A7C15L));
	}

	/** The village's own job sites, as signs of what goes on where: the farmers' composters, the butchers' smokers. */
	static List<akru.villagers.village.build.Layout.Anchor> anchors(ServerWorld world, Village v) {
		List<akru.villagers.village.build.Layout.Anchor> out = new ArrayList<>();
		world.getPointOfInterestStorage().getInSquare(t -> true, v.center, 48, net.minecraft.world.poi.PointOfInterestStorage.OccupationStatus.ANY)
				.forEach(poi -> {
					akru.villagers.village.build.Layout.Zone z = zoneOf(poi.getType());
					if (z != null) {
						out.add(new akru.villagers.village.build.Layout.Anchor(poi.getPos().getX(), poi.getPos().getZ(), z));
					}
				});
		return out;
	}

	@Nullable
	static akru.villagers.village.build.Layout.Zone zoneOf(net.minecraft.registry.entry.RegistryEntry<net.minecraft.world.poi.PointOfInterestType> t) {
		String id = t.getKey().map(k -> k.getValue().getPath()).orElse("");
		return switch (id) {
			case "farmer", "butcher", "shepherd" -> akru.villagers.village.build.Layout.Zone.FARM;
			case "armorer", "weaponsmith", "toolsmith", "mason", "leatherworker", "fletcher" -> akru.villagers.village.build.Layout.Zone.CRAFT;
			case "librarian" -> akru.villagers.village.build.Layout.Zone.LEARNING;
			case "cleric" -> akru.villagers.village.build.Layout.Zone.SACRED;
			case "cartographer", "meeting" -> akru.villagers.village.build.Layout.Zone.HEART;
			case "fisherman" -> akru.villagers.village.build.Layout.Zone.SHORE;
			case "home" -> akru.villagers.village.build.Layout.Zone.HOMES;
			default -> null;
		};
	}

	/** The building style of the village, from its structure and culture ("plains", "desert", ...). */
	public static String style(Village v) {
		List<String> types = new ArrayList<>();
		CultureRegistry.get(v.cultureId).villagerTypes().forEach(t -> types.add(t.toString()));
		types.add(v.cultureId.toString());
		return Heraldry.style(v.structureId, types);
	}

	/** The village whose building contains this block, and that building. */
	@Nullable
	public static Building buildingAt(WorldData data, String dim, BlockPos pos, @Nullable BuildingKind kind) {
		for (Village v : data.villages()) {
			if (!v.dimension.equals(dim)) {
				continue;
			}
			for (Building b : v.buildings) {
				if ((kind == null || b.kind == kind) && b.contains(pos.getX(), pos.getY(), pos.getZ())) {
					return b;
				}
			}
		}
		return null;
	}

	/** Right-clicking a notice board reads it; the town hall's lectern opens the village's records. */
	public static net.minecraft.util.ActionResult onUseBlock(net.minecraft.server.network.ServerPlayerEntity player, BlockPos pos) {
		WorldData data = WorldData.get(player.getServer());
		String dim = player.getServerWorld().getRegistryKey().getValue().toString();
		Building b = buildingAt(data, dim, pos, null);
		if (b == null) {
			return net.minecraft.util.ActionResult.PASS;
		}
		Village v = villageOf(data, b);
		if (v == null) {
			return net.minecraft.util.ActionResult.PASS;
		}
		var state = player.getServerWorld().getBlockState(pos);
		if (b.kind == BuildingKind.NOTICE_BOARD && !state.isAir()) {
			if (!player.isSneaking()) {
				// paper, a book or a book and quill in hand for the village's printing; emeralds or notes to change, in a realm
				String printed = akru.villagers.village.press.PressLife.use(data, v, player);
				if (printed != null) {
					player.sendMessage(net.minecraft.text.Text.literal(v.name + ": ").formatted(net.minecraft.util.Formatting.GOLD)
							.append(net.minecraft.text.Text.literal(printed).formatted(net.minecraft.util.Formatting.WHITE)), false);
					return net.minecraft.util.ActionResult.SUCCESS;
				}
			}
			if (player.isSneaking()) {
				// sneak with goods to hand them in; with an empty hand, to take a letter waiting to be carried
				var stack = player.getMainHandStack();
				String line = stack.isEmpty() ? akru.villagers.player.PlayerLife.takeLetter(data, v, player)
						: akru.villagers.player.PlayerLife.hand(data, v, player, stack);
				if (line != null) {
					player.sendMessage(net.minecraft.text.Text.literal(v.name + ": ").formatted(net.minecraft.util.Formatting.GOLD)
							.append(net.minecraft.text.Text.literal(line).formatted(net.minecraft.util.Formatting.WHITE)), false);
					return net.minecraft.util.ActionResult.SUCCESS;
				}
			}
			akru.villagers.net.VillagersNetworking.openView(player, akru.villagers.net.ViewKind.NOTICE_BOARD, String.valueOf(v.id));
			return net.minecraft.util.ActionResult.SUCCESS;
		}
		if (b.kind == BuildingKind.TOWN_HALL && state.isOf(net.minecraft.block.Blocks.LECTERN)
				&& !state.get(net.minecraft.block.LecternBlock.HAS_BOOK)) {
			akru.villagers.net.VillagersNetworking.openView(player, akru.villagers.net.ViewKind.VILLAGE, String.valueOf(v.id));
			return net.minecraft.util.ActionResult.SUCCESS;
		}
		return net.minecraft.util.ActionResult.PASS;
	}

	@Nullable
	public static Village villageOf(WorldData data, Building b) {
		for (Village v : data.villages()) {
			if (v.buildings.contains(b)) {
				return v;
			}
		}
		return null;
	}
}
