package akru.modid;

import akru.modid.client.screen.PrintingPressScreen;
import akru.modid.registry.ModScreenHandlers;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public class PrintingPressClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HandledScreens.register(ModScreenHandlers.PRINTING_PRESS, PrintingPressScreen::new);
    }
}