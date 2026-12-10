package akru.modid.registry;

import akru.modid.PrintingPress;
import akru.modid.block.PrintingPressBlock;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

public final class ModBlocks {
    public static final Block PRINTING_PRESS = registerBlock(
            "printing_press",
            new PrintingPressBlock(AbstractBlock.Settings.create()
                    .mapColor(MapColor.OAK_TAN)
                    .strength(3.0f)
                    .sounds(BlockSoundGroup.WOOD)
                    .requiresTool() // optional; remove if you want hand-breakable
            )
    );

    private static Block registerBlock(String name, Block block) {
        Identifier id = new Identifier(PrintingPress.MOD_ID, name);

        // Register the block
        Registry.register(Registries.BLOCK, id, block);

        // Register the block item
        Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings()));

        // Add to a creative tab (Functional is a nice fit)
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.FUNCTIONAL).register(entries -> entries.add(block));

        return block;
    }

    public static void register() {}

    private ModBlocks() {}
}