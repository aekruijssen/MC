package akru.villagers.client.screen;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * A dropdown: a button showing the chosen option that opens a list beneath it (or above, near the
 * bottom of the screen). Typing filters the list; the wheel scrolls it; Enter takes the first match
 * and Escape closes it. The screen draws the open list last and gives it input first.
 */
public final class Dropdown {
	public record Option(String value, String label) {
	}

	static final int ROW = 12;
	static final int MAX_ROWS = 12;

	final ButtonWidget button;
	private final List<Option> options;
	private final Consumer<String> onChoose;
	private String value;
	private String filter = "";
	private int scroll;
	private boolean open;

	public Dropdown(int x, int y, int w, int h, List<Option> options, String value, Consumer<String> onChoose) {
		this.options = options;
		this.value = value;
		this.onChoose = onChoose;
		this.button = ButtonWidget.builder(Text.literal(""), b -> toggle()).dimensions(x, y, w, h).build();
		refreshLabel();
	}

	public String value() {
		return value;
	}

	public boolean isOpen() {
		return open;
	}

	void toggle() {
		open = !open;
		filter = "";
		scroll = 0;
		if (open) {
			List<Option> shown = shown();
			for (int i = 0; i < shown.size(); i++) {
				if (shown.get(i).value().equals(value)) {
					scroll = Math.max(0, Math.min(i - MAX_ROWS / 2, shown.size() - MAX_ROWS));
				}
			}
		}
	}

	public void close() {
		open = false;
	}

	private void refreshLabel() {
		String label = options.stream().filter(o -> o.value().equals(value)).map(Option::label).findFirst().orElse(options.isEmpty() ? "(none)" : "?");
		button.setMessage(Text.literal(label + " ▾"));
	}

	List<Option> shown() {
		if (filter.isEmpty()) {
			return options;
		}
		String f = filter.toLowerCase(Locale.ROOT);
		List<Option> out = new ArrayList<>();
		for (Option o : options) {
			if (o.label().toLowerCase(Locale.ROOT).contains(f) || o.value().toLowerCase(Locale.ROOT).contains(f)) {
				out.add(o);
			}
		}
		return out;
	}

	private int width(TextRenderer tr) {
		int w = button.getWidth();
		for (Option o : options) {
			w = Math.max(w, tr.getWidth(o.label()) + 10);
		}
		return Math.min(w, 300);
	}

	/** {x, y, w, h} of the open list: a filter row, then the options. */
	private int[] box(TextRenderer tr, int screenHeight) {
		int rows = Math.min(MAX_ROWS, Math.max(1, shown().size()));
		int h = (rows + 1) * ROW + 2;
		int y = button.getY() + button.getHeight();
		if (y + h > screenHeight - 2) {
			y = Math.max(2, button.getY() - h);
		}
		return new int[]{button.getX(), y, width(tr), h};
	}

	void render(DrawContext ctx, TextRenderer tr, int mouseX, int mouseY, int screenHeight) {
		if (!open) {
			return;
		}
		int[] b = box(tr, screenHeight);
		ctx.getMatrices().push();
		ctx.getMatrices().translate(0, 0, 400);
		ctx.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1] + b[3] + 1, 0xFFAAAAAA);
		ctx.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], 0xF0101018);
		ctx.drawText(tr, filter.isEmpty() ? "Type to filter…" : "Filter: " + filter + "_", b[0] + 3, b[1] + 2, filter.isEmpty() ? 0x777777 : 0xFFD27F, false);
		List<Option> shown = shown();
		scroll = Math.max(0, Math.min(scroll, Math.max(0, shown.size() - MAX_ROWS)));
		for (int i = 0; i < Math.min(MAX_ROWS, shown.size() - scroll); i++) {
			Option o = shown.get(scroll + i);
			int y = b[1] + (i + 1) * ROW + 1;
			boolean hover = mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= y && mouseY < y + ROW;
			if (hover) {
				ctx.fill(b[0], y, b[0] + b[2], y + ROW, 0xFF3A3A55);
			}
			int colour = o.value().equals(value) ? 0xFFD27F : 0xFFFFFF;
			ctx.drawText(tr, tr.trimToWidth(o.label(), b[2] - 6), b[0] + 3, y + 2, colour, false);
		}
		if (shown.isEmpty()) {
			ctx.drawText(tr, "Nothing matches", b[0] + 3, b[1] + ROW + 3, 0x777777, false);
		}
		if (shown.size() > MAX_ROWS) {
			int track = MAX_ROWS * ROW;
			int bar = Math.max(6, track * MAX_ROWS / shown.size());
			int barY = b[1] + ROW + (track - bar) * scroll / Math.max(1, shown.size() - MAX_ROWS);
			ctx.fill(b[0] + b[2] - 2, barY, b[0] + b[2], barY + bar, 0xFF888888);
		}
		ctx.getMatrices().pop();
	}

	/** Handles a click while open; any click closes it. */
	boolean click(TextRenderer tr, double mouseX, double mouseY, int screenHeight) {
		int[] b = box(tr, screenHeight);
		if (mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] + ROW && mouseY < b[1] + b[3]) {
			int i = (int) ((mouseY - b[1] - ROW - 1) / ROW) + scroll;
			List<Option> shown = shown();
			if (i >= 0 && i < shown.size()) {
				choose(shown.get(i).value());
			}
		}
		open = false;
		return true;
	}

	void scroll(double amount) {
		scroll -= (int) Math.signum(amount) * 2;
	}

	boolean key(int keyCode) {
		switch (keyCode) {
			case GLFW.GLFW_KEY_ESCAPE -> open = false;
			case GLFW.GLFW_KEY_BACKSPACE -> filter = filter.isEmpty() ? "" : filter.substring(0, filter.length() - 1);
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
				List<Option> shown = shown();
				if (!shown.isEmpty()) {
					choose(shown.get(0).value());
				}
				open = false;
			}
			default -> {
				return true;
			}
		}
		scroll = 0;
		return true;
	}

	void type(char c) {
		if (c >= ' ' && filter.length() < 30) {
			filter += c;
			scroll = 0;
		}
	}

	public void set(String v) {
		value = v;
		refreshLabel();
	}

	private void choose(String v) {
		set(v);
		onChoose.accept(v);
	}
}
