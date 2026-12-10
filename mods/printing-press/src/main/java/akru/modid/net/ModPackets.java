package akru.modid.net;

import akru.modid.PrintingPress;
import akru.modid.blockentity.PrintingPressBlockEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class ModPackets {
    public static final Identifier SET_DRAFT_TEXT = new Identifier(PrintingPress.MOD_ID, "set_draft_text");

    public static final Identifier SAVE_DRAFT_ITEM = new Identifier(PrintingPress.MOD_ID, "save_draft_item");
    
    public static void registerC2S() {
        ServerPlayNetworking.registerGlobalReceiver(SET_DRAFT_TEXT, (server, player, handler, buf, responseSender) -> {
            BlockPos pos = buf.readBlockPos();
            String text = buf.readString(32767);

            server.execute(() -> handle(player, pos, text));
        });

        ServerPlayNetworking.registerGlobalReceiver(SAVE_DRAFT_ITEM, (server, player, handler, buf, responseSender) -> {
            String title = buf.readString(32767);
            String text = buf.readString(32767);

            server.execute(() -> {
                // Validate: pen in mainhand, paper in offhand
                net.minecraft.item.ItemStack main = player.getMainHandStack();
                net.minecraft.item.ItemStack off = player.getOffHandStack();

                if (!main.isOf(akru.modid.registry.ModItems.PEN)) return;
                if (!off.isOf(net.minecraft.item.Items.PAPER)) return;

                // Convert 1 paper -> 1 draft item in OFFHAND
                net.minecraft.item.ItemStack draft = new net.minecraft.item.ItemStack(akru.modid.registry.ModItems.DRAFT);
                NbtCompound tag = draft.getOrCreateNbt();
                tag.putString("DraftText", text);

                // also add book-like pages so it's readable immediately
                tag.putString("title", title);
                tag.putString("author", player.getName().getString());
                net.minecraft.nbt.NbtList pages = new net.minecraft.nbt.NbtList();
                String json = net.minecraft.text.Text.Serializer.toJson(net.minecraft.text.Text.literal(text));
                pages.add(net.minecraft.nbt.NbtString.of(json));
                tag.put("pages", pages);

                // Set custom display name: "Draft [title]"
                draft.setCustomName(net.minecraft.text.Text.literal("Draft " + title));

                off.decrement(1);

                // Put draft into offhand if now empty; else try to insert
                if (player.getOffHandStack().isEmpty()) {
                    player.setStackInHand(net.minecraft.util.Hand.OFF_HAND, draft);
                } else {
                    // Insert into inventory (fallback)
                    if (!player.getInventory().insertStack(draft)) {
                        player.dropItem(draft, false);
                    }
                }
            });
        });
    }

    private static void handle(ServerPlayerEntity player, BlockPos pos, String text) {
        if (player.getWorld().getBlockEntity(pos) instanceof PrintingPressBlockEntity be) {
            be.setDraftText(text);
        }
    }

    private ModPackets() {}
}