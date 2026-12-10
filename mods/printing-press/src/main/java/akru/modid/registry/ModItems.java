package akru.modid.registry;

import akru.modid.PrintingPress;
import akru.modid.item.ReadablePaperItem;
import akru.modid.item.PenItem;
import akru.modid.item.ScrollablePageItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModItems {
    public static final Item PEN = register("pen", new PenItem(new Item.Settings().maxCount(1)));
    public static final Item DRAFT = register("draft", new ReadablePaperItem(new Item.Settings().maxCount(64)));

    public static final Item PAGE = register("page", new ScrollablePageItem(new Item.Settings().maxCount(64)));
    public static final Item NEWSPAPER = register("newspaper", new ReadablePaperItem(new Item.Settings().maxCount(64)));

    private static Item register(String name, Item item) {
        Item registered = Registry.register(Registries.ITEM, new Identifier(PrintingPress.MOD_ID, name), item);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> entries.add(registered));
        return registered;
    }

    public static void register() {}
    private ModItems() {}
}