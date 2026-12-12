package akru.villagers.net;

import akru.villagers.Villagers;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.village.Village;
import akru.villagers.village.VillageDetector;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.VillagerTracker;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Client asks for a view ({@link #REQUEST_VIEW}: kind + target string), server answers with the view
 * ({@link #OPEN_VIEW}: NBT). Everything is resolved on the server, so the client can't see more than
 * it's allowed to (useful once some info becomes discovery-based).
 */
public final class VillagersNetworking {
	public static final Identifier REQUEST_VIEW = new Identifier(Villagers.MOD_ID, "request_view");
	public static final Identifier OPEN_VIEW = new Identifier(Villagers.MOD_ID, "open_view");

	private VillagersNetworking() {
	}

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(REQUEST_VIEW, (server, player, handler, buf, responseSender) -> {
			ViewKind kind = buf.readEnumConstant(ViewKind.class);
			String target = buf.readString(256);
			server.execute(() -> openView(player, kind, target));
		});
		DebugPanel.init();
	}

	/** Resolve a view request and send it (or a chat message if it can't be shown). */
	public static void openView(ServerPlayerEntity player, ViewKind kind, String target) {
		try {
			ViewModel vm = resolve(player, kind, target);
			if (vm == null) {
				player.sendMessage(Text.literal("Nothing to show there.").formatted(Formatting.GRAY), true);
				return;
			}
			if (!ServerPlayNetworking.canSend(player, OPEN_VIEW)) {
				player.sendMessage(Text.literal("Install the Villagers mod on your client to see this screen.").formatted(Formatting.YELLOW), false);
				return;
			}
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeNbt(vm.build());
			ServerPlayNetworking.send(player, OPEN_VIEW, buf);
		} catch (Exception e) {
			Villagers.LOGGER.error("Could not build view {} {}", kind, target, e);
			player.sendMessage(Text.literal("Could not open that view (see server log).").formatted(Formatting.RED), false);
		}
	}

	private static ViewModel resolve(ServerPlayerEntity player, ViewKind kind, String target) {
		var server = player.getServer();
		WorldData data = WorldData.get(server);
		ServerWorld world = player.getServerWorld();
		switch (kind) {
			case VILLAGER_ENTITY -> {
				Entity e = world.getEntityById(Integer.parseInt(target));
				if (!(e instanceof VillagerEntity villager) || e.squaredDistanceTo(player) > 64 * 64) {
					return null;
				}
				// make sure it's recorded and current, even if the scan hasn't reached it yet
				VillagerProfile p = VillagerTracker.process(world, villager, data);
				return Views.villager(server, p);
			}
			case VILLAGER_PROFILE -> {
				VillagerProfile p = data.profile(UUID.fromString(target));
				return p == null ? null : Views.villager(server, p);
			}
			case VILLAGE -> {
				Village v = data.village(Integer.parseInt(target));
				return v == null ? null : Views.village(server, v, player.getUuid());
			}
			case NOTICE_BOARD -> {
				Village v = data.village(Integer.parseInt(target));
				return v == null ? null : EconomyViews.noticeBoard(server, v);
			}
			case WORLD -> {
				return WorldViews.world(server);
			}
			case KINGDOM -> {
				return RealmViews.kingdom(server, Integer.parseInt(target));
			}
			case CULTURE -> {
				return RealmViews.culture(server, target);
			}
			case FAITH -> {
				return RealmViews.faith(server, target);
			}
			case GUILD -> {
				return RealmViews.guild(server, target);
			}
			case ESTABLISHMENT -> {
				return RealmViews.establishment(server, target);
			}
			case VILLAGE_HERE -> {
				Village v = VillageDetector.nearest(data, world.getRegistryKey().getValue().toString(), player.getBlockPos(), VillagersConfig.get().villageRadius);
				return v == null ? null : Views.village(server, v, player.getUuid());
			}
		}
		return null;
	}
}
