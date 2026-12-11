package akru.villagers.command;

import akru.villagers.core.WorldData;
import akru.villagers.state.ScenarioIO;
import akru.villagers.state.StateService;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * {@code /villagers state ...}: generate a lived-in history, export the current state to a file,
 * and load a state file (exported or hand-written) into the world.
 */
final class StateCommand {
	private static final SuggestionProvider<ServerCommandSource> STATES =
			(ctx, builder) -> CommandSource.suggestMatching(ScenarioIO.list(), builder);

	private StateCommand() {
	}

	static LiteralArgumentBuilder<ServerCommandSource> build() {
		return CommandManager.literal("state")
				.requires(src -> src.hasPermissionLevel(2))
				.then(CommandManager.literal("generate")
						.then(CommandManager.argument("years", IntegerArgumentType.integer(1, 200))
								.executes(ctx -> generate(ctx, null, false))
								.then(CommandManager.literal("replace").executes(ctx -> generate(ctx, null, true)))
								.then(CommandManager.literal("village")
										.then(CommandManager.argument("id", IntegerArgumentType.integer(1))
												.executes(ctx -> generate(ctx, IntegerArgumentType.getInteger(ctx, "id"), false))
												.then(CommandManager.literal("replace")
														.executes(ctx -> generate(ctx, IntegerArgumentType.getInteger(ctx, "id"), true)))))))
				.then(CommandManager.literal("export")
						.then(CommandManager.argument("name", StringArgumentType.word())
								.executes(ctx -> export(ctx, null))
								.then(CommandManager.literal("village")
										.then(CommandManager.argument("id", IntegerArgumentType.integer(1))
												.executes(ctx -> export(ctx, IntegerArgumentType.getInteger(ctx, "id")))))))
				.then(CommandManager.literal("load")
						.then(CommandManager.argument("name", StringArgumentType.word()).suggests(STATES)
								.executes(ctx -> load(ctx, false))
								.then(CommandManager.literal("spawn").executes(ctx -> load(ctx, true)))))
				.then(CommandManager.literal("list").executes(StateCommand::list));
	}

	private static int generate(CommandContext<ServerCommandSource> ctx, @Nullable Integer village, boolean replace) {
		int years = IntegerArgumentType.getInteger(ctx, "years");
		var src = ctx.getSource();
		long seed = src.getWorld().getSeed() ^ System.nanoTime();
		report(src, StateService.generate(src.getWorld(), years, village, replace, seed));
		return 1;
	}

	private static int export(CommandContext<ServerCommandSource> ctx, @Nullable Integer village) {
		String name = StringArgumentType.getString(ctx, "name");
		if (!ScenarioIO.validName(name)) {
			ctx.getSource().sendError(Text.literal("Use letters, digits, - and _ only."));
			return 0;
		}
		report(ctx.getSource(), StateService.export(WorldData.get(ctx.getSource().getServer()), name, village));
		return 1;
	}

	private static int load(CommandContext<ServerCommandSource> ctx, boolean spawn) {
		String name = StringArgumentType.getString(ctx, "name");
		if (!ScenarioIO.validName(name)) {
			ctx.getSource().sendError(Text.literal("Use letters, digits, - and _ only."));
			return 0;
		}
		var src = ctx.getSource();
		report(src, StateService.load(src.getWorld(), name, BlockPos.ofFloored(src.getPosition()), spawn));
		return 1;
	}

	private static int list(CommandContext<ServerCommandSource> ctx) {
		var names = ScenarioIO.list();
		ctx.getSource().sendFeedback(() -> Text.literal(names.isEmpty() ? "No saved states yet (config/villagers/states)."
				: "States: " + String.join(", ", names)), false);
		return names.size();
	}

	private static void report(ServerCommandSource src, StateService.Report r) {
		for (String line : r.lines()) {
			src.sendFeedback(() -> Text.literal(line).formatted(line.startsWith("Warning") || line.startsWith("No ") ? Formatting.YELLOW : Formatting.WHITE), true);
		}
	}
}
