package akru.villagers.client.screen;

import akru.villagers.client.VillagersClient;
import akru.villagers.net.ViewKind;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Generic tabbed info screen. Renders whatever view the server sends (title, subtitle, tabs of
 * lines). Lines can link to other views; "Back" returns to the previous one.
 * <p>
 * Later phases can add custom tab renderers (family tree, map, charts) keyed by tab name.
 */
public final class TabbedInfoScreen extends Screen {
	private static final int PANEL_MAX_WIDTH = 420;
	private static final int LINE_HEIGHT = 11;
	private static final int TAB_HEIGHT = 16;

	private static final Deque<NbtCompound> HISTORY = new ArrayDeque<>();
	private static NbtCompound currentView;
	private static int rememberedTab;

	private final NbtCompound view;
	private int selectedTab;
	private double scroll;
	private int panelLeft;
	private int panelTop;
	private int panelWidth;
	private int panelBottom;
	private int contentTop;
	private final List<LinkArea> links = new ArrayList<>();

	private record LinkArea(int x1, int y1, int x2, int y2, ViewKind kind, String target) {
	}

	private TabbedInfoScreen(NbtCompound view, int tab) {
		super(Text.literal(view.getString("title")));
		this.view = view;
		this.selectedTab = tab;
	}

	/** Open a view received from the server. If a villagers screen is already open, the old view goes on the Back stack. */
	public static void show(MinecraftClient client, NbtCompound view) {
		int tab = 0;
		if (client.currentScreen instanceof TabbedInfoScreen open) {
			HISTORY.push(open.view);
			rememberedTab = open.selectedTab;
		} else {
			HISTORY.clear();
		}
		currentView = view;
		client.setScreen(new TabbedInfoScreen(view, tab));
	}

	private NbtList tabs() {
		return view.getList("tabs", NbtElement.COMPOUND_TYPE);
	}

	@Override
	protected void init() {
		panelWidth = Math.min(PANEL_MAX_WIDTH, width - 20);
		panelLeft = (width - panelWidth) / 2;
		panelTop = 10;
		panelBottom = height - 34;

		// tab buttons, wrapping onto extra rows when needed
		NbtList tabs = tabs();
		int x = panelLeft;
		int y = panelTop + 26;
		for (int i = 0; i < tabs.size(); i++) {
			String name = tabs.getCompound(i).getString("name");
			int w = textRenderer.getWidth(name) + 10;
			if (x + w > panelLeft + panelWidth) {
				x = panelLeft;
				y += TAB_HEIGHT + 2;
			}
			final int index = i;
			ButtonWidget button = ButtonWidget.builder(Text.literal(name), b -> selectTab(index))
					.dimensions(x, y, w, TAB_HEIGHT).build();
			button.active = i != selectedTab;
			addDrawableChild(button);
			x += w + 2;
		}
		contentTop = y + TAB_HEIGHT + 6;

		int buttonY = height - 26;
		if (!HISTORY.isEmpty()) {
			addDrawableChild(ButtonWidget.builder(Text.literal("< Back"), b -> back())
					.dimensions(panelLeft, buttonY, 70, 20).build());
		}
		addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> close())
				.dimensions(panelLeft + panelWidth - 70, buttonY, 70, 20).build());
	}

	private void selectTab(int index) {
		selectedTab = index;
		scroll = 0;
		clearAndInit();
	}

	private void back() {
		if (HISTORY.isEmpty()) {
			return;
		}
		NbtCompound previous = HISTORY.pop();
		currentView = previous;
		client.setScreen(new TabbedInfoScreen(previous, rememberedTab));
		rememberedTab = 0;
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		renderBackground(ctx);
		ctx.fill(panelLeft - 6, panelTop - 4, panelLeft + panelWidth + 6, panelBottom + 4, 0xC0101010);

		ctx.drawText(textRenderer, view.getString("title"), panelLeft, panelTop, 0xFFD27F, true);
		ctx.drawText(textRenderer, view.getString("subtitle"), panelLeft, panelTop + 12, 0xAAAAAA, false);

		super.render(ctx, mouseX, mouseY, delta);

		links.clear();
		NbtList tabs = tabs();
		if (tabs.isEmpty()) {
			return;
		}
		NbtList lines = tabs.getCompound(Math.min(selectedTab, tabs.size() - 1)).getList("lines", NbtElement.COMPOUND_TYPE);

		int keyWidth = 0;
		for (int i = 0; i < lines.size(); i++) {
			NbtCompound line = lines.getCompound(i);
			if (line.contains("k")) {
				keyWidth = Math.max(keyWidth, textRenderer.getWidth(line.getString("k")));
			}
		}
		keyWidth = Math.min(keyWidth + 8, panelWidth / 3);

		int contentHeight = lines.size() * LINE_HEIGHT;
		int visible = panelBottom - contentTop;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - visible)));

		ctx.enableScissor(panelLeft - 2, contentTop, panelLeft + panelWidth + 2, panelBottom);
		int y = contentTop - (int) scroll;
		for (int i = 0; i < lines.size(); i++, y += LINE_HEIGHT) {
			if (y + LINE_HEIGHT < contentTop || y > panelBottom) {
				continue;
			}
			NbtCompound line = lines.getCompound(i);
			String style = line.getString("s");
			String value = line.getString("v");
			boolean isLink = line.contains("lk");
			int valueX = panelLeft;
			switch (style) {
				case "h" -> {
					ctx.drawText(textRenderer, value, panelLeft, y + 1, 0xFFD27F, false);
					continue;
				}
				case "todo" -> {
					ctx.drawText(textRenderer, "· " + value, panelLeft, y, 0x777777, false);
					continue;
				}
				case "kv" -> {
					ctx.drawText(textRenderer, line.getString("k"), panelLeft, y, 0xAAAAAA, false);
					valueX = panelLeft + keyWidth;
				}
				default -> {
				}
			}
			String shown = textRenderer.trimToWidth(value, panelLeft + panelWidth - valueX);
			int w = textRenderer.getWidth(shown);
			boolean hovered = isLink && mouseX >= valueX && mouseX <= valueX + w && mouseY >= y && mouseY < y + LINE_HEIGHT
					&& mouseY >= contentTop && mouseY <= panelBottom;
			int color = isLink ? (hovered ? 0xFFFFAA : 0x7FC8FF) : 0xFFFFFF;
			ctx.drawText(textRenderer, shown, valueX, y, color, false);
			if (isLink) {
				ctx.fill(valueX, y + 9, valueX + w, y + 10, hovered ? 0xFFFFFFAA : 0x807FC8FF);
				try {
					links.add(new LinkArea(valueX, Math.max(y, contentTop), valueX + w, Math.min(y + LINE_HEIGHT, panelBottom),
							ViewKind.valueOf(line.getString("lk")), line.getString("lt")));
				} catch (IllegalArgumentException ignored) {
					// link kind from a newer server: not clickable
				}
			}
		}
		ctx.disableScissor();

		if (contentHeight > visible) {
			int barHeight = Math.max(10, visible * visible / contentHeight);
			int barY = contentTop + (int) ((visible - barHeight) * (scroll / (contentHeight - visible)));
			ctx.fill(panelLeft + panelWidth + 2, barY, panelLeft + panelWidth + 4, barY + barHeight, 0xFF888888);
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			for (LinkArea link : links) {
				if (mouseX >= link.x1() && mouseX <= link.x2() && mouseY >= link.y1() && mouseY < link.y2()) {
					VillagersClient.requestView(link.kind(), link.target());
					return true;
				}
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		scroll -= amount * LINE_HEIGHT * 3;
		return true;
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		HISTORY.clear();
		currentView = null;
		super.close();
	}
}
