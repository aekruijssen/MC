package akru.villagers.command;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.net.Views;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.VillageDetector;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Governance;
import akru.villagers.world.Relation;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * (ops) /villagers edit here|&lt;id&gt; ...: change a village's data directly, for testing and for
 * setting up a story.
 * <pre>
 *   stock                                  show the stores
 *   stock &lt;good|all&gt; set|add|take &lt;n&gt;
 *   food &lt;days&gt;                            food to last this many days
 *   treasury set|add|take &lt;n&gt;              emeralds
 *   policy &lt;policy&gt; &lt;0-100&gt;
 *   value &lt;value&gt; &lt;0-100&gt;                 how much the village cares about it
 *   project start &lt;kind&gt; | finish | cancel
 *   relation &lt;id&gt;                          show how they stand
 *   relation &lt;id&gt; opinion &lt;-100..100&gt; | trust &lt;0..100&gt; | status &lt;status&gt;
 *   relation &lt;id&gt; treaty add|remove &lt;treaty&gt; | truce end | know
 *   rename &lt;name&gt;
 * </pre>
 */
public final class EditCommand {
	private EditCommand() {
	}

	/** Finds the village an edit is about. */
	private interface Target {
		Village get(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException;
	}

	/** One edit: returns the lines to show the op. */
	private interface Edit {
		List<String> run(CommandContext<ServerCommandSource> ctx, WorldData data, Village v) throws CommandSyntaxException;
	}

	public static LiteralArgumentBuilder<ServerCommandSource> build() {
		Target here = ctx -> {
			ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
			WorldData data = WorldData.get(ctx.getSource().getServer());
			Village v = VillageDetector.nearest(data, player.getServerWorld().getRegistryKey().getValue().toString(), player.getBlockPos(),
					VillagersConfig.get().villageRadius);
			if (v == null) {
				throw new IllegalArgumentException("You're not in a recorded village; name one by its id (see /villagers list).");
			}
			return v;
		};
		Target byId = ctx -> {
			Village v = WorldData.get(ctx.getSource().getServer()).village(IntegerArgumentType.getInteger(ctx, "village"));
			if (v == null) {
				throw new IllegalArgumentException("No village with that id (see /villagers list).");
			}
			return v;
		};
		return CommandManager.literal("edit").requires(src -> src.hasPermissionLevel(2))
				.then(villager())
				.then(edits(CommandManager.literal("here"), here))
				.then(edits(CommandManager.argument("village", IntegerArgumentType.integer(1)), byId));
	}

	private static <T extends ArgumentBuilder<ServerCommandSource, T>> T edits(T root, Target target) {
		// stores
		var stock = CommandManager.literal("stock").executes(run(target, (ctx, d, v) -> VillageEdits.stores(v.economy)));
		var good = CommandManager.argument("good", StringArgumentType.word()).suggests(suggest(Good.class, "all"));
		for (VillageEdits.Op op : VillageEdits.Op.values()) {
			good.then(CommandManager.literal(op.name().toLowerCase(Locale.ROOT))
					.then(CommandManager.argument("amount", DoubleArgumentType.doubleArg(0, 1_000_000)).executes(run(target, (ctx, d, v) -> {
						String g = StringArgumentType.getString(ctx, "good");
						double amount = DoubleArgumentType.getDouble(ctx, "amount");
						return List.of(g.equalsIgnoreCase("all") ? VillageEdits.stockAll(v.economy, op, amount)
								: VillageEdits.stock(v.economy, parse(Good.class, g), op, amount));
					}))));
		}
		root.then(stock.then(good));
		root.then(CommandManager.literal("food").then(CommandManager.argument("days", DoubleArgumentType.doubleArg(0, 999))
				.executes(run(target, (ctx, d, v) -> List.of(VillageEdits.foodDays(v.economy, DoubleArgumentType.getDouble(ctx, "days")))))));
		var treasury = CommandManager.literal("treasury").executes(run(target, (ctx, d, v) -> List.of(VillageEdits.treasury(v.economy, VillageEdits.Op.ADD, 0))));
		for (VillageEdits.Op op : VillageEdits.Op.values()) {
			treasury.then(CommandManager.literal(op.name().toLowerCase(Locale.ROOT))
					.then(CommandManager.argument("amount", DoubleArgumentType.doubleArg(0, 1_000_000)).executes(run(target,
							(ctx, d, v) -> List.of(VillageEdits.treasury(v.economy, op, DoubleArgumentType.getDouble(ctx, "amount")))))));
		}
		root.then(treasury);

		// society
		root.then(CommandManager.literal("policy").then(CommandManager.argument("policy", StringArgumentType.word()).suggests(suggest(Governance.Policy.class))
				.then(CommandManager.argument("level", FloatArgumentType.floatArg(0, 100)).executes(run(target, (ctx, d, v) ->
						List.of(VillageEdits.policy(society(v).governance, parse(Governance.Policy.class, StringArgumentType.getString(ctx, "policy")),
								FloatArgumentType.getFloat(ctx, "level"))))))));
		root.then(CommandManager.literal("value").then(CommandManager.argument("value", StringArgumentType.word()).suggests(suggest(CultureValue.class))
				.then(CommandManager.argument("level", FloatArgumentType.floatArg(0, 100)).executes(run(target, (ctx, d, v) ->
						List.of(VillageEdits.value(society(v).customs, parse(CultureValue.class, StringArgumentType.getString(ctx, "value")),
								FloatArgumentType.getFloat(ctx, "level") / 100f)))))));
		root.then(CommandManager.literal("rename").then(CommandManager.argument("name", StringArgumentType.greedyString()).executes(run(target, (ctx, d, v) -> {
			String name = StringArgumentType.getString(ctx, "name").trim();
			if (name.isEmpty() || name.length() > 40) {
				throw new IllegalArgumentException("A name of 1 to 40 characters, please.");
			}
			String old = v.name;
			v.name = name;
			v.addChronicle(Views.date(d.calendar.now()) + "  " + old + " took the name " + name + ".");
			return List.of(old + " is now called " + name + ".");
		}))));

		// players
		root.then(CommandManager.literal("standing").then(CommandManager.argument("player", StringArgumentType.word()).suggests(PLAYERS)
				.then(CommandManager.argument("level", FloatArgumentType.floatArg(-100, 100)).executes(run(target, (ctx, d, v) -> {
					String name = StringArgumentType.getString(ctx, "player");
					java.util.UUID id = playerId(ctx, d, name);
					var s = v.players.of(id.toString(), name);
					return List.of(VillageEdits.standing(s, akru.villagers.player.PlayerLife.today(d), Views.date(d.calendar.now()),
							FloatArgumentType.getFloat(ctx, "level"), akru.villagers.player.PlayerLife.feelings(d, v, id),
							akru.villagers.player.PlayerLife.belonging(d, v, id)));
				})))));
		root.then(CommandManager.literal("requests").executes(run(target, (ctx, d, v) -> VillageEdits.requests(v.players.quests)))
				.then(CommandManager.literal("post").executes(run(target, (ctx, d, v) -> {
					if (v.economy == null) {
						throw new IllegalArgumentException(v.name + " has no stores yet (its economy starts on its first day).");
					}
					v.players.planned = -1000;
					akru.villagers.player.PlayerLife.requests(ctx.getSource().getServer(), d, v);
					return VillageEdits.requests(v.players.quests);
				})))
				.then(CommandManager.literal("clear").executes(run(target, (ctx, d, v) -> {
					int n = v.players.quests.size();
					v.players.quests.clear();
					return List.of("Took down " + n + " request" + (n == 1 ? "" : "s") + ".");
				}))));

		root.then(CommandManager.literal("citizen").then(CommandManager.argument("player", StringArgumentType.word()).suggests(PLAYERS)
				.then(CommandManager.literal("add").executes(run(target, (ctx, d, v) -> {
					String name = StringArgumentType.getString(ctx, "player");
					java.util.UUID id = playerId(ctx, d, name);
					akru.villagers.player.CivicLife.leave(d, id, "left to join " + v.name);
					v.players.citizens.put(id.toString(), new akru.villagers.player.VillagePlayers.Citizen(name, Views.date(d.calendar.now())));
					v.addChronicle(Views.date(d.calendar.now()) + "  " + name + " became a citizen of " + v.name + ".");
					return List.of(name + " is a citizen of " + v.name + " now.");
				})))
				.then(CommandManager.literal("remove").executes(run(target, (ctx, d, v) -> {
					String name = StringArgumentType.getString(ctx, "player");
					java.util.UUID id = playerId(ctx, d, name);
					if (!v.players.citizens.containsKey(id.toString())) {
						throw new IllegalArgumentException(name + " isn't a citizen of " + v.name + ".");
					}
					akru.villagers.player.CivicLife.leave(d, id, "was struck off the roll of citizens");
					return List.of(name + " is no longer a citizen of " + v.name + ".");
				})))));
		root.then(CommandManager.literal("election")
				.then(CommandManager.literal("open").executes(run(target, (ctx, d, v) -> {
					var g = mayoral(v);
					if (g.nextElection == null) {
						g.nextElection = Views.date(d.calendar.now().plusSeasons((double) akru.villagers.player.Ballot.NOTICE_DAYS / d.calendar.now().seasonLength()));
					}
					var b = akru.villagers.player.CivicLife.open(d, v, d.calendar.now(), new java.util.Random());
					return List.of("The election on " + b.date + ": " + String.join(", ", b.candidates.stream().map(c -> c.name).toList()) + ".");
				})))
				.then(CommandManager.literal("hold").executes(run(target, (ctx, d, v) -> {
					mayoral(v);
					var now = d.calendar.now();
					String today = Views.date(now);
					List<String> lines = new java.util.ArrayList<>();
					akru.villagers.village.SocietyLife.holdElection(d, v, v.society, akru.villagers.village.SocietyUpkeep.adults(d, v, now), now, today,
							new java.util.Random(), lines);
					lines.forEach(l -> v.addChronicle(today + "  " + l));
					return lines.isEmpty() ? List.of("Nobody stood.") : lines;
				}))));
		root.then(CommandManager.literal("government").then(CommandManager.argument("type", StringArgumentType.word())
				.suggests(suggest(akru.villagers.village.society.GovernmentType.class)).executes(run(target, (ctx, d, v) -> {
					var type = parse(akru.villagers.village.society.GovernmentType.class, StringArgumentType.getString(ctx, "type"));
					var g = society(v).governance;
					var old = g.type;
					g.type = type;
					g.leaderTitle = akru.villagers.content.CultureRegistry.get(v.cultureId).society().leaderTitle(type);
					g.termYears = type == akru.villagers.village.society.GovernmentType.ELECTED_MAYOR ? Math.max(2, g.termYears) : 0;
					g.nextElection = null;
					v.players.ballot = null;
					v.addChronicle(Views.date(d.calendar.now()) + "  " + v.name + " turned from " + old.displayName().toLowerCase() + " to "
							+ type.displayName().toLowerCase() + ".");
					return List.of(v.name + " is led by " + type.displayName().toLowerCase() + " now (" + g.title() + "). The current leader stays until the office falls vacant"
							+ (type == akru.villagers.village.society.GovernmentType.ELECTED_MAYOR ? " or an election is held." : "."));
				}))));

		// justice
		root.then(CommandManager.literal("justice").executes(run(target, (ctx, d, v) -> {
			List<String> out = new java.util.ArrayList<>();
			v.justice.wanted.forEach((id, w) -> out.add(w.name + ": " + (w.outlaw ? "outlaw, " : "") + w.owed + " owed, " + w.priors + " sentence"
					+ (w.priors == 1 ? "" : "s") + "."));
			int n = v.justice.cases.size();
			v.justice.cases.subList(Math.max(0, n - 5), n).forEach(out::add);
			return out.isEmpty() ? List.of("No cases.") : out;
		})).then(CommandManager.argument("player", StringArgumentType.word()).suggests(PLAYERS)
				.then(CommandManager.literal("pardon").executes(run(target, (ctx, d, v) -> {
					String name = StringArgumentType.getString(ctx, "player");
					var w = v.justice.of(playerId(ctx, d, name).toString());
					if (w == null) {
						throw new IllegalArgumentException(v.name + " holds nothing against " + name + ".");
					}
					w.owed = 0;
					w.outlaw = false;
					v.justice.addCase(Views.date(d.calendar.now()) + "  " + w.name + " was pardoned.");
					return List.of(name + " owes " + v.name + " nothing now, and is no outlaw.");
				})))
				.then(CommandManager.literal("charge").then(CommandManager.argument("offence", StringArgumentType.word())
						.suggests(suggest(akru.villagers.village.justice.Justice.Offence.class)).executes(run(target, (ctx, d, v) -> {
							String name = StringArgumentType.getString(ctx, "player");
							var o = parse(akru.villagers.village.justice.Justice.Offence.class, StringArgumentType.getString(ctx, "offence"));
							var s = akru.villagers.village.justice.JusticeLife.offence(ctx.getSource().getServer(), d, v, playerId(ctx, d, name), name, o,
									"charged by an op");
							return List.of(s == null ? name + " was already charged with that today." : name + ": " + s.text());
						}))))));

		// disasters
		var disaster = CommandManager.literal("disaster").executes(run(target, (ctx, d, v) -> {
			long today = VillageLife.dayIndex(d.calendar.now());
			List<String> out = new java.util.ArrayList<>();
			v.disasters.forEach(x -> out.add(akru.villagers.village.disaster.DisasterLife.describe(x, today) + "."));
			return out.isEmpty() ? List.of("No troubles.") : out;
		}));
		var kind = CommandManager.argument("kind", StringArgumentType.word()).suggests(suggest(akru.villagers.village.disaster.Disaster.Kind.class));
		kind.executes(run(target, strike(60f)));
		kind.then(CommandManager.argument("severity", FloatArgumentType.floatArg(5, 100)).executes(run(target, strike(null))));
		disaster.then(CommandManager.literal("strike").then(kind));
		disaster.then(CommandManager.literal("end").executes(run(target, (ctx, d, v) -> {
			int n = v.disasters.size();
			v.disasters.clear();
			v.addChronicle(Views.date(d.calendar.now()) + "  The village's troubles passed.");
			return List.of("Ended " + n + " disaster" + (n == 1 ? "" : "s") + ".");
		})));
		root.then(disaster);
		// roads: see what's planned, plan now, or lay some at once
		var roads = CommandManager.literal("roads").executes(run(target, (ctx, d, v) -> List.of(roadState(v))));
		roads.then(CommandManager.literal("plan").executes(run(target, (ctx, d, v) -> {
			var world = ctx.getSource().getServer().getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD,
					new net.minecraft.util.Identifier(v.dimension)));
			if (world == null) {
				throw new IllegalArgumentException("That village's world isn't loaded.");
			}
			akru.villagers.village.RoadLife.plan(world, d, v);
			return List.of(roadState(v), "Trails to other villages are found in the background; they're shared out in a second or two.");
		})));
		roads.then(CommandManager.literal("lay").then(CommandManager.argument("steps", IntegerArgumentType.integer(1, 2000)).executes(run(target, (ctx, d, v) -> {
			var world = ctx.getSource().getServer().getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD,
					new net.minecraft.util.Identifier(v.dimension)));
			int n = IntegerArgumentType.getInteger(ctx, "steps");
			int laid = 0;
			for (int i = 0; i < n && world != null && v.roads.busy(); i++) {
				var step = v.roads.next();
				var r = akru.villagers.village.RoadLife.lay(world, v, step);
				if (r == akru.villagers.village.RoadLife.Result.WAIT) {
					break;
				}
				v.roads.done(r == akru.villagers.village.RoadLife.Result.LAID);
				if (r == akru.villagers.village.RoadLife.Result.JOINED) {
					v.roads.joined(step.road);
				}
				laid += r == akru.villagers.village.RoadLife.Result.LAID ? 1 : 0;
			}
			if (world != null && laid < n) {
				laid += akru.villagers.village.RoadLife.crew(world, v, n - laid, true);
			}
			return List.of("Laid " + laid + " (" + roadState(v) + ").");
		}))));
		root.then(roads);
		// traffic: send someone along the way to or from another village
		var traffic = CommandManager.literal("traffic");
		for (akru.villagers.world.Traffic.Kind tk : akru.villagers.world.Traffic.Kind.values()) {
			for (String way : new String[]{"in", "out"}) {
				traffic.then(CommandManager.literal(tk.name().toLowerCase()).then(CommandManager.literal(way)
						.then(CommandManager.argument("other", IntegerArgumentType.integer(0)).executes(run(target, (ctx, d, v) -> {
							Village o = other(ctx, d, v);
							var world = ctx.getSource().getServer().getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD,
									new net.minecraft.util.Identifier(v.dimension)));
							var t = world == null ? null : akru.villagers.world.TrafficLife.spawn(world, v, o, tk, way.equals("out"));
							if (t == null) {
								throw new IllegalArgumentException(tk == akru.villagers.world.Traffic.Kind.BOAT
										? "No open water near " + v.name + " toward " + o.name + " (loaded, and out to sea that way)."
										: "No loaded ground on the way between " + v.name + " and " + o.name + ".");
							}
							return List.of(t.getName().getString() + " at " + t.getBlockPos().toShortString() + ".");
						})))));
			}
		}
		root.then(traffic);

		// projects
		root.then(CommandManager.literal("project")
				.then(CommandManager.literal("start").then(CommandManager.argument("kind", StringArgumentType.word()).suggests(suggest(BuildingKind.class))
						.executes(run(target, (ctx, d, v) -> List.of(VillageEdits.startProject(v.project,
								parse(BuildingKind.class, StringArgumentType.getString(ctx, "kind")), Views.date(d.calendar.now()), p -> v.project = p))))))
				.then(CommandManager.literal("finish").executes(run(target, (ctx, d, v) -> List.of(VillageEdits.finishProject(v.project)))))
				.then(CommandManager.literal("cancel").executes(run(target, (ctx, d, v) ->
						List.of(VillageEdits.cancelProject(v.project, v.economy, () -> v.project = null))))));

		// relations with another village
		var other = CommandManager.argument("other", IntegerArgumentType.integer(1))
				.executes(run(target, (ctx, d, v) -> VillageEdits.describe(d.world, v.id, other(ctx, d, v).id)));
		other.then(CommandManager.literal("opinion").then(CommandManager.argument("level", FloatArgumentType.floatArg(-100, 100)).executes(run(target,
				(ctx, d, v) -> List.of(VillageEdits.opinion(d.world, v.id, other(ctx, d, v).id, FloatArgumentType.getFloat(ctx, "level"), Views.date(d.calendar.now())))))));
		other.then(CommandManager.literal("trust").then(CommandManager.argument("level", FloatArgumentType.floatArg(0, 100)).executes(run(target,
				(ctx, d, v) -> List.of(VillageEdits.trust(d.world, v.id, other(ctx, d, v).id, FloatArgumentType.getFloat(ctx, "level"), Views.date(d.calendar.now())))))));
		other.then(CommandManager.literal("status").then(CommandManager.argument("status", StringArgumentType.word()).suggests(suggest(Relation.Status.class))
				.executes(run(target, (ctx, d, v) -> List.of(VillageEdits.status(d.world, v.id, other(ctx, d, v).id,
						parse(Relation.Status.class, StringArgumentType.getString(ctx, "status")), Views.date(d.calendar.now())))))));
		for (boolean add : new boolean[]{true, false}) {
			other.then(CommandManager.literal("treaty").then(CommandManager.literal(add ? "add" : "remove")
					.then(CommandManager.argument("treaty", StringArgumentType.word()).suggests(suggest(Relation.Treaty.class))
							.executes(run(target, (ctx, d, v) -> List.of(VillageEdits.treaty(d.world, v.id, other(ctx, d, v).id,
									parse(Relation.Treaty.class, StringArgumentType.getString(ctx, "treaty")), add, Views.date(d.calendar.now()))))))));
		}
		other.then(CommandManager.literal("truce").then(CommandManager.literal("end")
				.executes(run(target, (ctx, d, v) -> List.of(VillageEdits.endTruce(d.world, v.id, other(ctx, d, v).id))))));
		other.then(CommandManager.literal("know")
				.executes(run(target, (ctx, d, v) -> List.of(VillageEdits.know(d.world, v.id, other(ctx, d, v).id, Views.date(d.calendar.now()))))));
		root.then(CommandManager.literal("relation").then(other));
		return root;
	}

	/** One villager edit: returns the lines to show the op. */
	private interface VillagerEdit {
		List<String> run(CommandContext<ServerCommandSource> ctx, akru.villagers.villager.VillagerProfile p);
	}

	/** /villagers edit villager &lt;profile id&gt; show | need &lt;need&gt; &lt;0-100&gt; | skill &lt;skill&gt; &lt;0-100&gt; | personality &lt;axis&gt; &lt;-100..100&gt; | name &lt;name&gt; */
	private static LiteralArgumentBuilder<ServerCommandSource> villager() {
		var who = CommandManager.argument("profile", StringArgumentType.word());
		who.then(CommandManager.literal("show").executes(villagerRun((ctx, p) -> VillagerEdits.show(p))));
		who.then(CommandManager.literal("need").then(CommandManager.argument("need", StringArgumentType.word())
				.suggests(suggest(akru.villagers.villager.needs.Need.class))
				.then(CommandManager.argument("level", FloatArgumentType.floatArg(0, 100)).executes(villagerRun((ctx, p) -> List.of(VillagerEdits.need(p,
						parse(akru.villagers.villager.needs.Need.class, StringArgumentType.getString(ctx, "need")), FloatArgumentType.getFloat(ctx, "level"))))))));
		who.then(CommandManager.literal("skill").then(CommandManager.argument("skill", StringArgumentType.word())
				.suggests(suggest(akru.villagers.villager.skills.Skill.class))
				.then(CommandManager.argument("level", FloatArgumentType.floatArg(0, 100)).executes(villagerRun((ctx, p) -> List.of(VillagerEdits.skill(p,
						parse(akru.villagers.villager.skills.Skill.class, StringArgumentType.getString(ctx, "skill")), FloatArgumentType.getFloat(ctx, "level"))))))));
		who.then(CommandManager.literal("personality").then(CommandManager.argument("axis", StringArgumentType.word())
				.suggests(suggest(akru.villagers.villager.personality.Axis.class))
				.then(CommandManager.argument("level", FloatArgumentType.floatArg(-100, 100)).executes(villagerRun((ctx, p) -> List.of(VillagerEdits.personality(p,
						parse(akru.villagers.villager.personality.Axis.class, StringArgumentType.getString(ctx, "axis")), FloatArgumentType.getFloat(ctx, "level"))))))));
		who.then(CommandManager.literal("name").then(CommandManager.argument("name", StringArgumentType.greedyString())
				.executes(villagerRun((ctx, p) -> List.of(VillagerEdits.name(p, StringArgumentType.getString(ctx, "name")))))));
		return CommandManager.literal("villager").then(who);
	}

	private static com.mojang.brigadier.Command<ServerCommandSource> villagerRun(VillagerEdit edit) {
		return ctx -> {
			WorldData data = WorldData.get(ctx.getSource().getServer());
			try {
				java.util.UUID id;
				try {
					id = java.util.UUID.fromString(StringArgumentType.getString(ctx, "profile"));
				} catch (IllegalArgumentException e) {
					throw new IllegalArgumentException("That isn't a villager's profile id.");
				}
				akru.villagers.villager.VillagerProfile p = data.profile(id);
				if (p == null) {
					throw new IllegalArgumentException("No villager with that profile id.");
				}
				List<String> lines = edit.run(ctx, p);
				data.markDirty();
				for (String line : lines) {
					ctx.getSource().sendFeedback(() -> Text.literal(line), true);
				}
				return 1;
			} catch (IllegalArgumentException e) {
				ctx.getSource().sendError(Text.literal(e.getMessage()));
				return 0;
			}
		};
	}

	/** A disaster strikes now, as bad as {@code severity} (0..100), or as the command's own severity argument if null. */
	private static Edit strike(@org.jetbrains.annotations.Nullable Float severity) {
		return (ctx, d, v) -> {
			var k = parse(akru.villagers.village.disaster.Disaster.Kind.class, StringArgumentType.getString(ctx, "kind"));
			float level = severity != null ? severity : FloatArgumentType.getFloat(ctx, "severity");
			var x = akru.villagers.village.disaster.Disasters.start(k, VillageLife.dayIndex(d.calendar.now()), Views.date(d.calendar.now()), new java.util.Random());
			x.severity = Math.max(0.05f, Math.min(1f, level / 100f));
			var s = akru.villagers.village.disaster.DisasterLife.strike(ctx.getSource().getServer(), d, v, akru.villagers.village.SocietyLife.living(d, v), x);
			return List.of(Character.toUpperCase(x.describe().charAt(0)) + x.describe().substring(1) + " struck " + v.name
					+ (x.days > 1 ? ", for " + x.days + " days" : "") + "; the stores lost " + Math.round(s.total()) + " goods.");
		};
	}

	private static Governance mayoral(Village v) {
		Governance g = society(v).governance;
		if (g.type != akru.villagers.village.society.GovernmentType.ELECTED_MAYOR) {
			throw new IllegalArgumentException(v.name + " doesn't hold elections (it's led by " + g.type.displayName().toLowerCase()
					+ "). Use: government elected_mayor");
		}
		return g;
	}

	private static akru.villagers.village.society.Society society(Village v) {
		if (v.society == null) {
			throw new IllegalArgumentException(v.name + " has no society yet (it's founded on the village's first day).");
		}
		return v.society;
	}

	/** Online players and every player a village remembers, by name. */
	private static final SuggestionProvider<ServerCommandSource> PLAYERS = (ctx, builder) ->
			CommandSource.suggestMatching(playerNames(ctx.getSource().getServer()), builder);

	public static List<String> playerNames(net.minecraft.server.MinecraftServer server) {
		java.util.TreeSet<String> names = new java.util.TreeSet<>(List.of(server.getPlayerNames()));
		for (Village v : WorldData.get(server).villages()) {
			v.players.standing.values().forEach(s -> names.add(s.name));
		}
		names.remove("");
		return new java.util.ArrayList<>(names);
	}

	/** A player's id by name: online, or remembered by some village. */
	static java.util.UUID playerId(CommandContext<ServerCommandSource> ctx, WorldData data, String name) {
		var online = ctx.getSource().getServer().getPlayerManager().getPlayer(name);
		if (online != null) {
			return online.getUuid();
		}
		for (Village v : data.villages()) {
			for (var e : v.players.standing.entrySet()) {
				if (e.getValue().name.equalsIgnoreCase(name)) {
					return java.util.UUID.fromString(e.getKey());
				}
			}
		}
		throw new IllegalArgumentException("No player called " + name + " is online or known to any village.");
	}

	private static String roadState(Village v) {
		var r = v.roads;
		var next = r.next();
		return r.laid + " laid, " + r.todo.size() + " in the village and " + r.trail.size() + " on trails to lay" + (next != null ? ", next at " + next.x + " " + next.z + " (" + next.road + ")" : "")
				+ "; planned: " + (r.planned.isEmpty() ? "nothing yet" : String.join(", ", r.planned));
	}

	private static Village other(CommandContext<ServerCommandSource> ctx, WorldData data, Village v) {
		Village o = data.village(IntegerArgumentType.getInteger(ctx, "other"));
		if (o == null || o.id == v.id) {
			throw new IllegalArgumentException("Name another village by its id (see /villagers list).");
		}
		return o;
	}

	private static com.mojang.brigadier.Command<ServerCommandSource> run(Target target, Edit edit) {
		return ctx -> {
			WorldData data = WorldData.get(ctx.getSource().getServer());
			try {
				Village v = target.get(ctx);
				List<String> lines = edit.run(ctx, data, v);
				data.markDirty();
				ctx.getSource().sendFeedback(() -> Text.literal(v.name + " (#" + v.id + ")").formatted(Formatting.GOLD), false);
				for (String line : lines) {
					ctx.getSource().sendFeedback(() -> Text.literal(line), true);
				}
				return 1;
			} catch (IllegalArgumentException e) {
				ctx.getSource().sendError(Text.literal(e.getMessage()));
				return 0;
			}
		};
	}

	static <E extends Enum<E>> E parse(Class<E> type, String s) {
		for (E e : type.getEnumConstants()) {
			if (e.name().equalsIgnoreCase(s)) {
				return e;
			}
		}
		throw new IllegalArgumentException("'" + s + "' isn't one of: " + String.join(", ", names(type)) + ".");
	}

	static <E extends Enum<E>> List<String> names(Class<E> type) {
		return Arrays.stream(type.getEnumConstants()).map(e -> e.name().toLowerCase(Locale.ROOT)).toList();
	}

	private static <E extends Enum<E>> SuggestionProvider<ServerCommandSource> suggest(Class<E> type, String... extra) {
		return (ctx, builder) -> {
			List<String> all = new java.util.ArrayList<>(names(type));
			all.addAll(List.of(extra));
			return CommandSource.suggestMatching(all, builder);
		};
	}
}
