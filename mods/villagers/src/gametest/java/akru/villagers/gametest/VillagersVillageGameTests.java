package akru.villagers.gametest;

import akru.villagers.content.CultureRegistry;
import akru.villagers.core.WorldData;
import akru.villagers.net.EconomyViews;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.VillageOrigin;
import akru.villagers.village.build.Builder;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.economy.Good;
import akru.villagers.village.environment.EnvironmentSampler;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.villager.ProfileStatus;
import akru.villagers.villager.VillagerHooks;
import akru.villagers.villager.VillagerMind;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.villager.personality.Axis;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.TradeOffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** In-game tests for the village as a working place: land, stores, trade, buildings, arms and migration. */
public class VillagersVillageGameTests implements FabricGameTest {

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}

	/** A player-built village of {@code n} grown villagers with minds, with the given professions in turn. */
	private static Village village(TestContext ctx, int n, List<VillagerProfile> out, String... professions) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = data.newVillage();
		v.name = "Workholm " + v.id;
		v.cultureId = CultureRegistry.FALLBACK;
		v.dimension = ctx.getWorld().getRegistryKey().getValue().toString();
		v.center = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		v.origin = VillageOrigin.PLAYER_BUILT;
		v.recordedOn = data.calendar.now();
		for (int i = 0; i < n; i++) {
			VillagerEntity e = ctx.spawnEntity(EntityType.VILLAGER, new BlockPos(1 + i % 6, 2, 1 + i / 6));
			VillagerProfile p = VillagerTracker.process(ctx.getWorld(), e, data);
			Village old = data.village(p.villageId);
			if (old != null) {
				old.members.remove(p.profileId);
			}
			p.villageId = v.id;
			p.birth = data.calendar.now().minusSeasons(10 + i);
			if (!p.hasMind()) {
				VillagerMind.initialize(p, CultureRegistry.get(v.cultureId), List.of(), new Random(i), 1, data.calendar.now());
			}
			if (professions.length > 0) {
				p.profession = professions[i % professions.length];
			}
			v.members.add(p.profileId);
			out.add(p);
		}
		return v;
	}

	/** Natural ground across the whole test plot, with air above. */
	private static void plot(TestContext ctx) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				ctx.setBlockState(new BlockPos(x, 0, z), Blocks.DIRT);
				ctx.setBlockState(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
				for (int y = 2; y < 8; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
				}
			}
		}
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_stores")
	public void theStoresFeedTheVillage(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 4, people, "minecraft:farmer", "minecraft:none");
		SocietyLife.found(data, v);
		VillageLife.ensure(ctx.getWorld().getServer(), data, v);
		check(v.economy != null && v.economy.food() > 0, "new villages start with some stores");
		check(v.heraldry != null && !v.heraldry.blazon.isBlank(), "and their arms");
		v.economy.lastDay = -1;
		double grainBefore = v.economy.stock(Good.GRAIN);
		var r = VillageLife.economy(data, v, people, data.calendar.now());
		check(r != null && r.fed() > 0.99, "a fed village: " + (r == null ? "no day" : r.fed()));
		check(v.economy.season.days == 1 && v.economy.today.produced.containsKey(Good.GRAIN), "the farmers worked");
		check(v.economy.stock(Good.GRAIN) != grainBefore, "the stores changed");
		check(VillageLife.economy(data, v, people, data.calendar.now()) == null, "a day is only counted once");
		VillagerProfile p = people.get(0);
		check(p.storesMeals >= 3.9f, "everyone has a day's meals waiting: " + p.storesMeals);
		String meal = VillageLife.mealFromStores(v, p, new Random(1));
		check(meal != null && p.storesMeals < 3.9f, "a hungry villager eats from the stores");
		p.storesMeals = 0;
		check(VillageLife.mealFromStores(v, p, new Random(1)) == null, "but not more than their share");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_trade")
	public void tradesFillTheStoresAndFollowSupply(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people, "minecraft:farmer");
		SocietyLife.found(data, v);
		VillageLife.ensure(ctx.getWorld().getServer(), data, v);
		VillagerProfile p = people.get(0);
		VillagerEntity villager = (VillagerEntity) ctx.getWorld().getEntity(p.entityUuid);
		var player = ctx.createMockSurvivalPlayer();
		double grain = v.economy.stock(Good.GRAIN);
		double treasury = v.economy.treasury;
		TradeOffer buyWheat = new TradeOffer(new ItemStack(Items.WHEAT, 20), new ItemStack(Items.EMERALD, 1), 12, 2, 0.05f);
		VillagerHooks.onTrade(villager, player, buyWheat);
		check(Math.abs(v.economy.stock(Good.GRAIN) - grain - 20) < 1e-6, "the wheat went into the stores");
		check(Math.abs(treasury - v.economy.treasury - 1) < 1e-6, "paid for from the treasury");

		// grain is scarce: the village asks for less wheat per emerald
		v.economy.prices.put(Good.GRAIN, 3.0);
		villager.getOffers().clear();
		villager.getOffers().add(buyWheat);
		buyWheat.clearSpecialPrice();
		VillagerHooks.adjustPrices(villager, player);
		check(buyWheat.getSpecialPrice() < 0, "pays more for scarce grain: " + buyWheat.getSpecialPrice());
		// grain is plentiful: it asks for more
		v.economy.prices.put(Good.GRAIN, 0.4);
		buyWheat.clearSpecialPrice();
		VillagerHooks.adjustPrices(villager, player);
		check(buyWheat.getSpecialPrice() > 0 || p.mood.ordinal() > 3, "pays less for a glut: " + buyWheat.getSpecialPrice());
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_board")
	public void aNoticeBoardGoesUp(TestContext ctx) {
		plot(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people);
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.NOTICE_BOARD, data.calendar.now(), 0, 1);
		check(b != null, "there was room for a notice board");
		check(v.building(BuildingKind.NOTICE_BOARD) == b, "and the village knows it");
		int signs = 0;
		for (int x = b.x - 1; x <= b.x + b.width; x++) {
			for (int z = b.z - 1; z <= b.z + b.depth; z++) {
				for (int y = b.y; y < b.y + b.height; y++) {
					if (ctx.getWorld().getBlockEntity(new BlockPos(x, y, z)) instanceof SignBlockEntity sign) {
						signs++;
						check(sign.isWaxed(), "signs are waxed so they can't be edited");
					}
				}
			}
		}
		check(signs == 6, "six notices: " + signs);
		String dim = ctx.getWorld().getRegistryKey().getValue().toString();
		// (the test world keeps its data between runs, so an older test's board may stand on the same spot)
		Building found = VillageLife.buildingAt(data, dim, new BlockPos(b.x + 1, b.y + 1, b.z), BuildingKind.NOTICE_BOARD);
		check(found != null && found.contains(b.x + 1, b.y + 1, b.z), "the board is found by its blocks");
		check(v.chronicle.stream().anyMatch(l -> l.contains("notice board")), "the chronicle notes it");
		var view = EconomyViews.noticeBoard(ctx.getWorld().getServer(), v).build();
		check(view.getList("tabs", 10).size() >= 4, "the board has notices, market, laws and the ledger");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_store")
	public void aStorehouseGoesUpAndKeepsFood(TestContext ctx) {
		plot(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people);
		SocietyLife.found(data, v);
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.STOREHOUSE, data.calendar.now(), 0, 1);
		check(b != null, "there was room for a storehouse");
		boolean barrel = false;
		for (int x = b.x; x < b.x + b.width; x++) {
			for (int z = b.z; z < b.z + b.depth; z++) {
				barrel |= ctx.getWorld().getBlockState(new BlockPos(x, b.y + 1, z)).isOf(Blocks.BARREL);
			}
		}
		check(barrel, "barrels inside");
		check(v.society.establishments.stream().anyMatch(e -> e.open() && e.kind == Establishment.Kind.GRANARY), "it counts as the granary");
		check(VillageLife.build(ctx.getWorld(), data, v, BuildingKind.STOREHOUSE, data.calendar.now(), 0, 1) == null, "never built over itself");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_house")
	public void aNewHouseHasABed(TestContext ctx) {
		plot(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		SocietyLife.found(data, v);
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.HOUSE, data.calendar.now(), 0, 1);
		check(b != null, "there was room for a house");
		int beds = 0;
		for (int x = b.x; x < b.x + b.width; x++) {
			for (int z = b.z; z < b.z + b.depth; z++) {
				if (ctx.getWorld().getBlockState(new BlockPos(x, b.y + 1, z)).getBlock() instanceof net.minecraft.block.BedBlock) {
					beds++;
				}
			}
		}
		check(beds == 2, "a whole bed (both halves): " + beds);
		check(v.chronicle.stream().anyMatch(l -> l.contains("new house")), "the chronicle notes it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_tower")
	public void aWatchtowerStandsWatch(TestContext ctx) {
		plot(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		SocietyLife.found(data, v);
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.WATCHTOWER, data.calendar.now(), 0, 1);
		check(b != null, "there was room for a watchtower");
		int ladders = 0;
		for (int y = b.y; y < b.y + b.height; y++) {
			for (int x = b.x; x < b.x + b.width; x++) {
				for (int z = b.z; z < b.z + b.depth; z++) {
					if (ctx.getWorld().getBlockState(new BlockPos(x, y, z)).isOf(Blocks.LADDER)) {
						ladders++;
					}
				}
			}
		}
		check(ladders >= 6, "a ladder up: " + ladders);
		check(v.society.establishments.stream().anyMatch(e -> e.open() && e.kind == Establishment.Kind.WATCHTOWER), "the village counts it");
		ctx.complete();
	}

	/** A bank of grass (top at y 2) for z >= 4 and a two-deep pond north of it, both running past the plot's sides. */
	private static void shore(TestContext ctx) {
		for (int x = -3; x <= 11; x++) {
			for (int z = -11; z <= 15; z++) {
				boolean land = z >= 4;
				ctx.setBlockState(new BlockPos(x, -1, z), Blocks.DIRT);
				ctx.setBlockState(new BlockPos(x, 0, z), land ? Blocks.DIRT : Blocks.WATER);
				ctx.setBlockState(new BlockPos(x, 1, z), land ? Blocks.DIRT : Blocks.WATER);
				ctx.setBlockState(new BlockPos(x, 2, z), land ? Blocks.GRASS_BLOCK : Blocks.AIR);
				for (int y = 3; y < 18; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
				}
			}
		}
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_dock", tickLimit = 100)
	public void aDockGoesOutOverTheWater(TestContext ctx) {
		shore(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people, "minecraft:fisherman");
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(4, 3, 10));
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.DOCK, data.calendar.now(), 0, 14);
		check(b != null, "there was a stretch of shore for a dock");
		check("south".equals(b.facing), "its shore end faces the village: " + b.facing);
		BlockPos far = ctx.getAbsolutePos(new BlockPos(0, 0, 0));
		int deckY = b.y;
		check(deckY == far.getY() + 2, "the deck is level with the bank: " + deckY + " vs " + (far.getY() + 2));
		// the far end is out over the pond, held up by a pile that reaches the bed
		BlockPos end = new BlockPos(b.x, deckY, b.z);
		check(ctx.getWorld().getBlockState(end).isIn(net.minecraft.registry.tag.BlockTags.LOGS), "a pile at the far corner: " + ctx.getWorld().getBlockState(end));
		check(ctx.getWorld().getBlockState(end.down(2)).isIn(net.minecraft.registry.tag.BlockTags.LOGS), "driven down through the water");
		check(ctx.getWorld().getBlockState(new BlockPos(b.x + 1, deckY - 1, b.z)).isOf(Blocks.WATER), "with water under the deck");
		check(ctx.getWorld().getBlockState(new BlockPos(b.x + 1, deckY - 1, b.z + b.depth - 1)).isOf(Blocks.DIRT)
				|| !ctx.getWorld().getBlockState(new BlockPos(b.x + 1, deckY - 1, b.z + b.depth - 1)).isOf(Blocks.WATER), "and land under its shore end");
		check(v.society.establishments.stream().anyMatch(e -> e.open() && e.kind == Establishment.Kind.DOCK), "the village counts it as its jetty");
		check(v.chronicle.stream().anyMatch(l -> l.contains("dock")), "the chronicle notes it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_port", tickLimit = 100)
	public void aPortHasAShipMooredWithBoatsAndCargoInItsHold(TestContext ctx) {
		// the bay reaches well past the plot, so it's all put back as it was afterwards, for the tests that come here next
		java.util.Map<BlockPos, net.minecraft.block.BlockState> was = new java.util.HashMap<>();
		for (BlockPos p : BlockPos.iterate(-3, -5, -1, 16, 15, 28)) {
			was.put(p.toImmutable(), ctx.getWorld().getBlockState(ctx.getAbsolutePos(p)));
		}
		try {
			port(ctx);
		} finally {
			var world = ctx.getWorld();
			was.forEach((p, st) -> {
				BlockPos a = ctx.getAbsolutePos(p);
				world.removeBlockEntity(a); // (so the chests don't spill)
				world.setBlockState(a, st, net.minecraft.block.Block.NOTIFY_LISTENERS | net.minecraft.block.Block.FORCE_STATE);
			});
			net.minecraft.util.math.Box area = new net.minecraft.util.math.Box(ctx.getAbsolutePos(new BlockPos(-4, -6, -2)), ctx.getAbsolutePos(new BlockPos(17, 16, 29)));
			world.getEntitiesByClass(net.minecraft.entity.Entity.class, area, e -> e instanceof net.minecraft.entity.vehicle.BoatEntity
					|| e instanceof net.minecraft.entity.ItemEntity).forEach(net.minecraft.entity.Entity::discard);
		}
		ctx.complete();
	}

	private static void port(TestContext ctx) {
		// a bank (top at y 2) for z >= 19, and a two-deep bay north of it (on this side of the plot, where the land is ticking)
		for (int x = -3; x <= 16; x++) {
			for (int z = -1; z <= 28; z++) {
				if (x == -3 || x == 16 || z == -1 || z == 28) {
					ctx.setBlockState(new BlockPos(x, 0, z), Blocks.DIRT); // a rim, so the bay doesn't run out over the other plots
					ctx.setBlockState(new BlockPos(x, 1, z), Blocks.DIRT);
					continue;
				}
				boolean land = z >= 19;
				ctx.setBlockState(new BlockPos(x, -1, z), Blocks.DIRT);
				ctx.setBlockState(new BlockPos(x, 0, z), land ? Blocks.DIRT : Blocks.WATER);
				ctx.setBlockState(new BlockPos(x, 1, z), land ? Blocks.DIRT : Blocks.WATER);
				ctx.setBlockState(new BlockPos(x, 2, z), land ? Blocks.GRASS_BLOCK : Blocks.AIR);
				for (int y = 3; y < 16; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
				}
			}
		}
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people, "minecraft:fisherman");
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(7, 3, 25));
		Building b = VillageLife.build(world, data, v, BuildingKind.PORT, data.calendar.now(), 0, 20);
		check(b != null, "there was a stretch of shore for a port");
		check("south".equals(b.facing), "its wharf faces the village: " + b.facing);
		int[] s = akru.villagers.village.build.Blueprint.PORT_SHIP;
		BlockPos hullSide = akru.villagers.world.PortLife.plan(b, s[0], -1, (s[2] + s[3]) / 2);
		check(world.getBlockState(hullSide).isOf(Blocks.DARK_OAK_PLANKS), "the ship's hull down by the water: " + world.getBlockState(hullSide));
		BlockPos mast = akru.villagers.world.PortLife.plan(b, 2, 6, 4);
		check(world.getBlockState(mast).isOf(Blocks.STRIPPED_SPRUCE_LOG), "a mast: " + world.getBlockState(mast));
		check(world.getBlockState(mast.south()).isOf(Blocks.WHITE_WOOL), "a sail on it: " + world.getBlockState(mast.south()));
		check(akru.villagers.world.PortLife.hold(world, b).size() == akru.villagers.village.build.Blueprint.PORT_HOLD.length, "chests in the hold");
		// (a boat on land the test server isn't ticking can't be seen, and the next call ties up another there: either way, one at each berth)
		int moored = akru.villagers.world.PortLife.moored(world, b);
		int more = akru.villagers.world.PortLife.moor(world, b);
		check(moored >= 1 && moored + more == akru.villagers.village.build.Blueprint.PORT_BERTHS.length,
				"boats tied up along the pier: " + moored + " seen, " + more + " more");
		check(v.chronicle.stream().anyMatch(l -> l.contains("port")), "the chronicle notes it");
		// a boat in from a fishing village unloads its catch into the hold, and one setting out takes it
		Village from = village(ctx, 1, new ArrayList<>());
		from.economy = new akru.villagers.village.economy.Economy();
		from.economy.stock.put(akru.villagers.village.economy.Good.FISH, 300.0);
		var in = akru.villagers.world.PortLife.unload(world, b, from);
		check(in.getOrDefault("minecraft:cod", 0) > 0, "cod into the hold: " + in);
		check(akru.villagers.world.PortLife.cargo(world, b).getOrDefault("minecraft:cod", 0) == in.get("minecraft:cod"), "and it's there");
		var out = akru.villagers.world.PortLife.load(world, b);
		check(out.getOrDefault("minecraft:cod", 0) > 0, "a boat setting out loads it: " + out);
		check(akru.villagers.world.PortLife.cargo(world, b).getOrDefault("minecraft:cod", 0) < in.get("minecraft:cod"), "and the hold is lighter");
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_edit")
	public void opsCanEditAVillagesData(TestContext ctx) throws Exception {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people);
		Village other = village(ctx, 1, new ArrayList<>());
		SocietyLife.found(data, v);
		VillageLife.ensure(server, data, v);
		var source = server.getCommandSource().withSilent();
		var dispatcher = server.getCommandManager().getDispatcher();
		java.util.function.Consumer<String> run = cmd -> {
			try {
				check(dispatcher.execute(cmd, source) == 1, "ran: " + cmd);
			} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
				throw new GameTestException(cmd + ": " + e.getMessage());
			}
		};
		String me = "villagers edit " + v.id + " ";
		run.accept(me + "stock grain set 123");
		check(Math.abs(v.economy.stock(Good.GRAIN) - 123) < 1e-6, "grain set");
		run.accept(me + "stock all add 5");
		check(Math.abs(v.economy.stock(Good.GRAIN) - 128) < 1e-6 && v.economy.stock(Good.WOOL) >= 5, "every good raised");
		run.accept(me + "treasury set 77");
		check(Math.abs(v.economy.treasury - 77) < 1e-6, "treasury set");
		run.accept(me + "policy defence 95");
		check(v.society.governance.policy(akru.villagers.village.society.Governance.Policy.DEFENCE) == 95, "policy set");
		run.accept(me + "value martial 90");
		check(Math.abs(v.society.customs.value(akru.villagers.village.society.CultureValue.MARTIAL) - 0.9f) < 1e-6, "value set");
		run.accept(me + "project start watchtower");
		run.accept(me + "project finish");
		check(v.project != null && v.project.ready(), "project ready");
		run.accept(me + "project cancel");
		check(v.project == null, "project cancelled");
		run.accept(me + "relation " + other.id + " opinion -70");
		run.accept(me + "relation " + other.id + " treaty add trade");
		var r = data.world.relation(v.id, other.id);
		check(r != null && r.opinion == -70 && r.has(akru.villagers.world.Relation.Treaty.TRADE), "relation set");
		run.accept(me + "relation " + other.id + " status embargo");
		check(r.status == akru.villagers.world.Relation.Status.EMBARGO, "status set");
		run.accept(me + "relation " + other.id);
		run.accept(me + "rename Editham");
		check(v.name.equals("Editham"), "renamed");
		check(dispatcher.execute(me + "relation " + v.id + " opinion 5", source) == 0, "a village has no relation with itself");
		check(dispatcher.execute("villagers edit 99999 stock", source) == 0, "unknown ids are refused");
		data.removeVillage(other.id);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_debugui")
	public void everyDebugScreenButtonMakesACommandThatParses(TestContext ctx) {
		var server = ctx.getWorld().getServer();
		WorldData data = WorldData.get(server);
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people);
		Village other = village(ctx, 1, new ArrayList<>());
		var source = server.getCommandSource().withSilent();
		var dispatcher = server.getCommandManager().getDispatcher();
		int checked = 0;
		try {
			for (var action : akru.villagers.net.DebugActions.all()) {
				// the defaults, then each choice of each dropdown in turn
				java.util.Map<String, String> base = new java.util.HashMap<>();
				for (var p : action.params()) {
					String value = switch (p.type()) {
						case "number" -> p.def();
						case "text" -> "Testname";
						default -> p.src() == null ? p.def() : switch (p.src()) {
							case "village" -> String.valueOf(v.id);
							case "villageId" -> String.valueOf(p.key().equals("other") ? other.id : v.id);
							case "villager" -> people.get(0).profileId.toString();
							case "state" -> "millbrook";
							default -> "";
						};
					};
					base.put(p.key(), value);
				}
				List<java.util.Map<String, String>> tries = new ArrayList<>();
				tries.add(base);
				for (var p : action.params()) {
					if (p.options() != null) {
						for (String[] o : p.options()) {
							java.util.Map<String, String> m = new java.util.HashMap<>(base);
							m.put(p.key(), o[0]);
							tries.add(m);
						}
					}
					if ("village".equals(p.src())) {
						java.util.Map<String, String> m = new java.util.HashMap<>(base);
						m.put(p.key(), "here");
						tries.add(m);
					}
				}
				for (var values : tries) {
					String cmd = action.fill(values);
					var parse = dispatcher.parse(cmd, source);
					check(!parse.getReader().canRead() && parse.getExceptions().isEmpty() && parse.getContext().getCommand() != null,
							action.group() + " / " + action.label() + ": '" + cmd + "' doesn't parse"
									+ (parse.getReader().canRead() ? " (stuck at '" + parse.getReader().getRemaining() + "')" : ""));
					checked++;
				}
			}
			check(checked > 100, "every button and choice: " + checked);
			// running through the panel: the output comes back as lines, errors marked
			VillageLife.ensure(server, data, v);
			var lines = akru.villagers.net.DebugPanel.execute(source, "/villagers edit " + v.id + " treasury set 12");
			check(!lines.isEmpty() && lines.stream().noneMatch(akru.villagers.net.DebugPanel.Line::error) && Math.abs(v.economy.treasury - 12) < 1e-6,
					"treasury set through the panel: " + lines);
			lines = akru.villagers.net.DebugPanel.execute(source, "villagers edit villager " + people.get(0).profileId + " need hunger 15");
			check(Math.abs(people.get(0).needs.get(akru.villagers.villager.needs.Need.HUNGER) - 15) < 1e-6, "a villager's need set: " + lines);
			lines = akru.villagers.net.DebugPanel.execute(source, "villagers edit 99999 stock");
			check(lines.size() == 1 && lines.get(0).error(), "errors come back marked: " + lines);
			lines = akru.villagers.net.DebugPanel.execute(source, "kill @e");
			check(lines.size() == 1 && lines.get(0).error(), "only /villagers commands run: " + lines);
			// a player who isn't an op gets nothing done, though they can be sent the catalog
			var player = net.fabricmc.fabric.api.entity.FakePlayer.get(ctx.getWorld());
			check(!akru.villagers.net.DebugPanel.allowed(player), "a fake player isn't an op");
			lines = akru.villagers.net.DebugPanel.execute(player, "villagers edit " + v.id + " treasury set 999");
			check(lines.get(0).error() && Math.abs(v.economy.treasury - 12) < 1e-6, "non-ops are refused: " + lines);
			var catalog = akru.villagers.net.DebugPanel.catalog(player);
			check(catalog.getList("actions", 10).size() == akru.villagers.net.DebugActions.all().size(), "the catalog carries every action");
			check(catalog.getList("villages", 10).stream().anyMatch(e -> ((net.minecraft.nbt.NbtCompound) e).getString("v").equals(String.valueOf(v.id))),
					"and the villages");
		} finally {
			data.removeVillage(other.id);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_policies")
	public void leadersReviewPoliciesEachSeason(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 3, people);
		SocietyLife.found(data, v);
		VillageLife.ensure(ctx.getWorld().getServer(), data, v);
		v.economy.stock.clear();
		v.economy.demand.put(Good.GRAIN, 3.0);
		v.economy.treasury = 100;
		var g = v.society.governance;
		g.setPolicy(akru.villagers.village.society.Governance.Policy.TAXES, 50);
		var changes = VillageLife.reviewPolicies(ctx.getWorld(), data, v, people, data.calendar.now());
		check(g.policy(akru.villagers.village.society.Governance.Policy.TAXES) > 50, "an empty larder: keep more back");
		check(!changes.isEmpty() && v.chronicle.stream().anyMatch(l -> l.contains("raised stores levy")), "and the chronicle says why");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_migration")
	public void newcomersArriveAndTheUnhappyLeave(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 3, people);
		SocietyLife.found(data, v);
		var now = data.calendar.now();
		VillagerProfile newcomer = VillageLife.arrive(ctx.getWorld(), data, v, now, "test", "drawn by testing");
		check(newcomer != null && v.members.contains(newcomer.profileId) && newcomer.villageId == v.id, "a newcomer joined the village");
		check(newcomer.history.stream().anyMatch(l -> l.contains("Arrived in " + v.name)), "and remembers coming");
		check(ctx.getWorld().getEntity(newcomer.entityUuid) instanceof VillagerEntity, "in the flesh");

		VillagerProfile leaver = data.profile(java.util.UUID.fromString(v.society.governance.leader.id));
		VillagerEntity entity = (VillagerEntity) ctx.getWorld().getEntity(leaver.entityUuid);
		VillageLife.leave(ctx.getWorld(), data, v, leaver, entity, "test", now);
		check(leaver.status == ProfileStatus.MOVED_AWAY && !v.members.contains(leaver.profileId), "they moved away");
		check(entity.isRemoved(), "and are gone from the world");
		check(v.society.governance.leader == null || !v.society.governance.leader.is(leaver.profileId.toString()), "the office passed on");
		check(v.chronicle.stream().anyMatch(l -> l.contains("left the village")), "the chronicle notes it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_land")
	public void theLandIsSurveyedAndArmsCanBeCarried(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		var e = EnvironmentSampler.survey(ctx.getWorld(), ctx.getAbsolutePos(new BlockPos(4, 1, 4)));
		check(e == null || (e.samples >= 20 && !e.hazards.isEmpty() && !e.biomes.isEmpty()), "a survey describes the land");
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		SocietyLife.found(data, v);
		v.heraldry = VillageLife.arms(v, 42L);
		ItemStack banner = Builder.bannerItem(v.heraldry);
		check(banner.getItem().toString().endsWith("banner"), "a banner: " + banner.getItem());
		var patterns = banner.getSubNbt("BlockEntityTag").getList("Patterns", 10);
		check(patterns.size() == v.heraldry.layers.size(), "carrying every layer of the arms");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_factions")
	public void friendsWinPeopleOverToFactions(TestContext ctx) {
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people);
		SocietyLife.found(data, v);
		VillagerProfile member = people.get(0);
		VillagerProfile friend = people.get(1);
		Organization f = new Organization();
		f.key = "new-ways";
		f.name = "The New Ways";
		f.kind = Organization.Kind.FACTION;
		f.axis = "curiosity";
		f.side = 1;
		f.members.add(new Ref(member.profileId.toString(), member.displayName()));
		v.society.organizations.add(f);
		friend.personality.set(Axis.CURIOSITY, 0.1f);
		List<String> lines = new ArrayList<>();
		check(!SocietyLife.recruit(data, v.society, f, friend, 0.0, lines), "no friend inside yet");
		friend.relationships.getOrCreate(member.profileId, member.displayName()).affinity = 60f;
		check(!SocietyLife.recruit(data, v.society, f, friend, 0.5, lines), "not every day");
		check(SocietyLife.recruit(data, v.society, f, friend, 0.0, lines), "won over by a friend");
		check(f.members.stream().anyMatch(r -> r.is(friend.profileId.toString())) && lines.get(0).contains("won over"), "and joined");
		ctx.complete();
	}

	/** A wide flat field for the bigger buildings. */
	private static akru.villagers.village.build.Building box(akru.villagers.village.build.BuildingKind k, int x, int y, int z, int w, int d, String facing) {
		akru.villagers.village.build.Building b = new akru.villagers.village.build.Building();
		b.kind = k;
		b.x = x;
		b.y = y;
		b.z = z;
		b.width = w;
		b.depth = d;
		b.height = 5;
		b.facing = facing;
		return b;
	}

	private static void field(TestContext ctx) {
		for (int x = 0; x < 18; x++) {
			for (int z = 0; z < 18; z++) {
				ctx.setBlockState(new BlockPos(x, 0, z), Blocks.DIRT);
				ctx.setBlockState(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
				for (int y = 2; y < 18; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
				}
			}
		}
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_tavern", tickLimit = 100)
	public void theTavernGetsAHouseWithItsNameOverTheDoor(TestContext ctx) {
		field(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 4, people);
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Establishment goose = new Establishment();
		goose.key = "place-goose";
		goose.name = "The Drunken Goose";
		goose.kind = Establishment.Kind.TAVERN;
		goose.founded = "1.1.1";
		v.society.establishments.add(goose);
		check(akru.villagers.village.build.Places.unhoused(v.society.establishments, v.buildings, false).contains(goose), "the tavern has no house yet");
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.TAVERN, data.calendar.now(), 0, 8);
		check(b != null, "there was room for a tavern");
		check("place-goose".equals(b.establishment) && "The Drunken Goose".equals(b.name), "built for the Goose: " + b.establishment);
		check(v.society.establishments.stream().filter(e -> e.kind == Establishment.Kind.TAVERN).count() == 1, "and no second tavern founded");
		boolean smoker = false;
		int barrels = 0;
		String sign = null;
		for (int x = b.x - 1; x <= b.x + b.width; x++) {
			for (int z = b.z - 1; z <= b.z + b.depth; z++) {
				for (int y = b.y; y < b.y + 5; y++) {
					BlockPos p = new BlockPos(x, y, z);
					var st = ctx.getWorld().getBlockState(p);
					smoker |= st.isOf(Blocks.SMOKER);
					barrels += st.isOf(Blocks.BARREL) ? 1 : 0;
					if (ctx.getWorld().getBlockEntity(p) instanceof net.minecraft.block.entity.SignBlockEntity se) {
						StringBuilder t = new StringBuilder();
						for (var line : se.getFrontText().getMessages(false)) {
							t.append(line.getString()).append(' ');
						}
						sign = t.toString().trim();
					}
				}
			}
		}
		check(smoker && barrels >= 4, "a cook's smoker and barrels behind the bar: " + smoker + " " + barrels);
		check(sign != null && sign.contains("Drunken") && sign.contains("Goose"), "the name over the door: " + sign);
		check(v.chronicle.stream().anyMatch(l -> l.contains("for The Drunken Goose")), "the chronicle notes it");
		check(!akru.villagers.village.build.Places.unhoused(v.society.establishments, v.buildings, false).contains(goose), "now housed");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_workshop", tickLimit = 100)
	public void aWorkshopFoundsItselfWithItsTools(TestContext ctx) {
		field(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people);
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.WORKSHOP, data.calendar.now(), 0, 8);
		check(b != null, "there was room for a workshop");
		check(v.society.establishments.stream().anyMatch(e -> e.key.equals(b.establishment) && e.kind == Establishment.Kind.WORKSHOP
				&& e.name.equals(v.name + " Workshop")), "a workshop founded with it");
		java.util.Set<net.minecraft.block.Block> tools = new java.util.HashSet<>();
		for (int x = b.x; x < b.x + b.width; x++) {
			for (int z = b.z; z < b.z + b.depth; z++) {
				tools.add(ctx.getWorld().getBlockState(new BlockPos(x, b.y + 1, z)).getBlock());
			}
		}
		for (net.minecraft.block.Block t : List.of(Blocks.SMITHING_TABLE, Blocks.GRINDSTONE, Blocks.BLAST_FURNACE, Blocks.STONECUTTER, Blocks.ANVIL)) {
			check(tools.contains(t), "the workshop has a " + t.getName().getString());
		}
		// the job sites are real points of interest a villager can take up
		long sites = ctx.getWorld().getPointOfInterestStorage().count(t -> t.isIn(net.minecraft.registry.tag.PointOfInterestTypeTags.ACQUIRABLE_JOB_SITE),
				new BlockPos(b.x, b.y, b.z), 12, net.minecraft.world.poi.PointOfInterestStorage.OccupationStatus.ANY);
		check(sites >= 4, "job sites a villager can take: " + sites);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_roads", tickLimit = 100)
	public void buildersLayALaneRoundTheWellToTheRoad(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 2));
		for (int x = 0; x < 18; x++) {
			ctx.setBlockState(new BlockPos(x, 1, 6), Blocks.DIRT_PATH); // the village's old road
		}
		ctx.setBlockState(new BlockPos(9, 2, 11), Blocks.GRASS); // a tuft in the way
		// a house facing north, its door at z 12, and a well right in front of it, between it and the road
		BlockPos h = ctx.getAbsolutePos(new BlockPos(7, 1, 13));
		v.buildings.add(box(akru.villagers.village.build.BuildingKind.HOUSE, h.getX(), h.getY(), h.getZ(), 5, 5, "north"));
		BlockPos w = ctx.getAbsolutePos(new BlockPos(8, 1, 8));
		v.buildings.add(box(akru.villagers.village.build.BuildingKind.WELL, w.getX(), w.getY(), w.getZ(), 3, 3, "south"));
		for (int x = 8; x <= 10; x++) {
			for (int z = 8; z <= 10; z++) {
				ctx.setBlockState(new BlockPos(x, 2, z), Blocks.COBBLESTONE);
			}
		}
		akru.villagers.village.RoadLife.plan(world, data, v);
		BlockPos door = ctx.getAbsolutePos(new BlockPos(9, 2, 12));
		check(v.roads.planned.contains("door:" + door.getX() + "," + door.getZ()) && v.roads.busy(), "a lane planned from the door: " + v.roads.planned);
		VillagerEntity builder = (VillagerEntity) world.getEntity(people.get(0).entityUuid);
		builder.refreshPositionAndAngles(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, 0, 0);
		check(akru.villagers.village.RoadLife.work(world, builder, v, data), "the builder at the door set to work");
		check(ctx.getBlockState(new BlockPos(9, 1, 12)).isOf(Blocks.DIRT_PATH), "the first of it laid at the door");
		for (int i = 0; i < 80 && v.roads.busy(); i++) {
			var step = v.roads.next();
			var r = akru.villagers.village.RoadLife.lay(world, v, step);
			v.roads.done(r == akru.villagers.village.RoadLife.Result.LAID);
			if (r == akru.villagers.village.RoadLife.Result.JOINED) {
				v.roads.joined(step.road);
			}
		}
		check(!v.roads.busy(), "all laid");
		// it went round the well: a path from the door's row to the road's, never through the well
		int paths = 0;
		for (int x = 0; x < 18; x++) {
			for (int z = 7; z <= 12; z++) {
				if (ctx.getBlockState(new BlockPos(x, 1, z)).isOf(Blocks.DIRT_PATH)) {
					paths++;
					check(x < 8 || x > 10 || z < 8 || z > 10, "no path under the well at " + x + "," + z);
				}
			}
		}
		check(paths >= 6, "a lane round the well to the road: " + paths);
		check(ctx.getBlockState(new BlockPos(9, 2, 9)).isOf(Blocks.COBBLESTONE), "the well untouched");
		check(ctx.getBlockState(new BlockPos(9, 1, 3)).isOf(Blocks.GRASS_BLOCK), "it stopped at the old road");
		check(ctx.getBlockState(new BlockPos(9, 2, 11)).isAir() || !ctx.getBlockState(new BlockPos(9, 1, 11)).isOf(Blocks.DIRT_PATH),
				"grass cleared off where it went");
		// a lamp and a signpost on a trail
		BlockPos lampAt = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
		var lamp = akru.villagers.village.build.Roads.Step.of(lampAt.getX(), lampAt.getZ(), akru.villagers.village.build.Roads.Kind.LAMP, "to:9", false);
		check(akru.villagers.village.RoadLife.lay(world, v, lamp) == akru.villagers.village.RoadLife.Result.LAID, "a lamp post put up");
		check(ctx.getBlockState(new BlockPos(3, 3, 3)).isOf(Blocks.LANTERN) && ctx.getBlockState(new BlockPos(3, 2, 3)).isIn(net.minecraft.registry.tag.BlockTags.FENCES),
				"a lantern on a post");
		BlockPos signAt = ctx.getAbsolutePos(new BlockPos(14, 2, 3));
		var sign = akru.villagers.village.build.Roads.Step.of(signAt.getX(), signAt.getZ(), akru.villagers.village.build.Roads.Kind.SIGN, "to:9", false);
		sign.text = "Saltmere\n400 blocks";
		check(akru.villagers.village.RoadLife.lay(world, v, sign) == akru.villagers.village.RoadLife.Result.LAID, "a signpost put up");
		var be = world.getBlockEntity(ctx.getAbsolutePos(new BlockPos(14, 3, 3)));
		check(be instanceof SignBlockEntity se && se.getFrontText().getMessage(1, false).getString().equals("Saltmere"), "pointing the way to Saltmere");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_square", tickLimit = 100)
	public void theSquareIsPavedRoundTheBell(TestContext ctx) {
		field(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 4, people);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		ctx.setBlockState(new BlockPos(9, 2, 9), Blocks.BELL);
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.PLAZA, data.calendar.now(), 0, 16);
		check(b != null && b.kind == BuildingKind.PLAZA, "a square was laid");
		check(ctx.getBlockState(new BlockPos(9, 2, 9)).isOf(Blocks.BELL), "the bell still stands");
		int paved = 0;
		int seats = 0;
		int lamps = 0;
		for (int x = b.x; x < b.x + b.width; x++) {
			for (int z = b.z; z < b.z + b.depth; z++) {
				BlockPos p = new BlockPos(x, b.y, z);
				var st = ctx.getWorld().getBlockState(p);
				if (akru.villagers.village.build.Builder.road(st) || st.isOf(Blocks.GRASS_BLOCK)) {
					paved++;
				}
				var above = ctx.getWorld().getBlockState(p.up());
				seats += above.getBlock() instanceof net.minecraft.block.StairsBlock ? 1 : 0;
				for (int y = 1; y <= 4; y++) {
					lamps += ctx.getWorld().getBlockState(p.up(y)).isOf(Blocks.LANTERN) ? 1 : 0;
				}
			}
		}
		check(paved >= 110, "paved edge to edge, round the bell: " + paved);
		check(seats >= 12, "benches: " + seats);
		check(lamps >= 4, "lamps: " + lamps);
		BlockPos mid = new BlockPos(b.x + 5, b.y + 1, b.z + 5);
		var feature = ctx.getWorld().getBlockState(mid);
		check(!feature.isAir(), "a fountain, a tree or a lamp in the middle: " + feature);
		check(v.chronicle.stream().anyMatch(l -> l.contains("paved a square")), "and the village remembers it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_chatter", tickLimit = 260)
	public void villagersSpeakInBubblesAndAnswerEachOther(TestContext ctx) {
		plot(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people);
		SocietyLife.found(data, v);
		var world = ctx.getWorld();
		List<net.minecraft.entity.passive.VillagerEntity> them = new ArrayList<>();
		for (VillagerProfile p : people) {
			them.add((net.minecraft.entity.passive.VillagerEntity) world.getEntity(p.entityUuid));
		}
		var a = them.get(0);
		var b = them.get(1);
		b.refreshPositionAndAngles(a.getX() + 1.5, a.getY(), a.getZ(), 0, 0);
		akru.villagers.villager.ChatterLife.converse(world, a, b,
				akru.villagers.villager.Chatter.Line.of(akru.villagers.villager.Chatter.Topic.WEATHER, "What a fine day.", 1));
		check(a.getPassengerList().stream().anyMatch(e -> !e.isRemoved() && e instanceof net.minecraft.entity.decoration.DisplayEntity.TextDisplayEntity
				&& e.getCommandTags().contains(akru.villagers.villager.ChatterLife.TAG)), "the words show over their head");
		float before = people.get(1).relationships.getOrCreate(people.get(0).profileId, people.get(0).displayName()).familiarity;
		ctx.runAtTick(90, () -> {
			check(b.getPassengerList().stream().anyMatch(e -> !e.isRemoved()), "and the other answers");
			check(people.get(1).relationships.get(people.get(0).profileId).familiarity > before, "a chat makes them better acquainted");
		});
		ctx.runAtTick(250, () -> {
			check(a.getPassengerList().isEmpty() && b.getPassengerList().isEmpty(), "the bubbles go once they're said");
			check(world.getEntitiesByClass(net.minecraft.entity.decoration.DisplayEntity.TextDisplayEntity.class, a.getBoundingBox().expand(8),
					e -> e.getCommandTags().contains(akru.villagers.villager.ChatterLife.TAG)).isEmpty(), "and leave nothing behind");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_festival", tickLimit = 100)
	public void onAFestivalTheVillageGathersInTheSquare(TestContext ctx) {
		field(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 4, people);
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building square = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.PLAZA, data.calendar.now(), 0, 4);
		check(square != null, "a square to gather in");
		int cx = square.x + square.width / 2;
		int cz = square.z + square.depth / 2;
		java.util.Set<BlockPos> spots = new java.util.HashSet<>();
		for (VillagerProfile p : people) {
			var e = (net.minecraft.entity.passive.VillagerEntity) ctx.getWorld().getEntity(p.entityUuid);
			BlockPos to = akru.villagers.villager.DutyLife.perform(ctx.getWorld(), e, p, data, v, akru.villagers.villager.Duties.Duty.FESTIVAL, null);
			if (to == null) {
				continue; // already standing there
			}
			double d = Math.hypot(to.getX() - cx, to.getZ() - cz);
			check(d >= 2 && d <= 6, "round the middle of the square, not in it or off elsewhere: " + d);
			spots.add(to);
		}
		check(spots.size() >= 2, "each in their own place in the ring");
		ctx.complete();
	}

	private static int count(List<net.minecraft.inventory.Inventory> invs, net.minecraft.item.Item item) {
		int n = 0;
		for (var inv : invs) {
			n += inv.count(item);
		}
		return n;
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_stores_shown", tickLimit = 100)
	public void theStoresAreInTheStorehouseAndTakingThemIsNoticed(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 4, people, "minecraft:farmer");
		SocietyLife.found(data, v);
		VillageLife.ensure(world.getServer(), data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		v.economy.add(akru.villagers.village.economy.Good.GRAIN, 50 - v.economy.stock(akru.villagers.village.economy.Good.GRAIN));
		Building b = VillageLife.build(world, data, v, BuildingKind.STOREHOUSE, data.calendar.now(), 0, 8);
		check(b != null, "a storehouse");
		var invs = akru.villagers.village.WorkLife.containers(world, b);
		int grain = count(invs, Items.WHEAT) + count(invs, Items.BREAD) + count(invs, Items.WHEAT_SEEDS);
		check(grain == 50, "the village's grain is there in the barrels: " + grain);
		// a player helps themselves to the wheat
		int taken = 0;
		for (var inv : invs) {
			for (int i = 0; i < inv.size(); i++) {
				if (inv.getStack(i).isOf(Items.WHEAT)) {
					taken += inv.getStack(i).getCount();
					inv.setStack(i, net.minecraft.item.ItemStack.EMPTY);
				}
			}
		}
		check(taken > 0, "there was wheat to take");
		var changed = akru.villagers.village.WorkLife.setOutStores(world, v);
		check(changed.get(akru.villagers.village.economy.Good.GRAIN) == -taken, "the stores notice what's gone: " + changed);
		check(Math.abs(v.economy.stock(akru.villagers.village.economy.Good.GRAIN) - (50 - taken)) < 0.01, "and are the poorer for it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_harvest", tickLimit = 100)
	public void aFarmerCarriesTheHarvestToTheStorehouse(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people, "minecraft:farmer");
		SocietyLife.found(data, v);
		VillageLife.ensure(world.getServer(), data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building b = VillageLife.build(world, data, v, BuildingKind.STOREHOUSE, data.calendar.now(), 0, 8);
		check(b != null, "a storehouse");
		VillagerProfile farmer = people.get(0);
		farmer.profession = "minecraft:farmer";
		VillagerEntity e = (VillagerEntity) world.getEntity(farmer.entityUuid);
		e.getInventory().addStack(new net.minecraft.item.ItemStack(Items.WHEAT, 20));
		e.getInventory().addStack(new net.minecraft.item.ItemStack(Items.POTATO, 14));
		var invs = akru.villagers.village.WorkLife.containers(world, b);
		int before = count(invs, Items.WHEAT);
		var to = akru.villagers.villager.DutyLife.perform(world, e, farmer, data, v, akru.villagers.villager.Duties.Duty.DELIVER, null);
		int[] door = b.door();
		check(to != null && to.getX() == door[0] && to.getZ() == door[2], "off to the storehouse: " + to);
		check(e.getMainHandStack().isOf(Items.WHEAT) || e.getMainHandStack().isOf(Items.POTATO), "carrying the harvest: " + e.getMainHandStack());
		e.refreshPositionAndAngles(door[0] + 0.5, door[1], door[2] + 0.5, 0, 0);
		akru.villagers.villager.DutyLife.perform(world, e, farmer, data, v, akru.villagers.villager.Duties.Duty.DELIVER, null);
		check(count(invs, Items.WHEAT) == before + 20, "the wheat's in the barrels: " + (count(invs, Items.WHEAT) - before));
		check(e.getInventory().count(Items.WHEAT) == 0, "out of the farmer's pockets");
		check(e.getInventory().count(Items.POTATO) == 12, "but the seed potatoes are kept back: " + e.getInventory().count(Items.POTATO));
		check(farmer.deliveredDay == VillageLife.dayIndex(data.calendar.now()), "and that's today's done");
		// the stores don't count it twice: it was made already
		double grain = v.economy.stock(akru.villagers.village.economy.Good.GRAIN);
		akru.villagers.village.WorkLife.setOutStores(world, v);
		check(Math.abs(v.economy.stock(akru.villagers.village.economy.Good.GRAIN) - grain) < 0.01, "a delivery isn't a gift");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_kitchen", tickLimit = 100)
	public void theCookFetchesFromTheStoresCooksAndServesSupper(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		long time = world.getTimeOfDay();
		world.setTimeOfDay(time - Math.floorMod(time, 24000L) + 5500); // mid-morning
		try {
			WorldData data = WorldData.get(world.getServer());
			List<VillagerProfile> people = new ArrayList<>();
			Village v = village(ctx, 2, people);
			SocietyLife.found(data, v);
			VillageLife.ensure(world.getServer(), data, v);
			v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
			v.economy.add(akru.villagers.village.economy.Good.PRODUCE, 100);
			v.economy.add(akru.villagers.village.economy.Good.GRAIN, 100);
			Building store = VillageLife.build(world, data, v, BuildingKind.STOREHOUSE, data.calendar.now(), 0, 8);
			Building tavern = VillageLife.build(world, data, v, BuildingKind.TAVERN, data.calendar.now(), 0, 8);
			check(store != null && tavern != null, "a storehouse and a tavern");
			check(akru.villagers.village.WorkLife.pantry(world, tavern).getOrDefault("minecraft:bowl", 0) >= 16, "the tavern has its bowls to hand");
			VillagerProfile cook = people.get(0);
			VillagerEntity ce = (VillagerEntity) world.getEntity(cook.entityUuid);
			var place = v.society.establishments.stream().filter(x -> x.key.equals(tavern.establishment)).findFirst().orElseThrow();
			place.keeper = new Ref(cook.profileId.toString(), cook.displayName());
			double produce = v.economy.stock(akru.villagers.village.economy.Good.PRODUCE);
			var to = akru.villagers.villager.DutyLife.perform(world, ce, cook, data, v, akru.villagers.villager.Duties.Duty.KEEP, tavern);
			int[] door = store.door();
			check(to != null && to.getX() == door[0] && to.getZ() == door[2], "the cook's first stop is the stores: " + to);
			ce.refreshPositionAndAngles(door[0] + 0.5, door[1], door[2] + 0.5, 0, 0);
			akru.villagers.villager.DutyLife.perform(world, ce, cook, data, v, akru.villagers.villager.Duties.Duty.KEEP, tavern);
			check(!cook.basket.isEmpty() && v.economy.stock(akru.villagers.village.economy.Good.PRODUCE) < produce, "fetched from the stores: " + cook.basket);
			check(!ce.getMainHandStack().isEmpty(), "and carries it: " + ce.getMainHandStack());
			int[] mid = tavern.centre();
			ce.refreshPositionAndAngles(mid[0] + 0.5, mid[1], mid[2] + 0.5, 0, 0);
			for (int i = 0; i < 60; i++) {
				akru.villagers.villager.DutyLife.perform(world, ce, cook, data, v, akru.villagers.villager.Duties.Duty.KEEP, tavern);
			}
			var pantry = akru.villagers.village.WorkLife.pantry(world, tavern);
			check(cook.basket.isEmpty(), "the shopping's put away");
			check(pantry.getOrDefault("minecraft:beetroot_soup", 0) + pantry.getOrDefault("minecraft:bread", 0) + pantry.getOrDefault("minecraft:baked_potato", 0) > 0,
					"and cooked: " + pantry);
			// supper
			VillagerProfile guest = people.get(1);
			VillagerEntity ge = (VillagerEntity) world.getEntity(guest.entityUuid);
			ge.refreshPositionAndAngles(mid[0] + 0.5, mid[1], mid[2] + 0.5, 0, 0);
			int dishes = akru.villagers.village.economy.Kitchen.ready(pantry);
			akru.villagers.villager.DutyLife.perform(world, ge, guest, data, v, akru.villagers.villager.Duties.Duty.TAVERN, null);
			check(guest.servedDay == VillageLife.dayIndex(data.calendar.now()), "the guest was served");
			check(akru.villagers.village.economy.Kitchen.ready(akru.villagers.village.WorkLife.pantry(world, tavern)) == dishes - 1, "one dish fewer");
			check(!ge.getMainHandStack().isEmpty(), "and eats it: " + ge.getMainHandStack());
		} finally {
			world.setTimeOfDay(time);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_cropfarm", tickLimit = 100)
	public void aFieldIsSownAndTheFarmerHarvestsAndSowsAgain(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people, "minecraft:farmer");
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building farm = VillageLife.build(world, data, v, BuildingKind.CROP_FARM, data.calendar.now(), 0, 4, null, "wheat");
		check(farm != null, "room for a field");
		check("wheat".equals(farm.crop), "sown with wheat");
		int farmland = 0;
		int wheat = 0;
		int water = 0;
		int gates = 0;
		for (int x = farm.x; x < farm.x + farm.width; x++) {
			for (int z = farm.z; z < farm.z + farm.depth; z++) {
				farmland += world.getBlockState(new BlockPos(x, farm.y, z)).isOf(Blocks.FARMLAND) ? 1 : 0;
				water += world.getBlockState(new BlockPos(x, farm.y, z)).isOf(Blocks.WATER) ? 1 : 0;
				wheat += world.getBlockState(new BlockPos(x, farm.y + 1, z)).isOf(Blocks.WHEAT) ? 1 : 0;
				gates += world.getBlockState(new BlockPos(x, farm.y + 1, z)).getBlock() instanceof net.minecraft.block.FenceGateBlock ? 1 : 0;
			}
		}
		check(farmland >= 30 && wheat >= 30 && water >= 5 && gates == 1, "tilled, sown, watered and fenced: " + farmland + " " + wheat + " " + water + " " + gates);
		// harvest time
		for (int x = farm.x; x < farm.x + farm.width; x++) {
			for (int z = farm.z; z < farm.z + farm.depth; z++) {
				BlockPos p = new BlockPos(x, farm.y + 1, z);
				if (world.getBlockState(p).isOf(Blocks.WHEAT)) {
					world.setBlockState(p, ((net.minecraft.block.CropBlock) Blocks.WHEAT).withAge(7));
				}
			}
		}
		VillagerProfile farmer = people.get(0);
		farmer.profession = "minecraft:farmer";
		VillagerEntity e = (VillagerEntity) world.getEntity(farmer.entityUuid);
		var to = akru.villagers.villager.DutyLife.perform(world, e, farmer, data, v, akru.villagers.villager.Duties.Duty.FARM, null);
		check(to != null && world.getBlockState(to).isOf(Blocks.WHEAT), "off to the ripe wheat: " + to);
		e.refreshPositionAndAngles(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0, 0);
		akru.villagers.villager.DutyLife.perform(world, e, farmer, data, v, akru.villagers.villager.Duties.Duty.FARM, null);
		check(e.getInventory().count(Items.WHEAT) > 0, "the harvest is in their pockets");
		check(e.getMainHandStack().isOf(Items.IRON_HOE), "hoe in hand: " + e.getMainHandStack());
		var crop = world.getBlockState(to);
		check(crop.isOf(Blocks.WHEAT) && ((net.minecraft.block.CropBlock) Blocks.WHEAT).getAge(crop) == 0, "and sown again: " + crop);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_cowfarm", tickLimit = 100)
	public void aCowFarmIsStockedAndTheButcherMilksTheCows(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people, "minecraft:butcher");
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building farm = VillageLife.build(world, data, v, BuildingKind.COW_FARM, data.calendar.now(), 0, 4);
		check(farm != null, "room for a cow farm");
		var box = new net.minecraft.util.math.Box(farm.x, farm.y - 1, farm.z, farm.x + farm.width, farm.y + 4, farm.z + farm.depth);
		int cows = world.getEntitiesByClass(net.minecraft.entity.passive.CowEntity.class, box, c -> true).size();
		check(cows == akru.villagers.village.build.Farms.herd(BuildingKind.COW_FARM), "the cows brought in: " + cows);
		check(akru.villagers.village.FarmLife.stock(world, farm) == 0, "and no more while the herd's whole");
		VillagerProfile butcher = people.get(0);
		butcher.profession = "minecraft:butcher";
		VillagerEntity e = (VillagerEntity) world.getEntity(butcher.entityUuid);
		int[] mid = farm.centre();
		e.refreshPositionAndAngles(mid[0] + 0.5, mid[1], mid[2] + 0.5, 0, 0);
		for (int i = 0; i < 40 && e.getInventory().count(Items.MILK_BUCKET) == 0; i++) {
			akru.villagers.villager.DutyLife.perform(world, e, butcher, data, v, akru.villagers.villager.Duties.Duty.FARM, null);
		}
		check(e.getInventory().count(Items.MILK_BUCKET) > 0, "milk in a bucket for the tavern");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_woods", tickLimit = 100)
	public void aHouseGoesUpInTheWoodsOnASlope(TestContext ctx) {
		field(ctx);
		// a bank rising two blocks to the east, and trees all over it
		for (int x = 9; x < 18; x++) {
			for (int z = 0; z < 18; z++) {
				int top = x < 13 ? 2 : 3;
				for (int y = 1; y < top; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.DIRT);
				}
				ctx.setBlockState(new BlockPos(x, top, z), Blocks.GRASS_BLOCK);
			}
		}
		for (int x = 2; x < 18; x += 4) {
			for (int z = 2; z < 18; z += 4) {
				int g = x < 9 ? 2 : x < 13 ? 3 : 4;
				for (int y = g; y < g + 4; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.OAK_LOG);
				}
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						if ((dx != 0 || dz != 0) && x + dx >= 0 && z + dz >= 0 && x + dx < 18 && z + dz < 18) {
							ctx.setBlockState(new BlockPos(x + dx, g + 3, z + dz), Blocks.OAK_LEAVES.getDefaultState()
									.with(net.minecraft.block.LeavesBlock.PERSISTENT, true));
						}
					}
				}
				ctx.setBlockState(new BlockPos(x, g + 4, z), Blocks.OAK_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true));
			}
		}
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.HOUSE, data.calendar.now(), 0, 4);
		check(b != null, "a wooded slope is no reason to give up");
		for (int x = b.x - 1; x <= b.x + b.width; x++) {
			for (int z = b.z - 1; z <= b.z + b.depth; z++) {
				for (int y = b.y - 2; y < b.y + b.height + 3; y++) {
					var st = ctx.getWorld().getBlockState(new BlockPos(x, y, z));
					boolean margin = x < b.x || z < b.z || x >= b.x + b.width || z >= b.z + b.depth;
					check(!st.isIn(net.minecraft.registry.tag.BlockTags.LEAVES) && !(margin && st.isIn(net.minecraft.registry.tag.BlockTags.LOGS)),
							"the trees on the site were felled: " + x + " " + y + " " + z); // (the house's own posts are logs)
				}
				int ground = akru.villagers.village.build.Builder.groundHeight(ctx.getWorld(), x, z);
				check(ground <= b.y + b.height + 2, "nothing left standing over the margin");
			}
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_room", tickLimit = 100)
	public void aNewHouseWallsNoOneIn(TestContext ctx) {
		field(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		List<net.minecraft.entity.passive.PigEntity> pigs = new ArrayList<>();
		for (int x = 2; x < 17; x += 3) {
			for (int z = 2; z < 17; z += 3) {
				pigs.add(ctx.spawnEntity(net.minecraft.entity.EntityType.PIG, new BlockPos(x, 2, z)));
			}
		}
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.HOUSE, data.calendar.now(), 0, 4);
		check(b != null, "there was room for a house");
		for (var pig : pigs) {
			BlockPos p = pig.getBlockPos();
			boolean inside = p.getX() >= b.x && p.getX() < b.x + b.width && p.getZ() >= b.z && p.getZ() < b.z + b.depth;
			check(pig.isAlive() && !inside, "a pig moved out of the way, not walled in: " + p.toShortString());
		}
		// the new house has its lamps by the door and a smoking chimney
		int fires = 0;
		int lamps = 0;
		for (int x = b.x - 1; x <= b.x + b.width; x++) {
			for (int z = b.z - 1; z <= b.z + b.depth; z++) {
				for (int y = b.y; y < b.y + b.height + 2; y++) {
					var st = ctx.getWorld().getBlockState(new BlockPos(x, y, z));
					fires += st.isOf(Blocks.CAMPFIRE) ? 1 : 0;
					lamps += st.isOf(Blocks.LANTERN) ? 1 : 0;
				}
			}
		}
		check(fires == 1, "a chimney: " + fires);
		check(lamps >= 2, "lanterns: " + lamps);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_trail", tickLimit = 100)
	public void aRoadCrewLaysTheTrailTwoWideWithItsSignpost(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		v.roads.upgrade();
		// a trail heading east along z = 9, from x = 1 to x = 16
		List<int[]> way = new ArrayList<>();
		for (int x = 1; x <= 16; x++) {
			BlockPos p = ctx.getAbsolutePos(new BlockPos(x, 1, 9));
			way.add(new int[]{p.getX(), p.getZ()});
		}
		check(v.roads.planTrail("to:99", way, 2, "Saltmere\n420 blocks"), "a trail planned");
		check(v.roads.todo.isEmpty() && !v.roads.trail.isEmpty(), "for the road crews");
		int laid = akru.villagers.village.RoadLife.crew(world, v, 200, true);
		check(laid >= 30, "laid: " + laid);
		for (int x = 1; x <= 16; x++) {
			check(ctx.getBlockState(new BlockPos(x, 1, 9)).isOf(Blocks.DIRT_PATH), "dirt path at " + x);
		}
		int beside = 0;
		for (int x = 1; x <= 16; x++) {
			for (int z : new int[]{8, 10}) {
				beside += ctx.getBlockState(new BlockPos(x, 1, z)).isOf(Blocks.DIRT_PATH) ? 1 : 0;
			}
		}
		check(beside >= 14, "two blocks wide: " + beside);
		boolean signed = false;
		for (int x = 0; x < 18; x++) {
			for (int z = 6; z <= 12; z++) {
				if (world.getBlockEntity(ctx.getAbsolutePos(new BlockPos(x, 3, z))) instanceof SignBlockEntity se
						&& se.getFrontText().getMessage(1, false).getString().equals("Saltmere")) {
					signed = true;
				}
			}
		}
		check(signed, "a signpost to Saltmere where it leaves");
		check(v.roads.trail.isEmpty(), "nothing left to lay");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_boat", tickLimit = 400)
	public void aBoatSailsInAndLandsItsTrader(TestContext ctx) {
		// a channel of water running north-south, with a bank at the south end
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 20; z++) {
				boolean bank = z >= 17;
				ctx.setBlockState(new BlockPos(x, 0, z), Blocks.DIRT);
				ctx.setBlockState(new BlockPos(x, 1, z), bank ? Blocks.GRASS_BLOCK : Blocks.WATER);
				for (int y = 2; y < 6; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
				}
			}
		}
		// banks along both sides and the north end, so nothing from the plots around gets in or the boat out
		for (int y = 1; y < 3; y++) {
			for (int z = -1; z < 20; z++) {
				ctx.setBlockState(new BlockPos(-1, y, z), Blocks.STONE);
				ctx.setBlockState(new BlockPos(5, y, z), Blocks.STONE);
			}
			for (int x = -1; x <= 5; x++) {
				ctx.setBlockState(new BlockPos(x, y, -1), Blocks.STONE);
			}
		}
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		Village v = village(ctx, 0, new ArrayList<>());
		v.center = ctx.getAbsolutePos(new BlockPos(2, 2, 19));
		var trader = akru.villagers.world.TrafficLife.launch(ctx.getWorld(), ctx.getAbsolutePos(new BlockPos(2, 2, 1)),
				ctx.getAbsolutePos(new BlockPos(2, 2, 15)), "Boat from Saltmere", false, v);
		check(trader != null && trader.hasVehicle(), "a trader aboard a boat");
		var boat = trader.getVehicle();
		double startZ = boat.getZ();
		ctx.runAtTick(30, () -> check(boat.getZ() > startZ + 2, "under way: " + (boat.getZ() - startZ)));
		ctx.addInstantFinalTask(() -> {
			check(!trader.hasVehicle(), "the trader is still aboard at " + ctx.getRelativePos(boat.getBlockPos()).toShortString() + " yaw " + boat.getYaw()
					+ " v " + boat.getVelocity() + " sailing " + akru.villagers.world.TrafficLife.sailing());
			check(!ctx.getWorld().getBlockState(trader.getBlockPos().down()).isOf(Blocks.WATER), "landed on the bank, not in the water");
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_meeting", tickLimit = 300)
	public void friendsGoToMeetEachOther(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		VillagerEntity a = ctx.spawnEntity(net.minecraft.entity.EntityType.VILLAGER, new BlockPos(2, 2, 2));
		VillagerEntity b = ctx.spawnEntity(net.minecraft.entity.EntityType.VILLAGER, new BlockPos(14, 2, 14));
		VillagerProfile pa = VillagerTracker.process(world, a, data);
		VillagerProfile pb = VillagerTracker.process(world, b, data);
		pa.relationships.getOrCreate(pb.profileId, pb.displayName()).affinity = 60;
		pb.relationships.getOrCreate(pa.profileId, pa.displayName()).affinity = 60;
		pa.duty = akru.villagers.villager.Duties.Duty.NONE;
		pb.duty = akru.villagers.villager.Duties.Duty.NONE;
		float before = pa.relationships.get(pb.profileId).familiarity;
		check(akru.villagers.villager.ChatterLife.seek(world, data, a, 1.0) == b, "off to see a friend");
		check(akru.villagers.villager.ChatterLife.meeting(a) && akru.villagers.villager.ChatterLife.meeting(b), "both on their way");
		ctx.addInstantFinalTask(() -> {
			check(a.squaredDistanceTo(b) <= 4 * 4, "close: " + Math.sqrt(a.squaredDistanceTo(b)));
			check(!akru.villagers.villager.ChatterLife.meeting(a), "they've met");
			check(pa.relationships.get(pb.profileId).familiarity > before, "and know each other better for it");
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_staff", tickLimit = 100)
	public void aClericWorksAtTheHealersAndIsKeptToIt(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people, "minecraft:cleric");
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building healer = VillageLife.build(world, data, v, BuildingKind.HEALER, data.calendar.now(), 0, 8);
		check(healer != null, "room for a healer's house");
		VillagerProfile cleric = people.get(0);
		cleric.profession = "minecraft:cleric";
		VillagerEntity e = ctx.spawnEntity(net.minecraft.entity.EntityType.VILLAGER, new BlockPos(1, 2, 1));
		data.rekeyProfile(cleric, e.getUuid());
		check(akru.villagers.villager.DutyLife.workplace(v, cleric.profession, e.getBlockPos()) == healer, "the healer's is the cleric's place of work");
		BlockPos to = akru.villagers.villager.DutyLife.perform(world, e, cleric, data, v, akru.villagers.villager.Duties.Duty.WORK, healer);
		int[] c = healer.centre();
		check(to != null && Math.abs(to.getX() - c[0]) <= healer.width / 2 + 1 && Math.abs(to.getZ() - c[2]) <= healer.depth / 2 + 1,
				"off to work inside it: " + to);
		// vanilla's own wanderings would take them elsewhere; the duty keeps them to it
		akru.villagers.villager.DutyLife.steer(world, e, to);
		e.getBrain().remember(net.minecraft.entity.ai.brain.MemoryModuleType.WALK_TARGET,
				new net.minecraft.entity.ai.brain.WalkTarget(ctx.getAbsolutePos(new BlockPos(0, 2, 17)), 0.5f, 1));
		check(akru.villagers.villager.DutyLife.keep(e), "led off, and set back on the way");
		var walk = e.getBrain().getOptionalRegisteredMemory(net.minecraft.entity.ai.brain.MemoryModuleType.WALK_TARGET);
		check(walk.isPresent() && walk.get().getLookTarget().getBlockPos().equals(to), "on the way to work again");
		check(!akru.villagers.villager.DutyLife.keep(e), "and left be while on it");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_market", tickLimit = 100)
	public void aFarmerTakesBreadToMarketAndATeacherGoesToSchool(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 2, people, "minecraft:farmer", "minecraft:librarian");
		SocietyLife.found(data, v);
		v.center = ctx.getAbsolutePos(new BlockPos(9, 2, 9));
		Building stall = VillageLife.build(world, data, v, BuildingKind.MARKET_STALL, data.calendar.now(), 0, 8);
		check(stall != null, "room for a stall");
		VillagerProfile farmer = people.get(0);
		VillagerEntity e = (VillagerEntity) world.getEntity(farmer.entityUuid);
		farmer.profession = "minecraft:farmer";
		var to = akru.villagers.villager.DutyLife.perform(world, e, farmer, data, v, akru.villagers.villager.Duties.Duty.MARKET, null);
		int[] door = stall.door();
		check(to != null && to.getX() == door[0] && to.getZ() == door[2], "off to the stall: " + to);
		check(e.getMainHandStack().isOf(Items.BREAD), "carrying bread: " + e.getMainHandStack());
		e.refreshPositionAndAngles(door[0] + 0.5, door[1], door[2] + 0.5, 0, 0);
		check(akru.villagers.villager.DutyLife.perform(world, e, farmer, data, v, akru.villagers.villager.Duties.Duty.MARKET, null) == null, "arrived");
		check(e.getMainHandStack().isOf(Items.EMERALD), "sold it for an emerald: " + e.getMainHandStack());
		check(farmer.soldDay == VillageLife.dayIndex(data.calendar.now()), "and won't go again today");
		akru.villagers.villager.DutyLife.off(e, farmer);
		check(e.getMainHandStack().isEmpty(), "puts it away when off duty");
		// the teacher keeps the school
		Building school = VillageLife.build(world, data, v, BuildingKind.SCHOOL, data.calendar.now(), 0, 8);
		check(school != null, "room for a school");
		// (the teacher comes in once the school is up: anyone standing where it goes is moved out of the way, maybe off the plot)
		VillagerEntity te = ctx.spawnEntity(net.minecraft.entity.EntityType.VILLAGER, new BlockPos(1, 2, 1));
		VillagerProfile teacher = VillagerTracker.process(world, te, data);
		teacher.villageId = v.id;
		teacher.profession = "minecraft:librarian";
		v.members.add(teacher.profileId);
		var place = v.society.establishments.stream().filter(x -> x.key.equals(school.establishment)).findFirst().orElseThrow();
		place.keeper = new Ref(teacher.profileId.toString(), teacher.displayName());
		var where = akru.villagers.villager.DutyLife.perform(world, te, teacher, data, v, akru.villagers.villager.Duties.Duty.KEEP, school);
		check(where != null && school.contains(where.getX(), where.getY(), where.getZ()), "the teacher heads into the school: " + where);
		BlockPos lectern = akru.villagers.village.WorkLife.find(world, school, Blocks.LECTERN);
		check(lectern != null && where.getManhattanDistance(lectern) == 1, "to the front of the class, by the lectern: " + where + " " + lectern);
		check(te.getMainHandStack().isEmpty(), "with nothing in hand");
		// and a child takes their seat
		VillagerEntity kid = ctx.spawnEntity(net.minecraft.entity.EntityType.VILLAGER, new BlockPos(9, 2, 9));
		kid.setBaby(true);
		VillagerProfile kp = VillagerTracker.process(world, kid, data);
		var seat = akru.villagers.villager.DutyLife.perform(world, kid, kp, data, v, akru.villagers.villager.Duties.Duty.SCHOOL, null);
		check(seat != null && world.getBlockState(seat).getBlock() instanceof net.minecraft.block.StairsBlock, "off to a desk: " + seat);
		kid.refreshPositionAndAngles(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5, 0, 0);
		akru.villagers.villager.DutyLife.perform(world, kid, kp, data, v, akru.villagers.villager.Duties.Duty.SCHOOL, null);
		check(kid.hasVehicle(), "and sits down at it");
		akru.villagers.villager.DutyLife.perform(world, kid, kp, data, v, akru.villagers.villager.Duties.Duty.NONE, null);
		check(!kid.hasVehicle(), "and gets up when lessons are over");
		check(world.getEntitiesByClass(net.minecraft.entity.decoration.ArmorStandEntity.class, kid.getBoundingBox().expand(4),
				a -> a.getCommandTags().contains(akru.villagers.villager.DutyLife.SEAT)).isEmpty(), "leaving no seat behind");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_wall", tickLimit = 100)
	public void aWallGoesUpRoundTheVillageWithGatesWhereTheRoadsGoOut(TestContext ctx) {
		field(ctx);
		var world = ctx.getWorld();
		WorldData data = WorldData.get(world.getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		SocietyLife.found(data, v);
		v.economy = akru.villagers.village.economy.Economy.starting(20, 0.5);
		v.economy.add(akru.villagers.village.economy.Good.STONE, 100);
		v.economy.add(akru.villagers.village.economy.Good.WOOD, 100);
		for (int x = 0; x < 18; x++) {
			ctx.setBlockState(new BlockPos(x, 1, 7), Blocks.DIRT_PATH); // the road through the village
		}
		BlockPos lo = ctx.getAbsolutePos(new BlockPos(2, 1, 2));
		BlockPos hi = ctx.getAbsolutePos(new BlockPos(14, 1, 14));
		v.wall = new int[]{Math.min(lo.getX(), hi.getX()), Math.min(lo.getZ(), hi.getZ()), Math.max(lo.getX(), hi.getX()), Math.max(lo.getZ(), hi.getZ()), 0, 0};
		boolean palisade = akru.villagers.village.build.Walls.palisade(VillageLife.style(v));
		var now = data.calendar.now();
		ctx.runAtTick(20, () -> {
			double before = v.economy.stock(palisade ? akru.villagers.village.economy.Good.WOOD : akru.villagers.village.economy.Good.STONE);
			for (int day = 0; day < 4 && !akru.villagers.village.WallLife.finished(v); day++) {
				akru.villagers.village.WallLife.daily(world, v, 20, now);
			}
			check(akru.villagers.village.WallLife.finished(v), "the wall is finished: " + v.wall[4]);
			check(v.wall[5] == 2, "a gate each side where the road goes out: " + v.wall[5]);
			check(v.chronicle.stream().anyMatch(l -> l.contains("finished, with 2 gates")), "the chronicle tells of it");
			check(v.economy.stock(palisade ? akru.villagers.village.economy.Good.WOOD : akru.villagers.village.economy.Good.STONE) < before, "it cost the stores");
			// a corner tower, four high with a light; a stretch, three high; the road left open
			var corner = new BlockPos(v.wall[0], 0, v.wall[1]);
			int g = lo.getY() + 1;
			check(!world.getBlockState(corner.withY(g + 3)).isAir() && !world.getBlockState(corner.withY(g + 4)).isAir(), "a tower with a light at the corner");
			var stretch = new BlockPos(v.wall[0] + 1, g, v.wall[1]);
			check(!world.getBlockState(stretch).isAir() && !world.getBlockState(stretch.up(2)).isAir() && world.getBlockState(stretch.up(3)).isAir(), "a stretch three high");
			BlockPos gate = ctx.getAbsolutePos(new BlockPos(2, 2, 7));
			check(world.getBlockState(gate).isAir(), "the gate's open");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, batchId = "villagers_village_upgrade")
	public void aVillageDoingWellDoesItsHousesUp(TestContext ctx) {
		plot(ctx);
		WorldData data = WorldData.get(ctx.getWorld().getServer());
		List<VillagerProfile> people = new ArrayList<>();
		Village v = village(ctx, 1, people);
		SocietyLife.found(data, v);
		Building b = VillageLife.build(ctx.getWorld(), data, v, BuildingKind.HOUSE, data.calendar.now(), 0, 1);
		check(b != null, "there was room for a house");
		v.economy = akru.villagers.village.economy.Economy.starting(5, 0.5);
		v.economy.treasury = 200;
		check(akru.villagers.village.WallLife.upgrade(ctx.getWorld(), v, data.calendar.now()), "it was done up");
		check(b.level == 1 && v.economy.treasury < 200, "paid for, level " + b.level);
		int pots = 0;
		for (int x = b.x - 1; x <= b.x + b.width; x++) {
			for (int z = b.z - 1; z <= b.z + b.depth; z++) {
				if (ctx.getWorld().getBlockState(new BlockPos(x, b.y + 1, z)).getBlock() instanceof net.minecraft.block.FlowerPotBlock) {
					pots++;
				}
			}
		}
		check(pots >= 2, "flowers in pots along the front: " + pots);
		check(v.chronicle.stream().anyMatch(l -> l.contains("did up")), "the chronicle tells of it");
		ctx.complete();
	}
}
