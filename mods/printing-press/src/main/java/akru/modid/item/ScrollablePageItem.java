package akru.modid.item;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class ScrollablePageItem extends Item {
    public ScrollablePageItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        if (world.isClient && FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            try {
                NbtCompound tag = stack.getNbt();
                String text = (tag != null && tag.contains("DraftText")) ? tag.getString("DraftText") : "";
                String title = (tag != null && tag.contains("title")) ? tag.getString("title") : "Page";
                
                Class.forName("akru.modid.client.ScrollablePageClientHandler")
                    .getMethod("openScrollableReader", String.class, String.class)
                    .invoke(null, title, text);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        return TypedActionResult.success(stack, world.isClient);
    }
}
