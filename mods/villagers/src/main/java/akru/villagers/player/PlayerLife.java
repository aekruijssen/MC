package akru.villagers.player;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.net.Views;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.VillageDetector;
import akru.villagers.village.VillageLife;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.Organization;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.social.Relationship;
import akru.villagers.world.Edge;
import akru.villagers.world.Relation;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * The game side of players' dealings with villages: recording what they do, working out their
 * standing, posting each village's requests, handing things in, letters, and word of deeds arriving
 * in other villages. The rules themselves are in {@link Reputation}, {@link Standing},
 * {@link Quest} and {@link QuestBoard}.
 */
public final class PlayerLife {
	/** Tag on a letter's item: {@code {from, quest, to}}. */
	public static final String LETTER_TAG = "villagers_letter";
	/** Villagers who've met the player at least this much count towards how the village feels. */
	public static final float KNOWS = 5;

	private PlayerLife() {
	}

	static boolean on() {
		return VillagersConfig.get().reputation;
	}

	public static long today(WorldData data) {
		return VillageLife.dayIndex(data.calendar.now());
	}

	// ------------------------------------------------------------------ deeds

	/** Remembers a deed in this village; a big one goes into its chronicle and sets off as news. */
	public static void deed(WorldData data, @Nullable Village v, UUID player, String name, String text, float weight) {
		if (v == null || !on()) {
			return;
		}
		long day = today(data);
		String date = Views.date(data.calendar.now());
		v.players.of(player.toString(), name).add(date, day, text, weight, false);
		if (Math.abs(weight) >= Reputation.NEWSWORTHY) {
			v.addChronicle(date + "  " + name + " " + lowerFirst(text) + ".");
			data.world.word.addAll(Reputation.spread(data.world, v.id, player, name, name + " " + lowerFirst(text) + " in " + v.name, weight, day, date, 0));
		}
		data.markDirty();
	}

	/** Adds to today's everyday deed of this kind, up to a daily cap. */
	public static void everyday(WorldData data, @Nullable Village v, UUID player, String name, String text, float delta, float cap) {
		if (v == null || !on()) {
			return;
		}
		v.players.of(player.toString(), name).addMerged(Views.date(data.calendar.now()), today(data), text, delta, cap);
		data.markDirty();
	}

	static String lowerFirst(String s) {
		return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
	}

	// ------------------------------------------------------------------ standing

	/** How the village's people who know the player feel about them. */
	public static List<Float> feelings(WorldData data, Village v, UUID player) {
		List<Float> out = new ArrayList<>();
		for (VillagerProfile p : SocietyLife.living(data, v)) {
			Relationship r = p.relationships.get(player);
			if (r != null && r.familiarity >= KNOWS) {
				out.add(r.affinity);
			}
		}
		return out;
	}

	public static double score(WorldData data, Village v, UUID player) {
		Standing s = v.players.standing.get(player.toString());
		double score = Reputation.score(s, today(data), feelings(data, v, player)) + belonging(data, v, player);
		return Math.max(-100, Math.min(100, score));
	}

	/** How being a citizen (here, or of a village this one is at war or allied with) shifts standing. */
	public static double belonging(WorldData data, Village v, UUID player) {
		if (!CivicLife.on()) {
			return 0;
		}
		Village home = CivicLife.home(data, player);
		if (home == null) {
			return 0;
		}
		return Citizenship.adjust(home == v, home == v ? null : data.world.relation(home.id, v.id));
	}

	public static Reputation.Tier tier(WorldData data, @Nullable Village v, UUID player) {
		return v == null || !on() ? Reputation.Tier.STRANGER : Reputation.Tier.of(score(data, v, player));
	}

	/** How a guild or faction's members feel about the player, or null if none of them know them. */
	@Nullable
	public static Double organisation(WorldData data, Organization o, UUID player) {
		double sum = 0;
		int n = 0;
		for (var ref : o.members) {
			VillagerProfile p = SocietyLife.profile(data, ref);
			Relationship r = p == null ? null : p.relationships.get(player);
			if (r != null && r.familiarity >= KNOWS) {
				sum += r.affinity;
				n++;
			}
		}
		return n == 0 ? null : sum / n;
	}

	@Nullable
	public static Village villageAt(WorldData data, String dim, BlockPos pos) {
		return VillageDetector.nearest(data, dim, pos, VillagersConfig.get().villageRadius);
	}

	// ------------------------------------------------------------------ the request board

	/** Looks over the village's requests once a week: takes down stale ones and posts new ones. */
	public static void requests(MinecraftServer server, WorldData data, Village v) {
		if (!VillagersConfig.get().villageRequests || v.economy == null) {
			return;
		}
		long day = today(data);
		QuestBoard.Input in = input(data, v);
		List<Quest> closed = QuestBoard.close(v.players.quests, in);
		for (Quest q : closed) {
			if (q.complete() && !q.helpers.isEmpty()) {
				v.addChronicle(in.date() + "  " + q.title + ": done, with help from " + names(v, q) + ".");
			}
		}
		boolean due = day - v.players.planned >= 7 || day < v.players.planned; // weekly, or the calendar went back
		if (!due) {
			if (!closed.isEmpty()) {
				data.markDirty();
			}
			return;
		}
		v.players.planned = day;
		List<Quest> fresh = QuestBoard.plan(v.players.quests, in, new Random(day * 31 + v.id), v.players.nextQuest);
		for (Quest q : fresh) {
			v.players.nextQuest = Math.max(v.players.nextQuest, q.id + 1);
			v.players.quests.add(q);
		}
		if (!fresh.isEmpty() || !closed.isEmpty()) {
			data.markDirty();
		}
	}

	static String names(Village v, Quest q) {
		List<String> out = new ArrayList<>();
		for (String id : q.helpers.keySet()) {
			Standing s = v.players.standing.get(id);
			out.add(s == null ? "a traveller" : s.name);
		}
		return String.join(", ", out);
	}

	static QuestBoard.Input input(WorldData data, Village v) {
		List<QuestBoard.Neighbour> n = new ArrayList<>();
		for (Edge e : data.world.edgesOf(v.id)) {
			if (!e.known || !e.passable) {
				continue;
			}
			int other = e.a == v.id ? e.b : e.a;
			Village o = data.village(other);
			if (o == null) {
				continue;
			}
			Relation r = data.world.relation(v.id, other);
			n.add(new QuestBoard.Neighbour(other, o.name, r == null ? Relation.Status.PEACE : r.status, r == null ? 0 : r.opinion,
					r != null && r.has(Relation.Treaty.ALLIANCE), r != null && r.has(Relation.Treaty.TRADE), e.travelDays()));
		}
		akru.villagers.village.disaster.Disaster worst = null;
		for (akru.villagers.village.disaster.Disaster d : v.disasters) {
			if (worst == null || d.severity > worst.severity) {
				worst = d;
			}
		}
		return new QuestBoard.Input(v.name, v.economy, v.project, VillageLife.daysSinceAttack(v, data.calendar.now()), n, today(data),
				Views.date(data.calendar.now()), worst == null ? null : "the " + worst.kind.noun(),
				worst == null ? List.of() : akru.villagers.village.disaster.Disasters.relief(worst.kind));
	}

	/** What a player handing over this stack gets: a line to say, or null if no request wants it. */
	@Nullable
	public static String hand(WorldData data, Village v, PlayerEntity player, ItemStack stack) {
		if (!VillagersConfig.get().villageRequests || stack.isEmpty() || v.economy == null) {
			return null;
		}
		Good g = Good.ofItem(Registries.ITEM.getId(stack.getItem()).toString());
		Quest q = QuestBoard.forGood(v.players.quests, g);
		if (q == null) {
			return null;
		}
		if (!tier(data, v, player.getUuid()).trusted()) {
			return "We don't want anything from you.";
		}
		Quest.Delivery d = q.deliver(player.getUuid().toString(), stack.getCount(), v.economy.treasury);
		if (d.taken() == 0) {
			return null;
		}
		if (!player.getAbilities().creativeMode) {
			stack.decrement(d.taken());
		}
		if (q.kind == Quest.Kind.BUILD && v.project != null) {
			v.project.needs.computeIfPresent(g, (k, need) -> Math.max(0, need - d.taken()));
		} else {
			v.economy.add(g, d.taken());
		}
		pay(v, player, d.emeralds());
		String name = player.getName().getString();
		deed(data, v, player.getUuid(), name, q.complete() ? "Answered the call: " + lowerFirst(q.title) : "Brought " + lowerFirst(g.displayName()),
				d.standing());
		data.markDirty();
		return (q.complete() ? "That's all we needed, thank you!" : "Thank you! We still need " + q.remaining() + " more.")
				+ (d.emeralds() > 0 ? " Here's " + d.emeralds() + " emerald" + (d.emeralds() == 1 ? "" : "s") + "." : "");
	}

	/** A few items that count as the good, for telling players what to bring. */
	public static String examples(Good g) {
		return switch (g) {
			case GRAIN -> "wheat or bread";
			case PRODUCE -> "carrots, potatoes or apples";
			case MEAT -> "beef, pork, chicken or mutton";
			case FISH -> "cod or salmon";
			case WOOD -> "logs or planks";
			case STONE -> "cobblestone, stone or bricks";
			case ORE -> "coal or iron";
			case TOOLS -> "pickaxes, axes, shovels or hoes";
			case ARMS -> "swords, bows, arrows or armour";
			case WOOL -> "wool or string";
			case LEATHER -> "leather";
			case PAPER -> "paper or books";
			case HERBS -> "glass bottles, nether wart or spider eyes";
		};
	}

	static void pay(Village v, PlayerEntity player, int emeralds) {
		if (emeralds <= 0) {
			return;
		}
		v.economy.treasury = Math.max(0, v.economy.treasury - emeralds);
		ItemStack reward = new ItemStack(Items.EMERALD, emeralds);
		if (!player.getInventory().insertStack(reward)) {
			player.dropItem(reward, false);
		}
	}

	// ------------------------------------------------------------------ hunts

	/** A player killed a monster: near a village it counts towards a hunt, and as defending it. */
	public static void killedMonster(WorldData data, PlayerEntity player, String dim, BlockPos pos) {
		Village v = villageAt(data, dim, pos);
		if (v == null) {
			return;
		}
		String name = player.getName().getString();
		everyday(data, v, player.getUuid(), name, "Fought off monsters", Reputation.DEFENDED, Reputation.DEFENDED_DAILY_CAP);
		if (!VillagersConfig.get().villageRequests || v.economy == null) {
			return;
		}
		for (Quest q : v.players.quests) {
			if (q.kind == Quest.Kind.HUNT && !q.complete()) {
				Quest.Delivery d = q.deliver(player.getUuid().toString(), 1, v.economy.treasury);
				pay(v, player, d.emeralds());
				deed(data, v, player.getUuid(), name, q.complete() ? "Hunted down the monsters around " + v.name : "Hunted a monster", d.standing());
				if (q.complete()) {
					player.sendMessage(Text.literal(v.name + " is grateful: the hunt is done.").formatted(Formatting.GREEN), false);
				}
				break;
			}
		}
	}

	// ------------------------------------------------------------------ letters

	/** The letter waiting to be carried, if any. */
	@Nullable
	public static Quest openLetter(Village v) {
		for (Quest q : v.players.quests) {
			if (q.kind == Quest.Kind.LETTER && q.carrier == null && !q.complete()) {
				return q;
			}
		}
		return null;
	}

	/** Gives the waiting letter to the player, who's now its carrier. Returns what's said, or null if there's none to carry. */
	@Nullable
	public static String takeLetter(WorldData data, Village v, PlayerEntity player) {
		Quest q = openLetter(v);
		if (q == null || !VillagersConfig.get().villageRequests) {
			return null;
		}
		if (!tier(data, v, player.getUuid()).trusted()) {
			return null;
		}
		q.carrier = player.getUuid().toString();
		q.carrierName = player.getName().getString();
		ItemStack letter = letter(v, q);
		if (!player.getInventory().insertStack(letter)) {
			player.dropItem(letter, false);
		}
		data.markDirty();
		return "Would you carry this to " + q.toName + "? Give it to anyone there." + (q.reward > 0 ? " You'll have " + q.reward + " emeralds for it." : "");
	}

	public static ItemStack letter(Village from, Quest q) {
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		NbtCompound t = book.getOrCreateNbt();
		t.putString("title", "Letter to " + q.toName);
		t.putString("author", from.name);
		t.putBoolean("resolved", true);
		NbtList pages = new NbtList();
		String body = q.peace
				? "To the people of " + q.toName + ",\n\nWe would put our quarrel behind us. Let us be good neighbours again.\n\nFrom " + from.name
				: "To our friends in " + q.toName + ",\n\nAll is well with us. We send our greetings, and hope to trade again soon.\n\nFrom " + from.name;
		pages.add(NbtString.of(Text.Serializer.toJson(Text.literal(body))));
		t.put("pages", pages);
		NbtCompound tag = new NbtCompound();
		tag.putInt("from", from.id);
		tag.putInt("quest", q.id);
		tag.putInt("to", q.to == null ? -1 : q.to);
		t.put(LETTER_TAG, tag);
		return book;
	}

	/** Is this a letter for that village? */
	public static boolean isLetterFor(ItemStack stack, Village v) {
		NbtCompound t = stack.getNbt();
		return stack.isOf(Items.WRITTEN_BOOK) && t != null && t.contains(LETTER_TAG) && t.getCompound(LETTER_TAG).getInt("to") == v.id;
	}

	/** A letter handed over in the village it's addressed to. Returns what's said. */
	public static String deliverLetter(WorldData data, Village to, PlayerEntity player, ItemStack stack) {
		NbtCompound tag = stack.getNbt().getCompound(LETTER_TAG);
		Village from = data.village(tag.getInt("from"));
		int id = tag.getInt("quest");
		if (!player.getAbilities().creativeMode) {
			stack.decrement(1);
		}
		Quest q = from == null ? null : from.players.quests.stream().filter(x -> x.id == id && x.kind == Quest.Kind.LETTER).findFirst().orElse(null);
		if (q == null || q.complete()) {
			data.markDirty();
			return "A letter from " + (from == null ? "a village that's gone" : from.name) + "? It's old news now, but thank you.";
		}
		String name = player.getName().getString();
		Quest.Delivery d = q.deliver(player.getUuid().toString(), 1, from.economy == null ? 0 : from.economy.treasury);
		if (from.economy != null) {
			pay(from, player, d.emeralds());
		}
		String date = Views.date(data.calendar.now());
		Relation r = data.world.relationOrNew(from.id, to.id, date);
		r.opinion = Math.max(-100, Math.min(100, r.opinion + QuestBoard.letterOpinion(q.peace)));
		r.remember(date, (q.peace ? "A letter of peace came from " : "A friendly letter came from ") + from.name, q.peace ? 0.3f : 0.1f);
		if (q.peace && r.status == Relation.Status.TENSION && r.opinion > -10) {
			r.status = Relation.Status.PEACE;
			r.since = date;
		}
		deed(data, from, player.getUuid(), name, "Carried our letter to " + to.name, d.standing());
		deed(data, to, player.getUuid(), name, "Brought us a letter from " + from.name, d.standing() / 2);
		to.addChronicle(date + "  " + name + " brought " + (q.peace ? "a letter of peace" : "a letter") + " from " + from.name + ".");
		data.markDirty();
		return (q.peace ? "Peace from " + from.name + "? We'll gladly think on it." : "News from our friends in " + from.name + "! Thank you.")
				+ (d.emeralds() > 0 ? " (" + from.name + " pays you " + d.emeralds() + " emeralds.)" : "");
	}

	// ------------------------------------------------------------------ word arriving

	/** Each day: word of players' deeds reaches other villages. */
	public static void daily(MinecraftServer server, WorldData data) {
		if (!on()) {
			return;
		}
		CivicLife.daily(server, data, new Random(data.calendar.now().seasonIndex() * 31 + today(data)));
		if (data.world.word.isEmpty()) {
			return;
		}
		long day = today(data);
		String date = Views.date(data.calendar.now());
		List<Reputation.Word> arrived = Reputation.arrive(data.world, data.world.word, day, date, (village, w) -> {
			Village v = data.village(village);
			Standing s = v == null ? null : v.players.standing.get(w.player.toString());
			return v == null || (s != null && s.deeds.stream().anyMatch(x -> x.text.equals("Heard that " + w.text)));
		});
		for (Reputation.Word w : arrived) {
			Village v = data.village(w.village);
			if (v != null) {
				v.players.of(w.player.toString(), w.name).add(date, day, "Heard that " + w.text, w.weight, true);
			}
		}
		if (!arrived.isEmpty()) {
			data.markDirty();
		}
	}
}
