package akru.villagers.core;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

/**
 * Strings in NBT can't be longer than 65535 bytes when saved, and a village's society or the world
 * map, saved as JSON, can outgrow that. Long ones are stored as a list of pieces instead; short ones
 * stay plain strings, so older saves read as before.
 */
public final class LongStrings {
	/** Characters per piece: at most three bytes each when saved, so well under the limit. */
	public static final int PIECE = 20000;

	private LongStrings() {
	}

	public static void put(NbtCompound nbt, String key, String value) {
		if (value.length() <= PIECE) {
			nbt.putString(key, value);
			return;
		}
		NbtList list = new NbtList();
		for (int i = 0; i < value.length(); i += PIECE) {
			list.add(NbtString.of(value.substring(i, Math.min(value.length(), i + PIECE))));
		}
		nbt.put(key, list);
	}

	public static String get(NbtCompound nbt, String key) {
		if (nbt.contains(key, NbtElement.LIST_TYPE)) {
			NbtList list = nbt.getList(key, NbtElement.STRING_TYPE);
			StringBuilder b = new StringBuilder();
			for (int i = 0; i < list.size(); i++) {
				b.append(list.getString(i));
			}
			return b.toString();
		}
		return nbt.getString(key);
	}
}
