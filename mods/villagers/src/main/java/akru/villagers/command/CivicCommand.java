package akru.villagers.command;

import akru.villagers.core.WorldData;
import akru.villagers.player.Ballot;
import akru.villagers.player.CivicLife;
import akru.villagers.player.Citizenship;
import akru.villagers.player.PlayerLife;
import akru.villagers.player.Standing;
import akru.villagers.village.Village;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

/** {@code /villagers citizenship}, {@code /villagers vote} and {@code /villagers office}: players belonging to villages. */
public final class CivicCommand {
	private CivicCommand() {
	}

	public static List<LiteralArgumentBuilder<ServerCommandSource>> build() {
		List<LiteralArgumentBuilder<ServerCommandSource>> out = new ArrayList<>();
		out.add(CommandManager.literal("citizenship").executes(CivicCommand::status)
				.then(CommandManager.literal("apply").executes(ctx -> here(ctx, (data, v) -> CivicLife.apply(data, v, player(ctx)))))
				.then(CommandManager.literal("leave").executes(ctx -> say(ctx, (data, p) -> {
					String s = CivicLife.leave(data, p.getUuid(), "gave up their citizenship");
					return s == null ? "You're not a citizen anywhere." : s;
				})))
				.then(CommandManager.literal("stand").executes(ctx -> say(ctx, (data, p) -> CivicLife.stand(data, p, true))))
				.then(CommandManager.literal("withdraw").executes(ctx -> say(ctx, (data, p) -> CivicLife.stand(data, p, false)))));
		out.add(CommandManager.literal("vote").executes(CivicCommand::ballot)
				.then(CommandManager.argument("candidate", StringArgumentType.greedyString()).suggests(CANDIDATES)
						.executes(ctx -> say(ctx, (data, p) -> CivicLife.vote(data, p, StringArgumentType.getString(ctx, "candidate").trim())))));
		var policy = CommandManager.argument("policy", StringArgumentType.word()).suggests(POLICIES)
				.then(CommandManager.argument("level", FloatArgumentType.floatArg(0, 100)).executes(ctx -> say(ctx, (data, p) -> {
					Governance.Policy pol = policy(StringArgumentType.getString(ctx, "policy"));
					return pol == null ? "No such policy. Policies: " + String.join(", ", java.util.Arrays.stream(Governance.Policy.values()).map(Governance.Policy::id).toList()) + "."
							: CivicLife.policy(data, p, pol, FloatArgumentType.getFloat(ctx, "level"));
				})));
		out.add(CommandManager.literal("office").executes(CivicCommand::office)
				.then(CommandManager.literal("policy").then(policy))
				.then(CommandManager.literal("law")
						.then(CommandManager.literal("enact").then(CommandManager.argument("law", StringArgumentType.greedyString()).suggests(LAWS)
								.executes(ctx -> say(ctx, (data, p) -> CivicLife.law(data, p, true, StringArgumentType.getString(ctx, "law").trim())))))
						.then(CommandManager.literal("repeal").then(CommandManager.argument("law", StringArgumentType.greedyString()).suggests(ACTIVE_LAWS)
								.executes(ctx -> say(ctx, (data, p) -> CivicLife.law(data, p, false, StringArgumentType.getString(ctx, "law").trim()))))))
				.then(CommandManager.literal("resign").executes(ctx -> say(ctx, (data, p) -> CivicLife.resign(data, p)))));
		out.add(CommandManager.literal("justice").executes(CivicCommand::owed)
				.then(CommandManager.literal("pay").executes(ctx -> here(ctx, (data, v) ->
						akru.villagers.village.justice.JusticeLife.pay(data, v, player(ctx))))));
		return out;
	}

	/** What the player owes, village by village. */
	private static int owed(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = player(ctx);
		WorldData data = WorldData.get(ctx.getSource().getServer());
		long today = akru.villagers.village.VillageLife.dayIndex(data.calendar.now());
		List<String> lines = new ArrayList<>();
		for (Village v : data.villages()) {
			var w = v.justice.of(p.getUuidAsString());
			if (w != null && (w.owed > 0 || w.outlaw)) {
				lines.add(v.name + ": " + (w.outlaw ? "an outlaw; " : "") + w.owed + " emeralds owed"
						+ (!w.outlaw ? " within " + Math.max(0, w.due - today) + " days" : "") + ".");
			}
		}
		if (lines.isEmpty()) {
			lines.add("No village holds anything against you.");
		} else {
			lines.add("Pay in the village with /villagers justice pay, or hand emeralds to anyone there.");
		}
		lines.forEach(l -> ctx.getSource().sendFeedback(() -> Text.literal(l), false));
		return 1;
	}

	private static ServerPlayerEntity player(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		return ctx.getSource().getPlayerOrThrow();
	}

	@FunctionalInterface
	private interface PlayerAction {
		String run(WorldData data, ServerPlayerEntity player) throws CommandSyntaxException;
	}

	@FunctionalInterface
	private interface VillageAction {
		String run(WorldData data, Village v) throws CommandSyntaxException;
	}

	private static int say(CommandContext<ServerCommandSource> ctx, PlayerAction action) throws CommandSyntaxException {
		ServerPlayerEntity p = player(ctx);
		WorldData data = WorldData.get(ctx.getSource().getServer());
		if (!CivicLife.on()) {
			ctx.getSource().sendError(Text.literal("Citizenship is turned off on this server."));
			return 0;
		}
		String line = action.run(data, p);
		ctx.getSource().sendFeedback(() -> Text.literal(line), false);
		return 1;
	}

	private static int here(CommandContext<ServerCommandSource> ctx, VillageAction action) throws CommandSyntaxException {
		ServerPlayerEntity p = player(ctx);
		WorldData data = WorldData.get(ctx.getSource().getServer());
		Village v = PlayerLife.villageAt(data, p.getServerWorld().getRegistryKey().getValue().toString(), p.getBlockPos());
		if (v == null) {
			ctx.getSource().sendError(Text.literal("You're not in a village."));
			return 0;
		}
		String line = action.run(data, v);
		ctx.getSource().sendFeedback(() -> Text.literal(v.name + ": ").formatted(Formatting.GOLD).append(Text.literal(line).formatted(Formatting.RESET)), false);
		return 1;
	}

	/** Where you belong, and what the village you're in asks of newcomers. */
	private static int status(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = player(ctx);
		WorldData data = WorldData.get(ctx.getSource().getServer());
		List<String> lines = new ArrayList<>(status(data, p));
		lines.forEach(l -> ctx.getSource().sendFeedback(() -> Text.literal(l), false));
		return 1;
	}

	public static List<String> status(WorldData data, ServerPlayerEntity p) {
		List<String> lines = new ArrayList<>();
		Village home = CivicLife.home(data, p.getUuid());
		if (home != null) {
			var c = home.players.citizens.get(p.getUuidAsString());
			lines.add("You're a citizen of " + home.name + " (since " + c.since + ")" + (CivicLife.leads(home, p.getUuid())
					? ", and its " + home.society.governance.title() + "." : "."));
		} else {
			lines.add("You're not a citizen of any village.");
		}
		Village here = PlayerLife.villageAt(data, p.getServerWorld().getRegistryKey().getValue().toString(), p.getBlockPos());
		if (here != null && here != home) {
			Citizenship.Rules r = CivicLife.rules(here);
			Standing s = here.players.standing.get(p.getUuidAsString());
			lines.add(here.name + " asks newcomers to live there " + r.days() + " days (you have " + (s == null ? 0 : s.days) + ") and be "
					+ akru.villagers.player.Reputation.Tier.of(r.standing()).displayName().toLowerCase() + " there (you're "
					+ PlayerLife.tier(data, here, p.getUuid()).displayName().toLowerCase() + "). " + r.note());
			var v = CivicLife.verdict(data, here, p.getUuid());
			lines.add(v.ok() ? "You can become a citizen: /villagers citizenship apply" : v.reason());
		}
		return lines;
	}

	private static int ballot(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		return say(ctx, (data, p) -> {
			Village home = CivicLife.home(data, p.getUuid());
			if (home == null) {
				return "Only citizens vote. You're not a citizen anywhere.";
			}
			Ballot b = home.players.ballot;
			if (b == null) {
				return home.name + " has no election coming yet.";
			}
			String mine = b.votes.get(p.getUuidAsString());
			return "Election in " + home.name + " on " + b.date + ". Standing: " + String.join(", ", b.candidates.stream().map(c -> c.name).toList())
					+ "." + (mine != null && b.candidate(mine) != null ? " You voted for " + b.candidate(mine).name + "." : " /villagers vote <name> to vote.");
		});
	}

	private static int office(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		return say(ctx, (data, p) -> {
			Village v = CivicLife.led(data, p.getUuid());
			if (v == null) {
				Village home = CivicLife.home(data, p.getUuid());
				return home != null && home.society != null && home.society.governance.type == GovernmentType.ELECTED_MAYOR
						? "You hold no office. Stand at " + home.name + "'s next election with /villagers citizenship stand."
						: "You hold no office.";
			}
			Governance g = v.society.governance;
			List<String> parts = new ArrayList<>();
			for (Governance.Policy pol : Governance.Policy.values()) {
				parts.add(pol.id() + " " + Math.round(g.policy(pol)));
			}
			return "You're " + g.title() + " of " + v.name + " (legitimacy " + Math.round(g.legitimacy) + (g.nextElection != null ? ", next election " + g.nextElection : "")
					+ "). Policies: " + String.join(", ", parts) + ". /villagers office policy|law|resign";
		});
	}

	private static Governance.Policy policy(String id) {
		for (Governance.Policy p : Governance.Policy.values()) {
			if (p.id().equalsIgnoreCase(id)) {
				return p;
			}
		}
		return null;
	}

	private static final SuggestionProvider<ServerCommandSource> POLICIES = (ctx, b) ->
			CommandSource.suggestMatching(java.util.Arrays.stream(Governance.Policy.values()).map(Governance.Policy::id), b);

	private static SuggestionProvider<ServerCommandSource> fromHome(BiFunction<WorldData, ServerPlayerEntity, List<String>> names) {
		return (ctx, b) -> {
			ServerPlayerEntity p = ctx.getSource().getPlayer();
			if (p == null) {
				return b.buildFuture();
			}
			return CommandSource.suggestMatching(names.apply(WorldData.get(ctx.getSource().getServer()), p), b);
		};
	}

	private static final SuggestionProvider<ServerCommandSource> CANDIDATES = fromHome((data, p) -> {
		Village v = CivicLife.home(data, p.getUuid());
		return v == null || v.players.ballot == null ? List.of() : v.players.ballot.candidates.stream().map(c -> c.name).toList();
	});

	private static final SuggestionProvider<ServerCommandSource> LAWS = fromHome((data, p) -> {
		Village v = CivicLife.led(data, p.getUuid());
		return v == null ? List.of() : CivicLife.laws(v).stream().map(l -> l.name).toList();
	});

	private static final SuggestionProvider<ServerCommandSource> ACTIVE_LAWS = fromHome((data, p) -> {
		Village v = CivicLife.led(data, p.getUuid());
		return v == null ? List.of() : v.society.governance.laws.stream().filter(l -> l.repealed == null).map(l -> l.name).toList();
	});

	static String lower(String s) {
		return s.toLowerCase(Locale.ROOT);
	}
}
