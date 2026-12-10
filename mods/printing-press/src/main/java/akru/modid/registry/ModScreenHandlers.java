package akru.modid.registry;

import akru.modid.PrintingPress;
import akru.modid.screen.PrintingPressScreenHandler;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;

public final class ModScreenHandlers {
    public static final ScreenHandlerType<PrintingPressScreenHandler> PRINTING_PRESS =
            Registry.register(
                    Registries.SCREEN_HANDLER,
                    new Identifier(PrintingPress.MOD_ID, "printing_press"),
                    new ExtendedScreenHandlerType<>(PrintingPressScreenHandler::new)
            );

    public static void register() {}

    private ModScreenHandlers() {}
}