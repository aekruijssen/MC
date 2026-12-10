package akru.modid.client.screen;

import akru.modid.net.ModPackets;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

public class DraftItemEditorScreen extends Screen {
    private String text = "";
    private int scrollPx = 0;
    private TextFieldWidget titleField;

    // layout
    private int boxX, boxY, boxW, boxH;

    public DraftItemEditorScreen(net.minecraft.item.ItemStack offhandPaperCopy) {
        super(Text.literal("Write Draft"));
    }

    @Override
    protected void init() {
        int pad = 16;
        boxW = Math.min(420, this.width - pad * 2);
        boxH = Math.min(220, this.height - 90);
        boxX = (this.width - boxW) / 2;
        boxY = 50; // Lower to make room for title field

        // Title input field
        titleField = new TextFieldWidget(this.textRenderer, boxX, boxY - 30, boxW, 20, Text.literal("Title"));
        titleField.setMaxLength(32);
        titleField.setPlaceholder(Text.literal("Enter draft title..."));
        titleField.setFocused(true);
        setInitialFocus(titleField);
        addDrawableChild(titleField);

        addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                Text.literal("Save"),
                b -> {
                    String title = titleField.getText().trim();
                    if (title.isEmpty()) title = "Untitled";
                    
                    PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
                    buf.writeString(title, 32767); // Send title first
                    buf.writeString(text, 32767);   // Then text
                    ClientPlayNetworking.send(ModPackets.SAVE_DRAFT_ITEM, buf);
                    this.close();
                }
        ).dimensions(boxX, boxY + boxH + 10, 70, 20).build());

        addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                Text.literal("Cancel"),
                b -> this.close()
        ).dimensions(boxX + 80, boxY + boxH + 10, 70, 20).build());
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(null);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Let widgets handle their own clicks first
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        
        // If clicking in the text area, unfocus title field
        if (mouseX >= boxX && mouseX <= boxX + boxW && 
            mouseY >= boxY && mouseY <= boxY + boxH) {
            if (titleField != null) {
                titleField.setFocused(false);
            }
        }
        
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        scrollPx = Math.max(0, scrollPx - (int)(amount * 12));
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        // If title field is focused, let it handle input
        if (titleField != null && titleField.isFocused()) {
            return titleField.charTyped(chr, modifiers);
        }
        
        // Otherwise, add to main text area
        if (chr >= 32) {
            text += chr;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // If title field is focused, let it handle most keys
        if (titleField != null && titleField.isFocused()) {
            // ESC should still close
            if (keyCode == 256) { // GLFW_KEY_ESCAPE
                this.close();
                return true;
            }
            return titleField.keyPressed(keyCode, scanCode, modifiers);
        }
        
        // Main text area key handling
        // ESC
        if (keyCode == 256) { // GLFW_KEY_ESCAPE
            this.close();
            return true;
        }

        // Backspace
        if (keyCode == 259) { // GLFW_KEY_BACKSPACE
            if (!text.isEmpty()) text = text.substring(0, text.length() - 1);
            return true;
        }

        // Enter -> newline
        if (keyCode == 257 || keyCode == 335) { // GLFW_KEY_ENTER / KP_ENTER
            text += "\n";
            return true;
        }

        // Paste (Ctrl+V on Windows/Linux, Cmd+V on Mac)
        if (Screen.isPaste(keyCode)) {
            String clip = MinecraftClient.getInstance().keyboard.getClipboard();
            if (clip != null && !clip.isEmpty()) text += clip;
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.renderBackground(ctx);

        // Draw title field label
        ctx.drawTextWithShadow(this.textRenderer, "Title:", boxX, boxY - 45, 0xFFFFFF);
        
        // simple panel (we'll skin later with Papernote)
        ctx.fill(boxX - 2, boxY - 2, boxX + boxW + 2, boxY + boxH + 2, 0xFF202020);
        ctx.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xFFF8F1DC);

        ctx.drawTextWithShadow(this.textRenderer, "Content:", boxX, boxY - 18, 0xFFFFFF);

        // wrap text to box width
        int lineW = boxW - 10;
        java.util.List<net.minecraft.text.OrderedText> wrapped = this.textRenderer.wrapLines(Text.literal(text), lineW);

        // render with scrolling
        int y = boxY + 6 - scrollPx;
        for (net.minecraft.text.OrderedText line : wrapped) {
            if (y > boxY + boxH - 10) break;
            if (y >= boxY) ctx.drawText(this.textRenderer, line, boxX + 6, y, 0x202020, false);
            y += this.textRenderer.fontHeight + 2;
        }

        super.render(ctx, mouseX, mouseY, delta);
    }
}