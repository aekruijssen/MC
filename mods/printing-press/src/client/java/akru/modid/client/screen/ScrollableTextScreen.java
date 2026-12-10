package akru.modid.client.screen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

public class ScrollableTextScreen extends Screen {
    private static final Identifier PAGE_TEXTURE = new Identifier("printingpress", "textures/gui/page.png");
    
    private final Text title;
    private final String content;

    private int scrollPx = 0;
    private int boxX, boxY, boxW, boxH;

    public ScrollableTextScreen(Text title, String content) {
        super(title);
        this.title = title;
        this.content = content == null ? "" : content;
    }

    @Override
    protected void init() {
        int pad = 16;
        // 3:4 aspect ratio (width:height)
        boxH = Math.min(320, this.height - 70);
        boxW = (boxH * 3) / 4; // 3:4 ratio
        boxX = (this.width - boxW) / 2;
        boxY = 30;

        addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                Text.literal("Close"),
                b -> this.close()
        ).dimensions(boxX, boxY + boxH + 10, 70, 20).build());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        scrollPx = Math.max(0, scrollPx - (int)(amount * 12));
        return true;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(null);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.renderBackground(ctx);

        // Draw custom page texture first (background)
        ctx.drawTexture(PAGE_TEXTURE, boxX, boxY, 0, 0, boxW, boxH, boxW, boxH);

        // Draw widgets (button) before text so text is on top
        super.render(ctx, mouseX, mouseY, delta);

        ctx.drawTextWithShadow(this.textRenderer, title.getString(), boxX, boxY - 18, 0xFFFFFF);

        // Increased margins to avoid overlapping borders
        int textPadding = 32; // Padding from edges
        int topMargin = 20;   // Top margin
        int bottomMargin = 20; // Bottom margin
        
        int lineW = boxW - (textPadding * 2);
        List<OrderedText> lines = this.textRenderer.wrapLines(Text.literal(content), lineW);

        // Draw text LAST so it appears on top of everything
        int y = boxY + topMargin - scrollPx;
        for (OrderedText line : lines) {
            if (y > boxY + boxH - bottomMargin) break;
            if (y >= boxY + topMargin) ctx.drawText(this.textRenderer, line, boxX + textPadding, y, 0x202020, false);
            y += this.textRenderer.fontHeight + 2;
        }
    }
}
