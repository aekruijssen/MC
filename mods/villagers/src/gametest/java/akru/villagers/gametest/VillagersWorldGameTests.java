package akru.villagers.gametest;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
import akru.villagers.net.Views;
import akru.villagers.net.WorldViews;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.VillageOrigin;
import akru.villagers.village.society.HistoricalEvent;
import akru.villagers.village.society.Society;
import akru.villagers.state.ScenarioExporter;
import akru.villagers.villager.VillagerMind;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.world.Conflict;
import akru.villagers.world.Edge;
import akru.villagers.world.Relation;
import akru.villagers.world.WorldSection;
import akru.villagers.world.News;
import akru.villagers.world.TerrainProbe;
import akru.villagers.world.TravelCost;
import akru.villagers.world.WorldLife;
import akru.villagers.world.WorldState;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.passive.TraderLlamaEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** In-game tests for the world layer: the map, the land between villages, news, travellers and the screens. */
public class VillagersWorldGameTests implements FabricGameTest {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	/** World-test villages sit this far north of their plots, clear of every other test's plot. */
	private static final int AWAY = -6000;

	/** An empty village (with a society) at an offset from the test plot (well away from all plots). */
	private static Village village(TestContext ctx, String name, int dx, int dz) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = data.newVillage();
		v.name = name + " " + v.id;
		v.cultureId = CultureRegistry.FALLBACK;
		v.dimension = ctx.getWorld().getRegistryKey().getValue().toString();
		v.center = ctx.getAbsolutePos(new BlockPos(4, 2, 4)).add(dx, 0, dz + AWAY);
		v.origin = VillageOrigin.PLAYER_BUILT;
		v.recordedOn = data.calendar.now();
		v.society = new Society();
		return v;
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_map")
	public void villagesGoOnTheMapWithWaysBetweenThem(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village a = village(ctx, "Mapford", 0, 0);
		Village b = village(ctx, "Mapwick", 250, 0);
		check(WorldLife.addVillage(server, data, a) && WorldLife.addVillage(server, data, b), "both villages go on the map");
		WorldState.Node n = data.world.nodes.get(a.id);
		check(n != null && n.x == a.center.getX() && n.z == a.center.getZ(), "the node is where the village is");
		Edge e = data.world.edge(a.id, b.id);
		check(e != null, "there's a way between them");
		check(Math.abs(e.distance - 250) < 1, "250 blocks apart: " + e.distance);
		check(e.passable && e.cost > 0 && e.route != null, "a passable way with a cost: " + e.cost + " " + e.route);
		check(e.known && "neighbours".equals(e.how), "neighbours know each other from the start");

		var view = Views.village(server, a).build().toString();
		check(view.contains("Relations") && view.contains(b.name), "the Relations tab lists the neighbour");
		var world = WorldViews.world(server).build().toString();
		check(world.contains("Regions") && world.contains("Routes") && world.contains(a.name), "the world screen shows the map");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_terrain")
	public void theLandIsReadFromTheGenerator(TestContext ctx) {
		BlockPos p = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		long t0 = System.nanoTime();
		TravelCost.Step s = TerrainProbe.sample(ctx.getWorld(), p.getX() + 5000, p.getZ() + 5000);
		check(s.terrain() != null, "far-off land can be read without loading it");
		check(s.height() >= ctx.getWorld().getBottomY() && s.height() <= ctx.getWorld().getTopY(), "a sensible height: " + s.height());
		check(!ctx.getWorld().isChunkLoaded((p.getX() + 5000) >> 4, (p.getZ() + 5000) >> 4), "and the chunk wasn't loaded");
		TerrainProbe.coastal(ctx.getWorld(), p.getX(), p.getZ());
		check((System.nanoTime() - t0) / 1_000_000 < 2000, "quickly");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_news")
	public void newsOfAVillageReachesItsNeighbours(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village a = village(ctx, "Newsby", 0, 0);
		Village b = village(ctx, "Heardwell", 200, 50);
		WorldLife.addVillage(server, data, a);
		WorldLife.addVillage(server, data, b);
		long day = VillageLife.dayIndex(data.calendar.now());
		a.society.events.add(new HistoricalEvent(Views.date(data.calendar.now()), HistoricalEvent.Kind.FIRE, "A fire burned the Newsby mill."));
		a.society.events.add(new HistoricalEvent(Views.date(data.calendar.now()), HistoricalEvent.Kind.LAW, "A dull law was passed."));
		WorldLife.news(data, day);
		check(data.world.news.stream().anyMatch(n -> n.text.contains("Newsby mill")), "the fire is news");
		check(data.world.news.stream().noneMatch(n -> n.text.contains("dull law")), "a dull law isn't");
		News.spread(data.world, WorldLife.sites(data), day + 5, "later");
		check(b.chronicle.stream().anyMatch(l -> l.contains("News from " + a.name) && l.contains("Newsby mill")), "the neighbour hears of it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_travel")
	public void travellersCarryWordBetweenVillages(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village a = village(ctx, "Farstart", 0, 0);
		Village b = village(ctx, "Farend", 1200, 300);
		WorldLife.addVillage(server, data, a);
		WorldLife.addVillage(server, data, b);
		Edge e = data.world.edge(a.id, b.id);
		check(e != null && !e.known, "too far apart to know each other");
		UUID player = UUID.randomUUID();
		check(WorldLife.visit(data, player, a, 100) == null, "a first visit tells nobody anything");
		check(WorldLife.visit(data, player, b, 100 + WorldLife.TRAVEL_DAYS + 1) == null, "too long a journey and the trail goes cold");
		check(WorldLife.visit(data, player, a, 112) == b, "a quick journey brings word");
		check(e.known && "a traveller".equals(e.how), "now they know of each other");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_save")
	public void theWorldMapIsSavedWithTheWorld(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village a = village(ctx, "Savewick", 0, 0);
		WorldLife.addVillage(server, data, a);
		data.world.addChronicle("test  Something worth remembering.");
		NbtCompound nbt = data.writeNbt(new NbtCompound());
		WorldData back = WorldData.fromNbt(nbt);
		check(back.world.nodes.containsKey(a.id), "the node comes back");
		check(back.world.edges.size() == data.world.edges.size(), "and the ways");
		check(back.world.chronicle.contains("test  Something worth remembering."), "and the world's history");
		ctx.complete();
	}

	/** A village right on the test plot (for things that happen in loaded land). Forgotten again at the end of the test. */
	private static Village villageHere(TestContext ctx, String name) {
		Village v = village(ctx, name, 0, -AWAY);
		return v;
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_raiders", tickLimit = 100)
	public void aRaidingPartyComesForTheVillage(TestContext ctx) {
		onTickingLand(ctx, () -> raidingParty(ctx));
	}

	private void raidingParty(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village target = villageHere(ctx, "Raidham");
		Village from = village(ctx, "Grimhold", 600, 0);
		var raiders = WorldLife.spawnRaiders(ctx.getWorld(), target, from, 3, true);
		try {
			check(raiders.size() == 4, "three raiders and a beast: " + raiders.size());
			check(raiders.stream().filter(m -> m instanceof PillagerEntity).count() == 3, "pillagers");
			check(raiders.get(0).getCustomName().getString().equals("Raider from " + from.name), "named for where they come from");
			check(raiders.stream().allMatch(m -> m.getCommandTags().contains(WorldLife.TAG)), "tagged as the mod's");
			check(raiders.stream().allMatch(m -> m.squaredDistanceTo(target.center.getX(), m.getY(), target.center.getZ()) <= 40 * 40),
					"they turn up at the edge of the village");
		} finally {
			raiders.forEach(Entity::discard);
			data.removeVillage(target.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_caravan", tickLimit = 100)
	public void aCaravanWalksIn(TestContext ctx) {
		onTickingLand(ctx, () -> caravanWalksIn(ctx));
	}

	private void caravanWalksIn(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village to = villageHere(ctx, "Marketby");
		Village from = village(ctx, "Farmarket", 0, 600);
		var trader = WorldLife.spawnCaravan(ctx.getWorld(), to, from);
		List<Entity> spawned = new ArrayList<>();
		try {
			check(trader != null, "a caravan comes");
			spawned.add(trader);
			check(trader.getCustomName().getString().equals("Caravan from " + from.name), "named for where it comes from");
			var llamas = ctx.getWorld().getEntitiesByClass(TraderLlamaEntity.class, trader.getBoundingBox().expand(6), l -> l.getCommandTags().contains(WorldLife.TAG));
			spawned.addAll(llamas);
			check(llamas.size() == 2 && llamas.stream().allMatch(l -> l.getHoldingEntity() == trader), "with two pack llamas on leads: "
					+ llamas.size() + " " + llamas.stream().map(l -> String.valueOf(l.getHoldingEntity())).toList() + " any nearby: "
					+ ctx.getWorld().getEntitiesByClass(TraderLlamaEntity.class, trader.getBoundingBox().expand(64), l -> true).stream()
							.map(l -> l.getBlockPos().toShortString() + l.getCommandTags()).toList() + " trader at " + trader.getBlockPos().toShortString()
					+ " removed " + trader.isRemoved());
		} finally {
			spawned.forEach(Entity::discard);
			data.removeVillage(to.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_casualties")
	public void totalWarKillsOnlyThoseAway(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village v = villageHere(ctx, "Grievesby");
		List<VillagerProfile> people = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(1 + i * 2, 2, 2));
			VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
			Village old = data.village(p.villageId);
			if (old != null) {
				old.members.remove(p.profileId);
			}
			p.villageId = v.id;
			p.birth = data.calendar.now().minusSeasons(40);
			if (!p.hasMind()) {
				VillagerMind.initialize(p, CultureRegistry.get(v.cultureId), List.of(), new Random(i), 1, data.calendar.now());
			}
			v.members.add(p.profileId);
			people.add(p);
			if (i > 0) {
				e.discard(); // away from the village (not loaded)
			}
		}
		int killed = WorldLife.casualties(server, data, v, 5, p -> p.displayName() + " fell in the war");
		check(killed == 2, "only the two who were away: " + killed);
		check(people.get(0).isAlive(), "the one here fights it out in the flesh");
		check(!people.get(1).isAlive() && people.get(1).deathCause.endsWith("fell in the war"), "the dead are recorded");
		check(!v.members.contains(people.get(1).profileId), "and leave the village");
		data.removeVillage(v.id);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_state")
	public void stateFilesCarryTheWorld(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village a = village(ctx, "Statewick", 0, 0);
		Village b = village(ctx, "Stateholm", 300, 0);
		WorldLife.addVillage(server, data, a);
		WorldLife.addVillage(server, data, b);
		Relation r = data.world.relationOrNew(a.id, b.id, "1Sp1");
		r.overlord = a.id;
		r.remember("1Sp2", "Statewick took Stateholm under its wing", -0.2f);
		var s = ScenarioExporter.export(data, "world-test", null);
		WorldSection section = WorldSection.fromJson(s.world);
		var rel = section.relations.stream().filter(x -> x.a.equals("village-" + a.id) && x.b.equals("village-" + b.id)).findFirst().orElse(null);
		check(rel != null, "the relation is exported");
		check(("village-" + a.id).equals(rel.overlord), "with its overlord");
		check(rel.memories.stream().anyMatch(m -> m.text.contains("under its wing")), "and memories");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_past")
	public void generatingHistoryInventsTheWorldsPast(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village a = village(ctx, "Oldwick", 0, 0);
		Village b = village(ctx, "Oldholm", 250, 0);
		long lastDay = data.world.lastDay;
		var lines = WorldLife.inventPast(server, data, List.of(a, b), 20, true, 42);
		check(lines.get(0).startsWith("Invented 20 years"), lines.toString());
		Relation r = data.world.relation(a.id, b.id);
		check(r != null && r.since != null && !r.since.isEmpty(), "neighbours have dealings from the past");
		check(data.world.lastDay == lastDay, "today's world day is untouched");
		var again = WorldLife.inventPast(server, data, List.of(a, b), 20, false, 42);
		check(again.get(0).contains("already have dealings"), "not twice without replace");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_conflict_setting")
	public void theConflictSettingIsRead(TestContext ctx) {
		check(WorldLife.intensity() == Conflict.Intensity.parse(akru.villagers.core.VillagersConfig.get().conflict), "from the config");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_reconcile")
	public void theDeadDontWalkWhenTheirLandLoads(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(3, 2, 3));
		VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
		// killed in a raid while (as far as the world knew) their land was unloaded
		VillagerTracker.recordDeath(data, p, p.displayName() + " was killed in a raid", e.getBlockPos());
		VillagerTracker.process(ctx.getWorld(), e, data);
		check(e.isRemoved(), "the body catches up with the record");
		check(!p.isAlive(), "and they stay dead");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_test_state")
	public void aTestStateMakesTwoVillagesAtWar(TestContext ctx) throws Exception {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		BlockPos anchor = ctx.getAbsolutePos(new BlockPos(4, 2, 4)).add(3000, 0, AWAY);
		var s = akru.villagers.state.ScenarioIO.read("border-war");
		var result = akru.villagers.state.ScenarioApplier.apply(ctx.getWorld(), s, anchor, false);
		check(result.villages() == 2, "both villages: " + result.notes());
		Village ashmoor = data.villages().stream().filter(v -> v.name.equals("Ashmoor") && v.center.isWithinDistance(anchor, 64)).findFirst().orElse(null);
		Village grimhold = data.villages().stream().filter(v -> v.name.equals("Grimhold") && v.center.isWithinDistance(anchor.add(320, 0, 0), 64)).findFirst().orElse(null);
		check(ashmoor != null && grimhold != null, "made where the state says");
		check(ctx.getWorld().getBlockState(ashmoor.center).isOf(net.minecraft.block.Blocks.BELL), "with a bell");
		Relation r = data.world.relation(ashmoor.id, grimhold.id);
		check(r != null && r.status == Relation.Status.WAR && r.war.attacker == grimhold.id, "at war, Grimhold the attacker");
		check(r.war.cause.equals("a stolen herd") && r.raids == 3, "with its history");
		check(data.world.chronicle.stream().anyMatch(l -> l.contains("Grimhold made war on Ashmoor")), "and the world remembers it");
		// loading again binds to the same villages instead of making more
		akru.villagers.state.ScenarioApplier.apply(ctx.getWorld(), s, anchor, false);
		check(data.villages().stream().filter(v -> v.name.equals("Ashmoor") && v.center.isWithinDistance(anchor, 64)).count() == 1, "no second Ashmoor");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_harbour", tickLimit = 200)
	public void theHarbourStateFinishesItsDock(TestContext ctx) throws Exception {
		var server = ctx.getWorld().getServer();
		var world = ctx.getWorld();
		WorldData data = WorldData.get(server);
		BlockPos anchor = ctx.getAbsolutePos(new BlockPos(4, 2, 4)).add(-3000, 0, AWAY);
		// a grassy bank where Saltmere goes, and a pond from 9 blocks north of it
		for (int x = -12; x <= 12; x++) {
			for (int z = -24; z <= 12; z++) {
				boolean land = z >= -8;
				BlockPos c = anchor.add(x, 0, z);
				world.setBlockState(c.down(4), net.minecraft.block.Blocks.DIRT.getDefaultState());
				world.setBlockState(c.down(3), land ? net.minecraft.block.Blocks.DIRT.getDefaultState() : net.minecraft.block.Blocks.WATER.getDefaultState());
				world.setBlockState(c.down(2), land ? net.minecraft.block.Blocks.DIRT.getDefaultState() : net.minecraft.block.Blocks.WATER.getDefaultState());
				world.setBlockState(c.down(1), land ? net.minecraft.block.Blocks.GRASS_BLOCK.getDefaultState() : net.minecraft.block.Blocks.AIR.getDefaultState());
				for (int y = 0; y < 16; y++) {
					world.setBlockState(c.up(y), net.minecraft.block.Blocks.AIR.getDefaultState());
				}
			}
		}
		data.villages().stream().filter(v -> v.center.isWithinDistance(anchor, 700)).map(v -> v.id).toList().forEach(data::removeVillage);
		var s = akru.villagers.state.ScenarioIO.read("harbour");
		var result = akru.villagers.state.ScenarioApplier.apply(world, s, anchor, true); // with its people, who do the work
		check(result.villages() == 2, "both villages: " + result.notes());
		Village salt = data.villages().stream().filter(v -> v.name.equals("Saltmere") && v.center.isWithinDistance(anchor, 64)).findFirst().orElse(null);
		check(salt != null && salt.project != null && salt.project.kind == akru.villagers.village.build.BuildingKind.DOCK, "Saltmere is building a dock");
		try {
			for (int day = 0; day < 6 && salt.project != null; day++) {
				VillageLife.projects(world, data, salt, akru.villagers.village.SocietyLife.living(data, salt), data.calendar.now());
			}
			var dock = salt.building(akru.villagers.village.build.BuildingKind.DOCK);
			check(dock != null, "the dock was finished: " + salt.chronicle + " work " + (salt.project == null ? "-" : salt.project.work + "/" + salt.project.needs + "/" + salt.project.emeralds)
					+ " living " + akru.villagers.village.SocietyLife.living(data, salt).size());
			check(dock.z + dock.depth - akru.villagers.village.build.BuildingKind.DOCK_LAND_ROWS == anchor.getZ() - 8, "its shore end on the bank: " + dock.z);
			check(world.getBlockState(new BlockPos(dock.x + 1, dock.y - 1, dock.z)).isOf(net.minecraft.block.Blocks.WATER), "and its far end over the water");
			WorldState.Node node = data.world.nodes.get(salt.id);
			check(node == null || node.harbour, "the map knows Saltmere has a harbour");
			check(data.world.relation(salt.id, data.villages().stream().filter(v -> v.name.equals("Gullwick")).findFirst().orElseThrow().id)
					.has(Relation.Treaty.TRADE), "and trades with Gullwick");
		} finally {
			world.getEntitiesByClass(VillagerEntity.class, new net.minecraft.util.math.Box(anchor).expand(700, 64, 64), e -> true).forEach(Entity::discard);
			data.villages().stream().filter(v -> v.center.isWithinDistance(anchor, 700)).map(v -> v.id).toList().forEach(data::removeVillage);
		}
		ctx.complete();
	}

	/**
	 * Raiders and caravans come in on ticking ground: keeps the land around the plot (out 64 blocks
	 * east and south, the ways in) loaded and ticking, wherever the test's plot happens to be, then runs the test.
	 */
	private static void onTickingLand(TestContext ctx, Runnable test) {
		BlockPos centre = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		List<long[]> forced = new ArrayList<>();
		for (int cx = (centre.getX() >> 4) - 1; cx <= ((centre.getX() + 64) >> 4) + 1; cx++) {
			for (int cz = (centre.getZ() >> 4) - 1; cz <= ((centre.getZ() + 64) >> 4) + 1; cz++) {
				if (ctx.getWorld().setChunkForced(cx, cz, true)) {
					forced.add(new long[]{cx, cz});
				}
			}
		}
		ctx.waitAndRun(20, () -> {
			try {
				test.run();
			} finally {
				forced.forEach(c -> ctx.getWorld().setChunkForced((int) c[0], (int) c[1], false));
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_debug", tickLimit = 100)
	public void opsCanForceARaidAndACaravan(TestContext ctx) {
		onTickingLand(ctx, () -> raidAndCaravan(ctx));
	}

	private void raidAndCaravan(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village here = villageHere(ctx, "Testmoor");
		Village other = village(ctx, "Raidwick", 500, 0);
		List<Entity> before = new ArrayList<>(ctx.getWorld().getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class,
				new net.minecraft.util.math.Box(here.center).expand(48), m -> m.getCommandTags().contains(WorldLife.TAG)));
		try {
			String raid = WorldLife.debug(server, data, here, other, WorldLife.Debug.RAID);
			check(raid.startsWith(other.name + " raided " + here.name), raid);
			check(here.society.events.stream().anyMatch(e -> e.kind == HistoricalEvent.Kind.RAID), "the village counts it as an attack");
			String caravan = WorldLife.debug(server, data, here, other, WorldLife.Debug.CARAVAN);
			BlockPos way = WorldLife.approach(ctx.getWorld(), here, other, 56);
			check(caravan.startsWith("A caravan from"), caravan + " (the way in: " + way + " on "
					+ (way == null ? "nothing" : ctx.getWorld().getBlockState(way.down())) + ")");
			String war = WorldLife.debug(server, data, here, other, WorldLife.Debug.WAR);
			check(data.world.relation(here.id, other.id).status == Relation.Status.WAR, war);
			WorldLife.debug(server, data, here, other, WorldLife.Debug.PEACE);
			check(!data.world.relation(here.id, other.id).fighting(), "and peace");
		} finally {
			ctx.getWorld().getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, new net.minecraft.util.math.Box(here.center).expand(48),
					m -> m.getCommandTags().contains(WorldLife.TAG) && !before.contains(m)).forEach(Entity::discard);
			data.removeVillage(here.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_screens")
	public void realmsCulturesAndFaithsHaveScreensOfTheirOwn(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		Village capital = villageHere(ctx, "Crownby");
		Village member = village(ctx, "Fealtyford", 400, 0);
		akru.villagers.world.Kingdom k = new akru.villagers.world.Kingdom();
		k.id = 9000 + capital.id;
		k.name = "Kingdom of " + capital.name;
		k.capital = capital.id;
		k.members = new ArrayList<>(List.of(capital.id, member.id));
		k.ruler = "Ada Fenn";
		k.rulerTitle = "Monarch";
		k.founded = "10Sp1";
		k.coin = "Crownby crowns";
		data.world.kingdoms.add(k);
		try {
			String realm = akru.villagers.net.RealmViews.kingdom(server, k.id).build().toString();
			check(realm.contains("Monarch") && realm.contains("Ada Fenn"), "the realm's ruler");
			check(realm.contains(member.name) && realm.contains("Members"), "and its members");
			String world = akru.villagers.net.WorldViews.world(server).build().toString();
			check(world.contains("Realms") && world.contains(k.name) && world.contains("KINGDOM"), "the world screen lists it, linked");
			String culture = akru.villagers.net.RealmViews.culture(server, capital.cultureId.toString()).build().toString();
			check(culture.contains(capital.name), "a culture's screen lists its villages");
			check(akru.villagers.net.RealmViews.kingdom(server, -5) == null, "no such realm, no screen");
		} finally {
			data.world.kingdoms.remove(k);
			data.removeVillage(capital.id);
			data.removeVillage(member.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_world_realm_state")
	public void theRealmStateMakesARealmWithAHostileNeighbour(TestContext ctx) throws Exception {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		BlockPos anchor = ctx.getAbsolutePos(new BlockPos(4, 2, 4)).add(6000, 0, AWAY);
		var s = akru.villagers.state.ScenarioIO.read("realm");
		var result = akru.villagers.state.ScenarioApplier.apply(ctx.getWorld(), s, anchor, false);
		check(result.villages() == 4, "four villages: " + result.notes());
		java.util.function.Function<String, Village> named = n -> data.villages().stream()
				.filter(v -> v.name.equals(n) && v.center.isWithinDistance(anchor, 400)).findFirst().orElse(null);
		Village high = named.apply("Highwold"), fern = named.apply("Fernby"), ash = named.apply("Ashcombe"), red = named.apply("Redmarsh");
		check(high != null && fern != null && ash != null && red != null, "made where the state says");
		check(Integer.valueOf(high.id).equals(data.world.relation(fern.id, high.id).overlord)
				&& Integer.valueOf(high.id).equals(data.world.relation(ash.id, high.id).overlord), "Highwold's vassals");
		check(data.world.relation(red.id, high.id).opinion < -30, "Redmarsh hostile");
		// the turn of the season: the realm is proclaimed
		for (Village v : List.of(high, fern, ash, red)) {
			if (!data.world.nodes.containsKey(v.id)) {
				akru.villagers.world.WorldLife.addVillage(server, data, v);
			}
		}
		var sites = akru.villagers.world.WorldLife.sites(data);
		check(sites.containsKey(high.id) && sites.containsKey(fern.id), "on the world's map");
		akru.villagers.world.Kingdoms.season(data.world, sites, "10Sp1", new java.util.Random(1));
		var k = akru.villagers.world.Kingdoms.of(data.world, high.id);
		check(k != null, "a realm proclaimed: " + akru.villagers.world.Kingdoms.members(data.world, high.id));
		check(k.capital == high.id && k.has(fern.id) && k.has(ash.id) && !k.has(red.id), "a realm of three, Redmarsh outside it: " + k.members);
		ctx.complete();
	}
}
