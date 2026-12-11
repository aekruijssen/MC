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
import akru.villagers.world.Edge;
import akru.villagers.world.News;
import akru.villagers.world.TerrainProbe;
import akru.villagers.world.TravelCost;
import akru.villagers.world.WorldLife;
import akru.villagers.world.WorldState;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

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
}
