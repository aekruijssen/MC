package akru.villagers.command;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.event.VillagersEvent;
import akru.villagers.core.season.SeasonService;
import akru.villagers.net.ViewKind;
import akru.villagers.net.VillagersNetworking;
import akru.villagers.net.Views;
import akru.villagers.village.Village;
import akru.villagers.villager.VillagerTracker;
import akru.villagers.world.WorldLife;
import akru.villagers.VillagersMain;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * /villagers inspect [villager]   open the villager screen (target or the one you're looking at)
 * /villagers village [id]         open the village screen (by id, or the one you're in)
 * /villagers list                 list recorded villages
 * /villagers world                open the world screen (regions, routes, relations, news)
 * /villagers date                 today's date and season
 * /villagers standing             your standing with every village that knows you
 * /villagers village build|banner|survey   (ops) civic buildings, the village banner, re-survey the land
 * /villagers edit here|<id> ...  (ops) change a village's stores, treasury, policies, values, project, name and relations
 * /villagers debug ...            (ops) ui (the debug screen), scan, advance calendar, show recent events; raid|caravan|war|peace <id> with the village you're in
 */
public final class VillagersCommand {
	private VillagersCommand() {
	}

	public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
		for (var civic : CivicCommand.build()) {
			dispatcher.register(CommandManager.literal("villagers").then(civic));
		}
		dispatcher.register(CommandManager.literal("villagers")
				.then(CommandManager.literal("inspect")
						.executes(ctx -> inspectLooking(ctx.getSource().getPlayerOrThrow()))
						.then(CommandManager.argument("villager", EntityArgumentType.entity())
								.executes(ctx -> inspect(ctx.getSource().getPlayerOrThrow(), EntityArgumentType.getEntity(ctx, "villager")))))
				.then(CommandManager.literal("village")
						.executes(ctx -> {
							VillagersNetworking.openView(ctx.getSource().getPlayerOrThrow(), ViewKind.VILLAGE_HERE, "");
							return 1;
						})
						.then(CommandManager.argument("id", IntegerArgumentType.integer(1))
								.executes(ctx -> {
									VillagersNetworking.openView(ctx.getSource().getPlayerOrThrow(), ViewKind.VILLAGE,
											String.valueOf(IntegerArgumentType.getInteger(ctx, "id")));
									return 1;
								}))
						.then(buildCommand())
						.then(CommandManager.literal("banner").requires(src -> src.hasPermissionLevel(2)).executes(VillagersCommand::banner))
						.then(CommandManager.literal("survey").requires(src -> src.hasPermissionLevel(2)).executes(VillagersCommand::survey)))
				.then(CommandManager.literal("list").executes(VillagersCommand::list))
				.then(CommandManager.literal("world").executes(ctx -> {
					VillagersNetworking.openView(ctx.getSource().getPlayerOrThrow(), ViewKind.WORLD, "");
					return 1;
				}))
				.then(StateCommand.build())
				.then(EditCommand.build())
				.then(CommandManager.literal("date").executes(VillagersCommand::date))
				.then(CommandManager.literal("standing").executes(VillagersCommand::standing))
				.then(CommandManager.literal("debug")
						.requires(src -> src.hasPermissionLevel(2))
						.then(CommandManager.literal("ui").executes(ctx -> {
							akru.villagers.net.DebugPanel.open(ctx.getSource().getPlayerOrThrow());
							return 1;
						}))
						.then(CommandManager.literal("scan").executes(ctx -> {
							VillagerTracker.queueAll(ctx.getSource().getServer());
							ctx.getSource().sendFeedback(() -> Text.literal("Queued all loaded villagers for an update."), false);
							return 1;
						}))
						.then(CommandManager.literal("advance")
								.then(CommandManager.argument("days", IntegerArgumentType.integer(1, 3650))
										.executes(VillagersCommand::advance)))
						.then(CommandManager.literal("events")
								.executes(ctx -> events(ctx, 10))
								.then(CommandManager.argument("count", IntegerArgumentType.integer(1, 100))
										.executes(ctx -> events(ctx, IntegerArgumentType.getInteger(ctx, "count")))))
						.then(worldDebug("raid", WorldLife.Debug.RAID))
						.then(worldDebug("caravan", WorldLife.Debug.CARAVAN))
						.then(worldDebug("war", WorldLife.Debug.WAR))
						.then(worldDebug("peace", WorldLife.Debug.PEACE))));
	}

	/** /villagers debug raid|caravan|war|peace <village id>: the other village does it to (or with) the one you're in. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<ServerCommandSource> worldDebug(String name, WorldLife.Debug what) {
		return CommandManager.literal(name).then(CommandManager.argument("other", IntegerArgumentType.integer(1)).executes(ctx -> {
			Village here = here(ctx);
			if (here == null) {
				return 0;
			}
			WorldData data = WorldData.get(ctx.getSource().getServer());
			Village other = data.village(IntegerArgumentType.getInteger(ctx, "other"));
			if (other == null || other.id == here.id) {
				ctx.getSource().sendError(Text.literal("Name another village by its id (see /villagers list)."));
				return 0;
			}
			String result = WorldLife.debug(ctx.getSource().getServer(), data, here, other, what);
			ctx.getSource().sendFeedback(() -> Text.literal(result), true);
			return 1;
		}));
	}

	/** Your standing with each village that knows you, best first. */
	private static int standing(CommandContext<ServerCommandSource> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
		WorldData data = WorldData.get(ctx.getSource().getServer());
		List<Text> lines = new ArrayList<>();
		List<Village> known = new ArrayList<>();
		for (Village v : data.villages()) {
			if (v.players.standing.containsKey(player.getUuidAsString()) || !akru.villagers.player.PlayerLife.feelings(data, v, player.getUuid()).isEmpty()) {
				known.add(v);
			}
		}
		known.sort((a, b) -> Double.compare(akru.villagers.player.PlayerLife.score(data, b, player.getUuid()),
				akru.villagers.player.PlayerLife.score(data, a, player.getUuid())));
		for (Village v : known) {
			double score = akru.villagers.player.PlayerLife.score(data, v, player.getUuid());
			var tier = akru.villagers.player.Reputation.Tier.of(score);
			Formatting colour = score >= 20 ? Formatting.GREEN : score <= -20 ? Formatting.RED : Formatting.GRAY;
			lines.add(Text.literal("#" + v.id + " " + v.name + ": ").formatted(Formatting.GOLD)
					.append(Text.literal(tier.displayName() + " (" + Math.round(score) + ")").formatted(colour)));
		}
		if (lines.isEmpty()) {
			ctx.getSource().sendFeedback(() -> Text.literal("No village knows you yet."), false);
			return 0;
		}
		lines.forEach(l -> ctx.getSource().sendFeedback(() -> l, false));
		return lines.size();
	}

	private static int inspectLooking(ServerPlayerEntity player) {
		Vec3d eye = player.getEyePos();
		Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(8.0));
		Box box = player.getBoundingBox().stretch(player.getRotationVec(1.0f).multiply(8.0)).expand(1.0);
		EntityHitResult hit = ProjectileUtil.raycast(player, eye, end, box, e -> e instanceof VillagerEntity, 64.0);
		if (hit == null) {
			player.sendMessage(Text.literal("Look at a villager, or use /villagers inspect <villager>.").formatted(Formatting.GRAY), false);
			return 0;
		}
		return inspect(player, hit.getEntity());
	}

	private static int inspect(ServerPlayerEntity player, Entity entity) {
		if (!(entity instanceof VillagerEntity)) {
			player.sendMessage(Text.literal("That isn't a villager.").formatted(Formatting.GRAY), false);
			return 0;
		}
		VillagersNetworking.openView(player, ViewKind.VILLAGER_ENTITY, String.valueOf(entity.getId()));
		return 1;
	}

	/** The village the command's player is standing in, or an error. */
	private static Village here(CommandContext<ServerCommandSource> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
		WorldData data = WorldData.get(ctx.getSource().getServer());
		Village v = akru.villagers.village.VillageDetector.nearest(data, player.getServerWorld().getRegistryKey().getValue().toString(), player.getBlockPos(),
				VillagersConfig.get().villageRadius);
		if (v == null) {
			ctx.getSource().sendError(Text.literal("You're not in a recorded village."));
		}
		return v;
	}

	/** /villagers village build <kind> [again]: one per kind for civic buildings unless "again"; houses and stalls can repeat. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<ServerCommandSource> buildCommand() {
		var root = CommandManager.literal("build").requires(src -> src.hasPermissionLevel(2));
		for (akru.villagers.village.build.BuildingKind kind : akru.villagers.village.build.BuildingKind.values()) {
			root.then(CommandManager.literal(kind.id())
					.executes(ctx -> build(ctx, kind, false))
					.then(CommandManager.literal("again").executes(ctx -> build(ctx, kind, true))));
		}
		return root;
	}

	/** Kinds a village normally has only one of. */
	static boolean unique(akru.villagers.village.build.BuildingKind kind) {
		return kind != akru.villagers.village.build.BuildingKind.HOUSE && kind != akru.villagers.village.build.BuildingKind.MARKET_STALL
				&& kind != akru.villagers.village.build.BuildingKind.GARDEN && !akru.villagers.village.build.Farms.farm(kind);
	}

	private static int build(CommandContext<ServerCommandSource> ctx, akru.villagers.village.build.BuildingKind kind, boolean again)
			throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		Village v = here(ctx);
		if (v == null) {
			return 0;
		}
		var existing = v.building(kind);
		if (existing != null && unique(kind) && !again) {
			ctx.getSource().sendError(Text.literal(v.name + " already has a " + kind.displayName().toLowerCase() + " at " + existing.x + " " + existing.y + " "
					+ existing.z + ". Add 'again' to build another."));
			return 0;
		}
		WorldData data = WorldData.get(ctx.getSource().getServer());
		var b = akru.villagers.village.VillageLife.build(ctx.getSource().getPlayerOrThrow().getServerWorld(), data, v, kind, data.calendar.now());
		if (b == null) {
			ctx.getSource().sendError(Text.literal(kind.waterside()
					? "No free stretch of shore for a " + kind.displayName().toLowerCase() + " within " + akru.villagers.village.build.SiteFinder.MAX_SHORE_DISTANCE + " blocks of the centre of "
							+ v.name + " (it needs clear, low ground at the water's edge, with open water in front"
							+ (kind == akru.villagers.village.build.BuildingKind.PORT ? ": a port needs a wide bay, about 13 across and 17 out" : "") + ")."
					: "No free land for a " + kind.displayName().toLowerCase() + " within " + akru.villagers.village.build.Layout.MAX_REACH
							+ " blocks of the centre of " + v.name + " (the land there may not be loaded, or it's all built on, water, or cliffs)."));
			return 0;
		}
		ctx.getSource().sendFeedback(() -> Text.literal("Built a " + kind.displayName().toLowerCase() + " in " + v.name + " at " + b.x + " " + b.y + " " + b.z + "."), true);
		return 1;
	}

	private static int banner(CommandContext<ServerCommandSource> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		Village v = here(ctx);
		if (v == null) {
			return 0;
		}
		if (v.heraldry == null) {
			v.heraldry = akru.villagers.village.VillageLife.arms(v, ctx.getSource().getServer().getOverworld().getSeed());
		}
		var stack = akru.villagers.village.build.Builder.bannerItem(v.heraldry);
		stack.setCustomName(Text.literal("Arms of " + v.name));
		ctx.getSource().getPlayerOrThrow().giveItemStack(stack);
		ctx.getSource().sendFeedback(() -> Text.literal("The arms of " + v.name + ": " + v.heraldry.blazon + "."), false);
		return 1;
	}

	private static int survey(CommandContext<ServerCommandSource> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		Village v = here(ctx);
		if (v == null) {
			return 0;
		}
		var e = akru.villagers.village.environment.EnvironmentSampler.survey(ctx.getSource().getPlayerOrThrow().getServerWorld(), v.center);
		if (e == null) {
			ctx.getSource().sendError(Text.literal("Too little of the land around " + v.name + " is loaded to survey it."));
			return 0;
		}
		v.environment = e;
		WorldData.get(ctx.getSource().getServer()).markDirty();
		ctx.getSource().sendFeedback(() -> Text.literal(v.name + ": " + e.describe() + ".").formatted(Formatting.GOLD), false);
		return 1;
	}

	private static int list(CommandContext<ServerCommandSource> ctx) {
		WorldData data = WorldData.get(ctx.getSource().getServer());
		if (data.villages().isEmpty()) {
			ctx.getSource().sendFeedback(() -> Text.literal("No villages recorded yet."), false);
			return 0;
		}
		List<Text> lines = new ArrayList<>();
		for (Village v : data.villages()) {
			long living = v.members.stream().map(data::profile).filter(p -> p != null && p.isAlive()).count();
			lines.add(Text.literal("#" + v.id + " " + v.name).formatted(Formatting.GOLD)
					.append(Text.literal("  pop " + living + "  ·  " + v.center.toShortString() + "  ·  " + Views.prettyId(v.dimension)).formatted(Formatting.GRAY)));
		}
		for (Text line : lines) {
			ctx.getSource().sendFeedback(() -> line, false);
		}
		return lines.size();
	}

	private static int date(CommandContext<ServerCommandSource> ctx) {
		var server = ctx.getSource().getServer();
		WorldData data = WorldData.get(server);
		CalendarInstant now = data.calendar.now();
		boolean serene = SeasonService.isSereneSeasonsActive(server.getOverworld());
		int len = SeasonService.seasonLength(server.getOverworld());
		ctx.getSource().sendFeedback(() -> Text.literal(Views.date(now) + "  ").formatted(Formatting.GOLD)
				.append(Text.literal(Views.dateLong(now) + " · day " + now.day() + " of " + len
						+ (serene ? " (seasons by Serene Seasons)" : "")).formatted(Formatting.GRAY)), false);
		return 1;
	}

	private static int advance(CommandContext<ServerCommandSource> ctx) {
		var server = ctx.getSource().getServer();
		if (SeasonService.isSereneSeasonsActive(server.getOverworld())) {
			ctx.getSource().sendError(Text.literal("Serene Seasons controls the date. Change the season with Serene Seasons' own commands."));
			return 0;
		}
		int days = IntegerArgumentType.getInteger(ctx, "days");
		WorldData data = WorldData.get(server);
		data.calendar.advanceDays(days, VillagersConfig.get().seasonLengthDays, VillagersMain.calendarListener(server, data));
		data.markDirty();
		ctx.getSource().sendFeedback(() -> Text.literal("Calendar advanced " + days + " days to " + Views.date(data.calendar.now()) + "."), true);
		return 1;
	}

	private static int events(CommandContext<ServerCommandSource> ctx, int count) {
		WorldData data = WorldData.get(ctx.getSource().getServer());
		List<VillagersEvent> all = new ArrayList<>(data.events());
		int from = Math.max(0, all.size() - count);
		for (VillagersEvent e : all.subList(from, all.size())) {
			ctx.getSource().sendFeedback(() -> Text.literal(Views.date(e.when()) + " ").formatted(Formatting.GOLD)
					.append(Text.literal(e.text()).formatted(Formatting.WHITE)), false);
		}
		if (all.isEmpty()) {
			ctx.getSource().sendFeedback(() -> Text.literal("No events recorded yet."), false);
		}
		return all.size() - from;
	}

}
