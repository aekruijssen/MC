package akru.modid.client.screen;

import akru.modid.net.ModPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import io.netty.buffer.Unpooled;

public class DraftEditorScreen extends Screen {
    private final Screen parent;
    private final BlockPos pressPos;
    private TextFieldWidget field;

    public DraftEditorScreen(Screen parent, BlockPos pressPos) {
        super(Text.literal("Edit Draft"));
        this.parent = parent;
        this.pressPos = pressPos;
    }

    @Override
    protected void init() {
        int boxW = 320;
        int boxH = 20;

        int x = (this.width - boxW) / 2;
        int y = 40;

        field = new TextFieldWidget(this.textRenderer, x, y, boxW, 20, Text.literal(""));
        field.setMaxLength(32767);
        this.addDrawableChild(field);

        this.addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                Text.literal("Save"),
                btn -> {
                    PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
                    buf.writeBlockPos(pressPos);
                    buf.writeString(field.getText());
                    ClientPlayNetworking.send(ModPackets.SET_DRAFT_TEXT, buf);
                    this.client.setScreen(parent);
                }
        ).dimensions(x, y + 30, 70, 20).build());

        this.addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                Text.literal("Cancel"),
                btn -> this.client.setScreen(parent)
        ).dimensions(x + 80, y + 30, 70, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        context.drawTextWithShadow(this.textRenderer, "Type or paste text:",  (this.width - 320)/2, 25, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }
}