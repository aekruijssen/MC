package akru.villagers.net;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/**
 * Builder for a tabbed screen's content, sent to the client as NBT. The client just renders it, so
 * new info can be added on the server without client changes.
 * <p>
 * Line styles: {@code h} header, {@code kv} label + value, {@code t} plain text, {@code todo} planned
 * feature placeholder. Any line can carry a link to another view.
 */
public final class ViewModel {
	private final NbtCompound root = new NbtCompound();
	private final NbtList tabs = new NbtList();
	private NbtList currentLines;

	public ViewModel(String title, String subtitle) {
		root.putString("title", title);
		root.putString("subtitle", subtitle);
		root.put("tabs", tabs);
	}

	public ViewModel tab(String name) {
		NbtCompound tab = new NbtCompound();
		tab.putString("name", name);
		currentLines = new NbtList();
		tab.put("lines", currentLines);
		tabs.add(tab);
		return this;
	}

	public ViewModel header(String text) {
		return line("h", null, text, null, null);
	}

	public ViewModel kv(String key, String value) {
		return line("kv", key, value, null, null);
	}

	public ViewModel kvLink(String key, String value, ViewKind kind, String target) {
		return line("kv", key, value, kind, target);
	}

	public ViewModel text(String text) {
		return line("t", null, text, null, null);
	}

	public ViewModel link(String text, ViewKind kind, String target) {
		return line("t", null, text, kind, target);
	}

	public ViewModel todo(String text) {
		return line("todo", null, text, null, null);
	}

	private ViewModel line(String style, String key, String value, ViewKind kind, String target) {
		if (currentLines == null) {
			tab("Overview");
		}
		NbtCompound line = new NbtCompound();
		line.putString("s", style);
		if (key != null) {
			line.putString("k", key);
		}
		line.putString("v", value == null ? "" : value);
		if (kind != null && target != null) {
			line.putString("lk", kind.name());
			line.putString("lt", target);
		}
		currentLines.add(line);
		return this;
	}

	public NbtCompound build() {
		return root;
	}
}
