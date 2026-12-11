package akru.villagers.net;

import akru.villagers.Villagers;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageDetector;
import akru.villagers.villager.VillagerProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The debug screen's server side. The client asks for the catalog (what can be done, and to which
 * villages and villagers) and sends back the commands the op builds from it; they run with the
 * player's own permissions, exactly as if typed, and their output goes back to the screen.
 * Only ops (permission level 2) can use it, and only for /villagers commands.
 */
public final class DebugPanel {
	public static final Identifier REQUEST = new Identifier(Villagers.MOD_ID, "debug_request");
	public static final Identifier OPEN = new Identifier(Villagers.MOD_ID, "debug_open");
	public static final Identifier RUN = new Identifier(Villagers.MOD_ID, "debug_run");
	public static final Identifier RESULT = new Identifier(Villagers.MOD_ID, "debug_result");
	/** Villagers offered in the dropdown: those of the village you're in first, then the nearest. */
	public static final int MAX_VILLAGERS = 300;

	private DebugPanel() {
	}

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(REQUEST, (server, player, handler, buf, sender) -> server.execute(() -> open(player)));
		ServerPlayNetworking.registerGlobalReceiver(RUN, (server, player, handler, buf, sender) -> {
			String command = buf.readString(512);
			server.execute(() -> run(player, command));
		});
	}

	public static boolean allowed(ServerPlayerEntity player) {
		return player.hasPermissionLevel(2);
	}

	/** Sends the screen to the player. */
	public static void open(ServerPlayerEntity player) {
		if (!allowed(player)) {
			player.sendMessage(Text.literal("The villagers debug screen is for ops.").formatted(Formatting.RED), false);
			return;
		}
		if (!ServerPlayNetworking.canSend(player, OPEN)) {
			player.sendMessage(Text.literal("Install the Villagers mod on your client to see this screen.").formatted(Formatting.YELLOW), false);
			return;
		}
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeNbt(catalog(player));
		ServerPlayNetworking.send(player, OPEN, buf);
	}

	/** What the screen needs: the actions, and the villages, villagers and states to choose from. */
	public static NbtCompound catalog(ServerPlayerEntity player) {
		WorldData data = WorldData.get(player.getServer());
		NbtCompound root = new NbtCompound();
		String dim = player.getServerWorld().getRegistryKey().getValue().toString();
		Village here = VillageDetector.nearest(data, dim, player.getBlockPos(), VillagersConfig.get().villageRadius);
		root.putInt("here", here == null ? -1 : here.id);
		NbtList villages = new NbtList();
		List<Village> all = new ArrayList<>(data.villages());
		all.sort(Comparator.comparingInt(v -> v.id));
		for (Village v : all) {
			NbtCompound t = new NbtCompound();
			t.putString("v", String.valueOf(v.id));
			t.putString("l", "#" + v.id + " " + v.name + " (" + SocietyLife.living(data, v).size() + ")" + (here != null && here.id == v.id ? " – here" : ""));
			villages.add(t);
		}
		root.put("villages", villages);
		List<VillagerProfile> people = new ArrayList<>();
		for (VillagerProfile p : data.profiles()) {
			if (p.isAlive() && dim.equals(p.dimension)) {
				people.add(p);
			}
		}
		int hereId = here == null ? -1 : here.id;
		people.sort(Comparator.<VillagerProfile>comparingInt(p -> p.villageId == hereId ? 0 : 1)
				.thenComparingDouble(p -> p.lastKnownPos.getSquaredDistance(player.getBlockPos())));
		NbtList villagers = new NbtList();
		for (VillagerProfile p : people.subList(0, Math.min(MAX_VILLAGERS, people.size()))) {
			Village v = p.villageId >= 0 ? data.village(p.villageId) : null;
			NbtCompound t = new NbtCompound();
			t.putString("v", p.profileId.toString());
			t.putString("l", p.displayName() + " – " + (v == null ? "no village" : v.name) + ", " + p.profession.replace("minecraft:", ""));
			villagers.add(t);
		}
		root.put("villagers", villagers);
		NbtList states = new NbtList();
		try {
			for (String s : akru.villagers.state.ScenarioIO.list()) {
				NbtCompound t = new NbtCompound();
				t.putString("v", s);
				t.putString("l", s);
				states.add(t);
			}
		} catch (Exception e) {
			Villagers.LOGGER.warn("Could not list states for the debug screen", e);
		}
		root.put("states", states);
		NbtList players = new NbtList();
		for (String name : akru.villagers.command.EditCommand.playerNames(player.getServer())) {
			NbtCompound t = new NbtCompound();
			t.putString("v", name);
			t.putString("l", name.equals(player.getName().getString()) ? name + " (you)" : name);
			players.add(t);
		}
		root.put("players", players);
		NbtList groups = new NbtList();
		DebugActions.GROUPS.forEach(g -> groups.add(NbtString.of(g)));
		root.put("groups", groups);
		root.put("actions", DebugActions.toNbt());
		return root;
	}

	/** One line of a command's output, and whether it was an error. */
	public record Line(String text, boolean error) {
	}

	/** Runs a /villagers command as the player and collects what it says. */
	public static List<Line> execute(ServerPlayerEntity player, String command) {
		List<Line> lines = new ArrayList<>();
		String cmd = command.startsWith("/") ? command.substring(1) : command;
		if (!allowed(player)) {
			lines.add(new Line("Only ops can use the debug screen.", true));
			return lines;
		}
		return execute(player.getCommandSource(), cmd, lines);
	}

	/** Runs a /villagers command from this source and collects what it says. */
	public static List<Line> execute(ServerCommandSource base, String command) {
		return execute(base, command.startsWith("/") ? command.substring(1) : command, new ArrayList<>());
	}

	private static List<Line> execute(ServerCommandSource base, String cmd, List<Line> lines) {
		if (!(cmd.equals("villagers") || cmd.startsWith("villagers "))) {
			lines.add(new Line("The debug screen only runs /villagers commands.", true));
			return lines;
		}
		TextColor red = TextColor.fromFormatting(Formatting.RED);
		CommandOutput out = new CommandOutput() {
			@Override
			public void sendMessage(Text message) {
				lines.add(new Line(message.getString(), red.equals(message.getStyle().getColor())));
			}

			@Override
			public boolean shouldReceiveFeedback() {
				return true;
			}

			@Override
			public boolean shouldTrackOutput() {
				return true;
			}

			@Override
			public boolean shouldBroadcastConsoleToOps() {
				return false;
			}
		};
		ServerCommandSource source = base.withOutput(out);
		try {
			int result = base.getServer().getCommandManager().getDispatcher().execute(cmd, source);
			if (lines.isEmpty()) {
				lines.add(new Line(result > 0 ? "Done." : "Nothing happened.", result <= 0));
			}
		} catch (CommandSyntaxException e) {
			lines.add(new Line(e.getMessage(), true));
		} catch (RuntimeException e) {
			Villagers.LOGGER.error("Debug screen command failed: {}", cmd, e);
			lines.add(new Line("It failed: " + e + " (see the log).", true));
		}
		return lines;
	}

	static void run(ServerPlayerEntity player, String command) {
		List<Line> lines = execute(player, command);
		if (!ServerPlayNetworking.canSend(player, RESULT)) {
			return;
		}
		NbtCompound root = new NbtCompound();
		root.putString("cmd", command);
		NbtList list = new NbtList();
		for (Line l : lines) {
			NbtCompound t = new NbtCompound();
			t.putString("t", l.text());
			t.putBoolean("e", l.error());
			list.add(t);
		}
		root.put("lines", list);
		if (allowed(player)) {
			root.put("catalog", catalog(player));
		}
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeNbt(root);
		ServerPlayNetworking.send(player, RESULT, buf);
	}
}
