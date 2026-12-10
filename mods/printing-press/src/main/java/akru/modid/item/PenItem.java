package akru.modid.item;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class PenItem extends Item {
    public PenItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack main = user.getStackInHand(hand);
        ItemStack off = user.getOffHandStack();

        // Only open if pen is in MAIN hand and paper is in OFF hand
        if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(main);
        if (!off.isOf(Items.PAPER)) return TypedActionResult.pass(main);

        if (world.isClient && FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            try {
                Class.forName("akru.modid.client.PenClientHandler")
                    .getMethod("openDraftEditor", ItemStack.class)
                    .invoke(null, off.copy());
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        return TypedActionResult.success(main, world.isClient);
    }
}