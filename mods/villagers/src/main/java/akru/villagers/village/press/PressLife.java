package akru.villagers.village.press;

import akru.villagers.core.WorldData;
import akru.villagers.net.Views;
import akru.villagers.village.RuinLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageLife;
import akru.villagers.village.economy.Good;
import akru.villagers.world.Kingdom;
import akru.villagers.world.Kingdoms;
import akru.villagers.world.Relation;
import akru.villagers.world.WorldState;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The village's printing at its notice board: paper in hand for the news sheet, a book for its
 * chronicle, a book and quill for the record of its treaties, and in a realm, emeralds changed for the
 * realm's banknotes and back. Uses the Printing Press mod's newspaper and page when it's installed,
 * and written books and paper when it isn't.
 */
public final class PressLife {
	public static final String PRINTING_PRESS = "printingpress";
	/** The tag on a banknote. */
	public static final String NOTE = "villagers_note";

	private PressLife() {
	}

	public static boolean printingPress() {
		return FabricLoader.getInstance().isModLoaded(PRINTING_PRESS);
	}

	/** An item of the Printing Press mod, if it's installed, else {@code fallback}. */
	static Item item(String name, Item fallback) {
		if (!printingPress()) {
			return fallback;
		}
		Item i = Registries.ITEM.get(new Identifier(PRINTING_PRESS, name));
		return i == Items.AIR ? fallback : i;
	}

	/** A printed sheet or book: pages of JSON text, a title and an author, as written books and the Printing Press's papers both read. */
	public static ItemStack printed(Item item, String title, String author, List<String> pages) {
		ItemStack s = RuinLife.book(title, author, pages);
		if (item == Items.WRITTEN_BOOK) {
			return s;
		}
		ItemStack out = new ItemStack(item);
		out.setNbt(s.getNbt());
		out.setCustomName(Text.literal(title).styled(st -> st.withItalic(false)));
		return out;
	}

	/** What a player at the notice board with this in hand gets printed; null to do nothing. */
	@Nullable
	public static String use(WorldData data, Village v, ServerPlayerEntity player) {
		ItemStack hand = player.getMainHandStack();
		NbtCompound note = hand.getSubNbt(NOTE);
		if (note != null) {
			return redeem(data, v, player, hand, note); // (before paper: without the Printing Press, a note is paper)
		}
		if (hand.isOf(Items.PAPER)) {
			give(player, hand, newspaper(data, v));
			return "Here's this week's " + Press.paperName(v.name) + ".";
		}
		if (hand.isOf(Items.BOOK)) {
			give(player, hand, printed(Items.WRITTEN_BOOK, "The Chronicle of " + v.name, v.name, Press.chronicle(v.name, v.chronicle)));
			return "A copy of the chronicle of " + v.name + ", for you.";
		}
		if (hand.isOf(Items.WRITABLE_BOOK)) {
			give(player, hand, printed(Items.WRITTEN_BOOK, "Treaties of " + v.name, v.name, Press.treaties(v.name, dealings(data, v))));
			return "The record of our treaties and dealings, copied out for you.";
		}
		if (hand.isOf(Items.EMERALD) && v.economy != null) {
			Kingdom k = Kingdoms.of(data.world, v.id);
			if (k == null) {
				return null;
			}
			int n = hand.getCount();
			hand.decrement(n);
			v.economy.treasury += n;
			player.getInventory().offerOrDrop(note(k, n));
			data.markDirty();
			return "Changed for " + Press.noteName(k.coin, n) + " of the " + k.name + ".";
		}
		return null;
	}

	/** Takes one of the stack in hand and gives the printed thing. */
	static void give(ServerPlayerEntity player, ItemStack hand, ItemStack out) {
		if (!player.isCreative()) {
			hand.decrement(1);
		}
		player.getInventory().offerOrDrop(out);
	}

	public static ItemStack newspaper(WorldData data, Village v) {
		long day = VillageLife.dayIndex(data.calendar.now());
		List<String> news = new ArrayList<>();
		for (int i = data.world.news.size() - 1; i >= 0 && news.size() < Press.HEADLINES; i--) {
			WorldState.News n = data.world.news.get(i);
			if (n.from != v.id && n.heard.contains(v.id) && day - n.posted <= 28) {
				Village from = data.village(n.from);
				news.add((from == null ? "" : from.name + ": ") + n.text);
			}
		}
		List<String> home = new ArrayList<>(v.chronicle.subList(Math.max(0, v.chronicle.size() - Press.HOME_LINES), v.chronicle.size()));
		Map<String, Double> prices = new LinkedHashMap<>();
		if (v.economy != null) {
			for (Good g : new Good[]{Good.GRAIN, Good.PRODUCE, Good.MEAT, Good.FISH, Good.WOOD, Good.STONE, Good.WOOL, Good.TOOLS}) {
				prices.put(g.displayName(), v.economy.price(g));
			}
		}
		Kingdom k = Kingdoms.of(data.world, v.id);
		String realm = null;
		if (k != null) {
			Village capital = data.village(k.capital);
			realm = k.capital == v.id ? "We are the capital of the " + k.name + ", " + (k.members.size() - 1) + " villages owing us fealty."
					: "We are of the " + k.name + ", under " + (capital == null ? "its capital" : capital.name) + ".";
		}
		String date = Views.date(data.calendar.now());
		return printed(item("newspaper", Items.WRITTEN_BOOK), Press.paperName(v.name) + ", " + date, Press.paperName(v.name),
				Press.newspaper(v.name, date, news, home, prices, realm));
	}

	static List<Press.Dealing> dealings(WorldData data, Village v) {
		List<Press.Dealing> out = new ArrayList<>();
		for (Relation r : data.world.relationsOf(v.id)) {
			Village o = data.village(r.other(v.id));
			if (o == null) {
				continue;
			}
			String lordship = r.overlord == null ? null : r.overlord == v.id ? o.name + " is our vassal." : "We are the vassal of " + o.name + ".";
			List<String> memories = new ArrayList<>();
			for (int i = r.memories.size() - 1; i >= 0; i--) {
				memories.add(r.memories.get(i).date + ": " + r.memories.get(i).text);
			}
			out.add(new Press.Dealing(o.name, r.status.displayName(), r.treaties.stream().map(Relation.Treaty::displayName).toList(), lordship, memories));
		}
		return out;
	}

	/** Banknotes of a realm, {@code n} of them, one emerald each. */
	public static ItemStack note(Kingdom k, int n) {
		ItemStack s = new ItemStack(item("page", Items.PAPER), Math.max(1, n));
		NbtCompound tag = s.getOrCreateSubNbt(NOTE);
		tag.putInt("kingdom", k.id);
		tag.putString("realm", k.name);
		s.setCustomName(Text.literal(Press.noteName(k.coin, 1) + " note").styled(st -> st.withItalic(false).withColor(Formatting.GREEN)));
		NbtList lore = new NbtList();
		lore.add(NbtString.of(Text.Serializer.toJson(Text.literal("Good for one emerald anywhere in the " + k.name))));
		s.getOrCreateSubNbt("display").put("Lore", lore);
		s.getOrCreateNbt().putString("DraftText", "The treasury of the " + k.name + " promises to pay the bearer one emerald.");
		s.getOrCreateNbt().putString("title", Press.noteName(k.coin, 1) + " note");
		return s;
	}

	static String redeem(WorldData data, Village v, ServerPlayerEntity player, ItemStack hand, NbtCompound note) {
		int id = note.getInt("kingdom");
		Kingdom k = data.world.kingdoms.stream().filter(x -> x.id == id && x.name.equals(note.getString("realm"))).findFirst().orElse(null);
		if (k == null) {
			return "The " + note.getString("realm") + " is no more. Its notes are worth nothing now, except as a keepsake.";
		}
		if (!k.has(v.id)) {
			return "We don't take the notes of the " + k.name + " here.";
		}
		int n = hand.getCount();
		if (v.economy == null || v.economy.treasury < n) {
			return "The treasury can't pay out " + n + " emeralds just now. Come back another day.";
		}
		v.economy.treasury -= n;
		hand.decrement(n);
		player.getInventory().offerOrDrop(new ItemStack(Items.EMERALD, n));
		data.markDirty();
		return "Paid out " + n + " emerald" + (n == 1 ? "" : "s") + " for your notes.";
	}
}
