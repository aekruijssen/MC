package akru.modid;

import akru.modid.registry.ModBlockEntities;
import akru.modid.registry.ModBlocks;
import akru.modid.registry.ModItems;
import akru.modid.registry.ModScreenHandlers;
import akru.modid.net.ModPackets;
import net.fabricmc.api.ModInitializer;

public class PrintingPress implements ModInitializer {
    public static final String MOD_ID = "printingpress";

    @Override
    public void onInitialize() {
        ModItems.register();
        ModBlocks.register();
        ModBlockEntities.register();
        ModScreenHandlers.register();
        ModPackets.registerC2S();
    }
}