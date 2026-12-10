package akru.modid.client.screen;

import akru.modid.screen.PrintingPressScreenHandler;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public class PrintingPressScreen extends HandledScreen<PrintingPressScreenHandler> {
    private static final Identifier TEXTURE =
    new Identifier("printingpress", "textures/gui/printing_press.png");
    
    private static final Identifier PROGRESS_TEX =
            new Identifier("printingpress", "textures/gui/progress_segments.png");
    
    private static final Identifier HIGHLIGHT_TEX =
            new Identifier("printingpress", "textures/gui/highlight.png");

    // texture dimensions
    private static final int PROG_TEX_W = 64;
    private static final int PROG_TEX_H = 16;

    // sprite UVs in progress_segments.png
    private static final int UV_LEFT_EMPTY_X = 0;   // 16x16 left filled cap
    private static final int UV_LEFT_EMPTY_Y = 0;

    private static final int UV_MID_FILL_X   = 16;  // 8x16 interior bar (all bars use this)
    private static final int UV_MID_FILL_Y   = 0;

    private static final int UV_RIGHT_FILL_X = 48;  // 16x16 right filled cap
    private static final int UV_RIGHT_FILL_Y = 0;

    // geometry
    private static final int BAR_H = 16;
    private static final int LEFT_W = 16;
    private static final int SEG_W = 8;
    private static final int RIGHT_W = 16;

    /**
     * How many 8x16 interior segments your bar has between the 16px caps.
     * Progression: L(10%) -> 1(30%) -> 2(50%) -> 3(70%) -> 4(90%) -> R(95%)
     * Width: 16 (left cap) + 32 (4×8 segments) + 16 (right cap at 95%+)
     */
    private static final int INNER_SEGMENTS = 4;

    /**
     * Where the bar starts within the GUI (relative to GUI top-left x,y).
     * This should be the top-left of the LEFT 16x16 piece.
     * Unfilled bar: top-left (88,40) to bottom-right (152,56) = 64×16 pixels
     * Note: If filled segments still appear misaligned, check progress_segments.png
     * for any extra padding/borders around the sprites
     */
    private static final int BAR_OFF_X = 88;
    private static final int BAR_OFF_Y = 41;

    public PrintingPressScreen(PrintingPressScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = 200;
        this.backgroundHeight = 186;
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        int x = (this.width - this.backgroundWidth) / 2;
        int y = (this.height - this.backgroundHeight) / 2;

        // Draw main GUI background
        context.drawTexture(
                TEXTURE,
                x, y,                 // screen x,y
                0, 0,                 // u,v
                this.backgroundWidth, // region width
                this.backgroundHeight,// region height
                this.backgroundWidth, // texture width
                this.backgroundHeight // texture height
        );

        // Draw segmented progress bar
        drawSkinnedProgressBar(context, x, y);
    }

    private void drawSkinnedProgressBar(DrawContext ctx, int guiX, int guiY) {
        int barX = guiX + BAR_OFF_X;
        int barY = guiY + BAR_OFF_Y;

        // Compute progress percentage
        // (GUI background already has the empty bar, we just overlay filled segments)
        int prog = this.handler.getProgress();
        int max = Math.max(1, this.handler.getMaxProgress());
        double percent = prog / (double) max;
        
        if (percent < 0.125) return; // No progress until 12.5%

        // 1) Draw the LEFT filled cap (16x16 at UV 0,0) at 12.5% progress
        drawTex(ctx, PROGRESS_TEX, barX, barY, UV_LEFT_EMPTY_X, UV_LEFT_EMPTY_Y, LEFT_W, BAR_H);

        // 2) Determine how many interior bars to show based on thresholds
        int filledBars = 0;
        if (percent >= 0.25) filledBars = 1;    // First bar at 25%
        if (percent >= 0.50) filledBars = 2;    // Second bar at 50%
        if (percent >= 0.625) filledBars = 3;   // Third bar at 62.5%
        if (percent >= 0.75) filledBars = 4;    // Fourth bar at 75%
        
        // 3) Draw the filled interior bars (all use same 8x16 sprite at UV 16,0)
        for (int i = 0; i < filledBars; i++) {
            int dstX = barX + LEFT_W + i * SEG_W;
            drawTex(ctx, PROGRESS_TEX, dstX, barY, UV_MID_FILL_X, UV_MID_FILL_Y, SEG_W, BAR_H);
        }

        // 4) Draw the filled RIGHT edge cap (16x16 at UV 48,0) at 87.5% progress
        if (percent >= 0.875) {
            int rightX = barX + LEFT_W + INNER_SEGMENTS * SEG_W;
            drawTex(ctx, PROGRESS_TEX, rightX, barY, UV_RIGHT_FILL_X, UV_RIGHT_FILL_Y, RIGHT_W, BAR_H);
        }
    }

    private static void drawTex(DrawContext ctx, Identifier tex,
                                int x, int y, int u, int v, int w, int h) {
        ctx.drawTexture(tex, x, y, u, v, w, h, PROG_TEX_W, PROG_TEX_H);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        // Draw title and inventory labels in white instead of default grey
        context.drawText(this.textRenderer, this.title, this.titleX, this.titleY, 0xFFFFFF, false);
        context.drawText(this.textRenderer, this.playerInventoryTitle, this.playerInventoryTitleX, this.playerInventoryTitleY, 0xFFFFFF, false);
    }

    @Override
    protected void init() {
        super.init();
        this.titleX = 16;
        this.titleY = 8;
        this.playerInventoryTitleX = 16;
        this.playerInventoryTitleY = 80;

        int x = (width - backgroundWidth) / 2;
        int y = (height - backgroundHeight) / 2;

        this.addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                Text.literal("Edit"),
                btn -> {
                    this.client.setScreen(new DraftEditorScreen(this, this.handler.getPos()));
                }
        ).dimensions(x + 152, y + 6, 40, 16).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        
        // Draw custom slot highlight over the default one
        if (this.focusedSlot != null) {
            int x = (this.width - this.backgroundWidth) / 2;
            int y = (this.height - this.backgroundHeight) / 2;
            // Enable blending for transparency
            context.drawTexture(HIGHLIGHT_TEX, 
                x + this.focusedSlot.x, 
                y + this.focusedSlot.y, 
                0, 0, 16, 16, 16, 16);
        }
        
        drawMouseoverTooltip(context, mouseX, mouseY);

        int x = (this.width - this.backgroundWidth) / 2;
        int y = (this.height - this.backgroundHeight) / 2;

        var paper = this.handler.getSlot(1).getStack();
        var binding = this.handler.getSlot(2).getStack();
        var ink = this.handler.getSlot(3).getStack();

        if (!paper.isEmpty()) {
            int maxByPaper = paper.getCount();
            int maxByInk = ink.isEmpty() ? 0 : ink.getCount();

            boolean wantsBook = !binding.isEmpty() && binding.isOf(net.minecraft.item.Items.LEATHER);
            boolean wantsNews = !binding.isEmpty() && binding.isOf(net.minecraft.item.Items.STRING);

            int maxByBinding = Integer.MAX_VALUE;
            String label;

            if (wantsBook) { maxByBinding = binding.getCount(); label = "book"; }
            else if (wantsNews) { maxByBinding = binding.getCount(); label = "newspaper"; }
            else { label = "page"; }

            int canMake = Math.min(maxByPaper, Math.min(maxByInk, maxByBinding));

            // special rule you requested:
            // - if no paper: show nothing (handled above)
            // - if no ink: show "0 pages" (even if book/newspaper)
            String text = (ink.isEmpty())
                    ? "0 pages"
                    : canMake + " " + label + (canMake == 1 ? "" : "s");

            int tx = x + 88;   // adjust near your bar
            int ty = y + 56;   // beneath the bar
            context.drawTextWithShadow(this.textRenderer, text, tx, ty, 0xFFFFFF);
        }
    }
}