package akru.villagers.client;

import akru.villagers.client.screen.TabbedInfoScreen;
import akru.villagers.net.ViewKind;
import akru.villagers.net.VillagersNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.glfw.GLFW;

public final class VillagersClient implements ClientModInitializer {
	private static KeyBinding inspectKey;
	private static KeyBinding debugKey;

	@Override
	public void onInitializeClient() {
		inspectKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.villagers.inspect", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_I, "category.villagers"));

		// unbound by default: it's for ops, and /villagers debug ui opens it too
		debugKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.villagers.debug", InputUtil.Type.KEYSYM, InputUtil.UNKNOWN_KEY.getCode(), "category.villagers"));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (inspectKey.wasPressed()) {
				onInspectPressed(client);
			}
			while (debugKey.wasPressed()) {
				if (client.currentScreen == null && ClientPlayNetworking.canSend(akru.villagers.net.DebugPanel.REQUEST)) {
					ClientPlayNetworking.send(akru.villagers.net.DebugPanel.REQUEST, PacketByteBufs.create());
				}
			}
		});

		ClientPlayNetworking.registerGlobalReceiver(akru.villagers.net.DebugPanel.OPEN, (client, handler, buf, responseSender) -> {
			NbtCompound catalog = buf.readNbt();
			client.execute(() -> akru.villagers.client.screen.DebugScreen.open(client, catalog));
		});
		ClientPlayNetworking.registerGlobalReceiver(akru.villagers.net.DebugPanel.RESULT, (client, handler, buf, responseSender) -> {
			NbtCompound result = buf.readNbt();
			client.execute(() -> akru.villagers.client.screen.DebugScreen.result(client, result));
		});

		ClientPlayNetworking.registerGlobalReceiver(VillagersNetworking.OPEN_VIEW, (client, handler, buf, responseSender) -> {
			NbtCompound view = buf.readNbt();
			client.execute(() -> TabbedInfoScreen.show(client, view));
		});
	}

	/** Looking at a villager: open that villager. Otherwise: open the village you're in. */
	private static void onInspectPressed(MinecraftClient client) {
		if (client.player == null || client.currentScreen != null) {
			return;
		}
		if (client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof VillagerEntity villager) {
			requestView(ViewKind.VILLAGER_ENTITY, String.valueOf(villager.getId()));
		} else {
			requestView(ViewKind.VILLAGE_HERE, "");
		}
	}

	public static void requestView(ViewKind kind, String target) {
		if (!ClientPlayNetworking.canSend(VillagersNetworking.REQUEST_VIEW)) {
			return; // server doesn't have the mod
		}
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeEnumConstant(kind);
		buf.writeString(target, 256);
		ClientPlayNetworking.send(VillagersNetworking.REQUEST_VIEW, buf);
	}
}
