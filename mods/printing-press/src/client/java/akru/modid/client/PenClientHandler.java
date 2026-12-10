package akru.modid.client;

import akru.modid.client.screen.DraftItemEditorScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

public class PenClientHandler {
    public static void openDraftEditor(ItemStack paperStack) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.setScreen(new DraftItemEditorScreen(paperStack));
    }
}
