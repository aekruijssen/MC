package akru.modid.client;

import akru.modid.client.screen.ScrollableTextScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

public class ScrollablePageClientHandler {
    public static void openScrollableReader(String title, String content) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.setScreen(new ScrollableTextScreen(Text.literal(title), content));
    }
}
