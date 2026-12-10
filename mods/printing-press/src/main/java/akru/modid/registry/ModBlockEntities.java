package akru.modid.registry;

import akru.modid.PrintingPress;
import akru.modid.blockentity.PrintingPressBlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModBlockEntities {
    public static final BlockEntityType<PrintingPressBlockEntity> PRINTING_PRESS_BE =
            Registry.register(
                    Registries.BLOCK_ENTITY_TYPE,
                    new Identifier(PrintingPress.MOD_ID, "printing_press"),
                    BlockEntityType.Builder.create(PrintingPressBlockEntity::new, ModBlocks.PRINTING_PRESS).build(null)
            );

    public static void register() {}

    private ModBlockEntities() {}
}