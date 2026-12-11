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
		check(p.storesMeals >= 2.9f, "everyone has meals waiting: " + p.storesMeals);
		String meal = VillageLife.mealFromStores(v, p, new Random(1));
		check(meal != null && p.storesMeals < 2.9f, "a hungry villager eats from the stores");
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
}
