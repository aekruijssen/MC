package akru.villagers.client.screen;

import akru.villagers.net.DebugPanel;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The ops' debug screen: tabs of actions down the left, the chosen action's settings on the right
 * (dropdowns for what to apply it to and how, boxes for amounts), a Run button, and what the
 * commands said below. Everything it offers comes from the server ({@link DebugPanel}); running an
 * action sends the matching /villagers command, which the server runs as if typed.
 */
public final class DebugScreen extends Screen {
	private static final int MARGIN = 8;
	private static final int ROW = 22;
	private static final int MAX_LOG = 300;

	// remembered while the game runs, so reopening picks up where you left off
	private static NbtCompound catalog = new NbtCompound();
	private static int group;
	private static final Map<String, Integer> actionOf = new HashMap<>();
	private static final Map<String, String> values = new HashMap<>();
	private static final List<LogLine> log = new ArrayList<>();
	private static int logScroll;

	private record LogLine(String text, int colour) {
	}

	private final List<Dropdown> dropdowns = new ArrayList<>();
	private int actionScroll;
	private int leftW;
	private int rightX;
	private int rightW;
	private int listTop;
	private int logTop;
	private String preview = "";
	private ButtonWidget runButton;

	private DebugScreen() {
		super(Text.literal("Villagers debug"));
	}

	public static void open(MinecraftClient client, NbtCompound newCatalog) {
		catalog = newCatalog;
		client.setScreen(new DebugScreen());
	}

	/** The server's answer to a command: its output, and the catalog again (names and lists may have changed). */
	public static void result(MinecraftClient client, NbtCompound result) {
		for (NbtElement e : result.getList("lines", NbtElement.COMPOUND_TYPE)) {
			NbtCompound l = (NbtCompound) e;
			add(l.getString("t"), l.getBoolean("e") ? 0xFF7777 : 0xFFFFFF);
		}
		if (result.contains("catalog")) {
			catalog = result.getCompound("catalog");
		}
		if (client.currentScreen instanceof DebugScreen s) {
			s.clearAndInit();
		}
	}

	private static void add(String text, int colour) {
		for (String line : text.split("\n")) {
			log.add(new LogLine(line, colour));
		}
		while (log.size() > MAX_LOG) {
			log.remove(0);
		}
		logScroll = 0;
	}

	// ------------------------------------------------------------------ catalog access

	private List<String> groups() {
		List<String> out = new ArrayList<>();
		for (NbtElement e : catalog.getList("groups", NbtElement.STRING_TYPE)) {
			out.add(e.asString());
		}
		return out;
	}

	private List<NbtCompound> actions(String g) {
		List<NbtCompound> out = new ArrayList<>();
		for (NbtElement e : catalog.getList("actions", NbtElement.COMPOUND_TYPE)) {
			NbtCompound a = (NbtCompound) e;
			if (a.getString("group").equals(g)) {
				out.add(a);
			}
		}
		return out;
	}

	private static List<Dropdown.Option> list(String key) {
		List<Dropdown.Option> out = new ArrayList<>();
		for (NbtElement e : catalog.getList(key, NbtElement.COMPOUND_TYPE)) {
			NbtCompound o = (NbtCompound) e;
			out.add(new Dropdown.Option(o.getString("v"), o.getString("l")));
		}
		return out;
	}

	private static List<Dropdown.Option> options(NbtCompound p) {
		if (!p.contains("src")) {
			return list0(p.getList("options", NbtElement.COMPOUND_TYPE));
		}
		return switch (p.getString("src")) {
			case "village" -> {
				List<Dropdown.Option> out = new ArrayList<>();
				out.add(new Dropdown.Option("here", "The village you're in"));
				out.addAll(list("villages"));
				yield out;
			}
			case "villageId" -> list("villages");
			case "villager" -> list("villagers");
			case "player" -> list("players");
			case "state" -> list("states");
			default -> List.of();
		};
	}

	private static List<Dropdown.Option> list0(NbtList l) {
		List<Dropdown.Option> out = new ArrayList<>();
		for (NbtElement e : l) {
			NbtCompound o = (NbtCompound) e;
			out.add(new Dropdown.Option(o.getString("v"), o.getString("l")));
		}
		return out;
	}

	/** Villages, villagers and the like are shared between actions; amounts and kinds belong to each action. */
	private static String slot(NbtCompound action, NbtCompound p) {
		return p.contains("src") ? p.getString("key") : action.getString("label") + "/" + p.getString("key");
	}

	private static String current(NbtCompound action, NbtCompound p, List<Dropdown.Option> opts) {
		String v = values.get(slot(action, p));
		if (v != null && (opts == null || opts.stream().anyMatch(o -> o.value().equals(v)))) {
			return v;
		}
		String def = p.getString("def");
		if (opts == null) {
			return def;
		}
		if (opts.stream().anyMatch(o -> o.value().equals(def))) {
			return def;
		}
		if (p.getString("src").equals("villageId")) {
			// "with"/"from" another village: one that isn't here; otherwise the village you're in
			String here = String.valueOf(catalog.getInt("here"));
			boolean other = p.getString("key").equals("other");
			for (Dropdown.Option o : opts) {
				if (other != o.value().equals(here)) {
					return o.value();
				}
			}
		}
		return opts.isEmpty() ? "" : opts.get(0).value();
	}

	@org.jetbrains.annotations.Nullable
	private NbtCompound selected() {
		List<String> gs = groups();
		if (gs.isEmpty()) {
			return null;
		}
		group = Math.min(group, gs.size() - 1);
		List<NbtCompound> as = actions(gs.get(group));
		if (as.isEmpty()) {
			return null;
		}
		int i = Math.min(actionOf.getOrDefault(gs.get(group), 0), as.size() - 1);
		return as.get(i);
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		dropdowns.clear();
		leftW = Math.min(170, width / 3);
		rightX = MARGIN + leftW + 12;
		rightW = width - rightX - MARGIN;
		// group tabs
		List<String> gs = groups();
		int x = MARGIN;
		int y = 22;
		for (int i = 0; i < gs.size(); i++) {
			int w = textRenderer.getWidth(gs.get(i)) + 12;
			final int index = i;
			ButtonWidget b = ButtonWidget.builder(Text.literal(gs.get(i)), btn -> {
				group = index;
				actionScroll = 0;
				clearAndInit();
			}).dimensions(x, y, w, 16).build();
			b.active = i != group;
			addDrawableChild(b);
			x += w + 2;
		}
		addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> close()).dimensions(width - MARGIN - 50, 4, 50, 16).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Clear log"), b -> {
			log.clear();
			logScroll = 0;
		}).dimensions(width - MARGIN - 50 - 64, 4, 60, 16).build());
		listTop = y + 22;
		if (gs.isEmpty()) {
			return;
		}
		// the group's actions
		String g = gs.get(group);
		List<NbtCompound> as = actions(g);
		int rows = Math.max(1, (height - listTop - MARGIN) / 20);
		actionScroll = Math.max(0, Math.min(actionScroll, Math.max(0, as.size() - rows)));
		int chosen = Math.min(actionOf.getOrDefault(g, 0), Math.max(0, as.size() - 1));
		for (int i = actionScroll; i < Math.min(as.size(), actionScroll + rows); i++) {
			final int index = i;
			ButtonWidget b = ButtonWidget.builder(Text.literal(textRenderer.trimToWidth(as.get(i).getString("label"), leftW - 8)), btn -> {
				actionOf.put(g, index);
				clearAndInit();
			}).dimensions(MARGIN, listTop + (i - actionScroll) * 20, leftW, 18).build();
			b.active = i != chosen;
			addDrawableChild(b);
		}
		// the chosen action's settings
		NbtCompound action = selected();
		if (action == null) {
			return;
		}
		int top = listTop + 14 + 10 * Math.min(3, textRenderer.wrapLines(Text.literal(action.getString("help")), rightW).size()) + 6;
		int labelW = 110;
		int fieldW = Math.max(80, Math.min(220, rightW - labelW));
		NbtList params = action.getList("params", NbtElement.COMPOUND_TYPE);
		for (int i = 0; i < params.size(); i++) {
			NbtCompound p = params.getCompound(i);
			int py = top + i * ROW;
			String slot = slot(action, p);
			if (p.getString("type").equals("choice")) {
				List<Dropdown.Option> opts = options(p);
				String v = current(action, p, opts);
				values.put(slot, v);
				Dropdown d = new Dropdown(rightX + labelW, py, fieldW, 18, opts, v, chosenValue -> {
					values.put(slot, chosenValue);
					updatePreview();
				});
				dropdowns.add(d);
				addDrawableChild(d.button);
			} else {
				TextFieldWidget f = new TextFieldWidget(textRenderer, rightX + labelW + 1, py + 1, fieldW - 2, 16, Text.literal(p.getString("label")));
				f.setMaxLength(p.getString("type").equals("number") ? 12 : 40);
				if (p.getString("type").equals("number")) {
					f.setTextPredicate(s -> s.matches("-?\\d*(\\.\\d*)?"));
				}
				f.setText(current(action, p, null));
				values.put(slot, f.getText());
				f.setChangedListener(s -> {
					values.put(slot, s);
					updatePreview();
				});
				addDrawableChild(f);
			}
		}
		int runY = top + params.size() * ROW + 4;
		runButton = ButtonWidget.builder(Text.literal("Run"), b -> run()).dimensions(rightX, runY, 70, 20).build();
		addDrawableChild(runButton);
		logTop = runY + 30;
		updatePreview();
	}

	private void updatePreview() {
		NbtCompound action = selected();
		preview = action == null ? "" : "/" + fill(action);
	}

	private String fill(NbtCompound action) {
		String out = action.getString("cmd");
		for (NbtElement e : action.getList("params", NbtElement.COMPOUND_TYPE)) {
			NbtCompound p = (NbtCompound) e;
			String v = values.getOrDefault(slot(action, p), p.getString("def"));
			out = out.replace("{" + p.getString("key") + "}", v.replace('\n', ' ').trim().isEmpty() && !p.getString("type").equals("choice") ? "" : v.replace('\n', ' '));
		}
		return out.trim();
	}

	/** Checks the settings, then sends the command. */
	private void run() {
		NbtCompound action = selected();
		if (action == null) {
			return;
		}
		for (NbtElement e : action.getList("params", NbtElement.COMPOUND_TYPE)) {
			NbtCompound p = (NbtCompound) e;
			String v = values.getOrDefault(slot(action, p), "").trim();
			String label = p.getString("label");
			switch (p.getString("type")) {
				case "number" -> {
					double d;
					try {
						d = Double.parseDouble(v);
					} catch (NumberFormatException ex) {
						add(label + ": a number, please.", 0xFF7777);
						return;
					}
					if (d < p.getDouble("min") || d > p.getDouble("max")) {
						add(label + ": between " + fmt(p.getDouble("min")) + " and " + fmt(p.getDouble("max")) + ".", 0xFF7777);
						return;
					}
					if (p.getBoolean("int") && d != Math.rint(d)) {
						add(label + ": a whole number, please.", 0xFF7777);
						return;
					}
				}
				case "text" -> {
					if (v.isEmpty()) {
						add(label + ": fill it in first.", 0xFF7777);
						return;
					}
				}
				default -> {
					if (v.isEmpty() && options(p).isEmpty()) {
						add(label + ": there's nothing to choose from yet.", 0xFF7777);
						return;
					}
				}
			}
		}
		String command = fill(action);
		add("> /" + command, 0x7FC8FF);
		if (!ClientPlayNetworking.canSend(DebugPanel.RUN)) {
			add("The server doesn't have the Villagers mod.", 0xFF7777);
			return;
		}
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(command, 512);
		ClientPlayNetworking.send(DebugPanel.RUN, buf);
	}

	private static String fmt(double d) {
		return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.1f", d);
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		renderBackground(ctx);
		ctx.drawText(textRenderer, "Villagers debug", MARGIN, 8, 0xFFD27F, true);
		int here = catalog.getInt("here");
		String where = here < 0 ? "Not in a village" : "In " + list("villages").stream().filter(o -> o.value().equals(String.valueOf(here)))
				.map(Dropdown.Option::label).findFirst().orElse("#" + here);
		ctx.drawText(textRenderer, where, MARGIN + textRenderer.getWidth("Villagers debug") + 12, 8, 0xAAAAAA, false);
		ctx.fill(rightX - 6, listTop - 2, rightX - 5, height - MARGIN, 0x60FFFFFF);
		NbtCompound action = selected();
		if (action != null) {
			ctx.drawText(textRenderer, action.getString("label"), rightX, listTop, 0xFFD27F, false);
			int y = listTop + 12;
			List<OrderedText> help = textRenderer.wrapLines(Text.literal(action.getString("help")), rightW);
			for (int i = 0; i < Math.min(3, help.size()); i++, y += 10) {
				ctx.drawText(textRenderer, help.get(i), rightX, y, 0xAAAAAA, false);
			}
			NbtList params = action.getList("params", NbtElement.COMPOUND_TYPE);
			int top = listTop + 14 + 10 * Math.min(3, help.size()) + 6;
			for (int i = 0; i < params.size(); i++) {
				ctx.drawText(textRenderer, params.getCompound(i).getString("label"), rightX, top + i * ROW + 5, 0xDDDDDD, false);
			}
			if (runButton != null) {
				ctx.drawText(textRenderer, textRenderer.trimToWidth(preview, rightW - 80), rightX + 78, runButton.getY() + 6, 0x888888, false);
			}
			drawLog(ctx);
		}
		super.render(ctx, mouseX, mouseY, delta);
		for (Dropdown d : dropdowns) {
			d.render(ctx, textRenderer, mouseX, mouseY, height);
		}
	}

	private void drawLog(DrawContext ctx) {
		int bottom = height - MARGIN;
		if (logTop >= bottom - 12) {
			return;
		}
		ctx.fill(rightX - 2, logTop - 2, rightX + rightW, bottom, 0x80000000);
		List<LogLine> wrapped = new ArrayList<>();
		for (LogLine l : log) {
			for (OrderedText t : textRenderer.wrapLines(Text.literal(l.text()), rightW - 6)) {
				StringBuilder sb = new StringBuilder();
				t.accept((index, style, codePoint) -> {
					sb.appendCodePoint(codePoint);
					return true;
				});
				wrapped.add(new LogLine(sb.toString(), l.colour()));
			}
		}
		int rows = (bottom - logTop - 2) / 10;
		logScroll = Math.max(0, Math.min(logScroll, Math.max(0, wrapped.size() - rows)));
		int end = wrapped.size() - logScroll;
		int start = Math.max(0, end - rows);
		int y = logTop;
		if (wrapped.isEmpty()) {
			ctx.drawText(textRenderer, "What the commands say shows here.", rightX + 2, y, 0x666666, false);
		}
		for (int i = start; i < end; i++, y += 10) {
			ctx.drawText(textRenderer, wrapped.get(i).text(), rightX + 2, y, wrapped.get(i).colour(), false);
		}
	}

	// ------------------------------------------------------------------ input: an open dropdown comes first

	@org.jetbrains.annotations.Nullable
	private Dropdown openDropdown() {
		for (Dropdown d : dropdowns) {
			if (d.isOpen()) {
				return d;
			}
		}
		return null;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		Dropdown open = openDropdown();
		if (open != null) {
			// a click anywhere picks from the list or closes it; it never reaches what's underneath
			open.click(textRenderer, mouseX, mouseY, height);
			return true;
		}
		for (Dropdown d : dropdowns) {
			if (d.button.isMouseOver(mouseX, mouseY)) {
				dropdowns.forEach(o -> {
					if (o != d) {
						o.close();
					}
				});
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		Dropdown open = openDropdown();
		if (open != null) {
			open.scroll(amount);
			return true;
		}
		if (mouseX < rightX) {
			actionScroll -= (int) Math.signum(amount);
			clearAndInit();
			return true;
		}
		if (mouseY >= logTop) {
			logScroll += (int) Math.signum(amount) * 3;
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		Dropdown open = openDropdown();
		if (open != null) {
			return open.key(keyCode);
		}
		if ((keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) && getFocused() instanceof TextFieldWidget) {
			run();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean charTyped(char chr, int modifiers) {
		Dropdown open = openDropdown();
		if (open != null) {
			open.type(chr);
			return true;
		}
		return super.charTyped(chr, modifiers);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
