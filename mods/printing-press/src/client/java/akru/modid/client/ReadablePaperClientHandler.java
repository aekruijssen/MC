package akru.modid.client;

import akru.modid.client.screen.DraftViewerScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

public class ReadablePaperClientHandler {
    public static void openBookScreen(ItemStack stack) {
        MinecraftClient client = MinecraftClient.getInstance();
        
        // Check if this is a draft item (has DraftText NBT)
        NbtCompound tag = stack.getNbt();
        if (tag != null && tag.contains("DraftText")) {
            String draftText = tag.getString("DraftText");
            String title = tag.contains("title") ? tag.getString("title") : "Draft";
            client.setScreen(new DraftViewerScreen(Text.literal(title), draftText));
        } else {
            // For newspapers and other items, use vanilla book screen
            client.setScreen(new BookScreen(new BookScreen.WrittenBookContents(stack)));
        }
    }
}
