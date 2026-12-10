package akru.modid.item;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class ReadablePaperItem extends Item {
    public ReadablePaperItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        // Only open UI on client
        if (world.isClient) {
            // If missing pages, don't crash; show empty
            ensureBookNbt(stack);
            
            // Use reflection-like approach to avoid client imports
            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
                try {
                    Class.forName("akru.modid.client.ReadablePaperClientHandler")
                        .getMethod("openBookScreen", ItemStack.class)
                        .invoke(null, stack);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        return TypedActionResult.success(stack, world.isClient);
    }

    private static void ensureBookNbt(ItemStack stack) {
        NbtCompound tag = stack.getOrCreateNbt();
        if (!tag.contains("pages")) {
            NbtList pages = new NbtList();
            pages.add(NbtString.of(Text.Serializer.toJson(Text.literal(""))));
            tag.put("pages", pages);
        }
        if (!tag.contains("title")) tag.putString("title", "Printed Page");
        if (!tag.contains("author")) tag.putString("author", "Printing Press");
    }
}
