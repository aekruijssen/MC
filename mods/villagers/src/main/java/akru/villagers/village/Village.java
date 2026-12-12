package akru.villagers.village;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtLong;
import net.minecraft.nbt.NbtString;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A persistent village. Members are villager profile ids. */
public final class Village {
	public static final int MAX_CHRONICLE = 500;

	public final int id;
	public String name;
	public Identifier cultureId;
	public String dimension;
	public BlockPos center;
	public final Set<BlockPos> bells = new LinkedHashSet<>();
	public VillageOrigin origin;
	/** Structure that generated this village (e.g. minecraft:village_plains), if any. */
	@Nullable
	public String structureId;
	public CalendarInstant recordedOn;
	public final Set<UUID> members = new LinkedHashSet<>();
	/** Curated, dated history lines. */
	public final List<String> chronicle = new ArrayList<>();
	/** Chronicle of the time before we observed the village (generated or loaded), oldest first. */
	public final List<String> past = new ArrayList<>();
	/** When the village was founded, if known (from generated or loaded history). */
	@org.jetbrains.annotations.Nullable
	public CalendarInstant founded;
	/** Living population at the start of each year (year number -> people), from history and observation. */
	public final java.util.TreeMap<Integer, Integer> populationHistory = new java.util.TreeMap<>();
	/** Customs, faiths, government, groups, places, holidays, events and politics (null until generated or loaded). */
	@Nullable
	public akru.villagers.village.society.Society society;
	/** The land around it (null until surveyed). */
	@Nullable
	public akru.villagers.village.environment.EnvironmentProfile environment;
	/** Stores, treasury, prices (null until the village is first seen with people). */
	@Nullable
	public akru.villagers.village.economy.Economy economy;
	/** Its arms (null until drawn up). */
	@Nullable
	public Heraldry heraldry;
	/** Civic buildings the mod has put up here. */
	public final List<akru.villagers.village.build.Building> buildings = new ArrayList<>();
	/** Day index of the last arrival and departure, to space them out. */
	public long lastArrival = -1000;
	/** When the last party of settlers came. */
	public long lastSettlers = -1000;
	/** True once the village has been given its past (see {@code LivedIn}), or never will be. */
	public boolean storied;
	/** Its wall, if it's begun one: the ring {minX, minZ, maxX, maxZ}, how far round it's got, and its gates. */
	@Nullable
	public int[] wall;
	/** Beds counted in the village when its land was last loaded (0 = not yet counted). */
	public int beds;
	public long lastDeparture = -1000;
	/** Day index of the last try at finding land for a civic building. */
	public long lastBuildAttempt = -1000;
	/** The day the last of its people were gone, or {@link #PEOPLED} while it has people. */
	public long emptySince = PEOPLED;
	public static final long PEOPLED = Long.MIN_VALUE;
	/** When it was given up as abandoned, or null. */
	public String abandoned;
	/** Ruin waiting for its land to be loaded: "abandon" (every building) or "sack" (a few). */
	public List<String> pendingRuin = new ArrayList<>();
	/** What the village is building now, if anything. */
	@Nullable
	public akru.villagers.village.build.Project project;
	/** Its record of wrongdoing: fines owed, outlaws, its own people caught, recent cases. */
	public akru.villagers.village.justice.JusticeBook justice = new akru.villagers.village.justice.JusticeBook();
	/** Disasters under way. */
	public List<akru.villagers.village.disaster.Disaster> disasters = new ArrayList<>();
	/** Roads being laid, and those already planned. */
	public akru.villagers.village.build.Roads roads = new akru.villagers.village.build.Roads();
	/** What was last set out in the storehouse to show the stores, by good, so what's been taken or added since can be told. */
	public java.util.Map<akru.villagers.village.economy.Good, Integer> storesShown;
	/** What it remembers of each player, and what it asks of them. */
	public akru.villagers.player.VillagePlayers players = new akru.villagers.player.VillagePlayers();

	static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder().create();

	@Nullable
	public akru.villagers.village.build.Building building(akru.villagers.village.build.BuildingKind kind) {
		for (akru.villagers.village.build.Building b : buildings) {
			if (b.kind == kind) {
				return b;
			}
		}
		return null;
	}

	public Village(int id) {
		this.id = id;
	}

	public void addChronicle(String line) {
		chronicle.add(line);
		while (chronicle.size() > MAX_CHRONICLE) {
			chronicle.remove(0);
		}
	}

	public boolean isNear(String dim, BlockPos pos, int radius) {
		int r = reach(radius);
		return dimension.equals(dim) && center.getSquaredDistance(pos) <= (double) r * r;
	}

	/** How far the village reaches: at least {@code radius}, and further as it builds outward, out past its furthest building. */
	public int reach(int radius) {
		double r = radius;
		for (akru.villagers.village.build.Building b : buildings) {
			int[] c = b.centre();
			r = Math.max(r, Math.hypot(c[0] - center.getX(), c[2] - center.getZ()) + Math.max(b.width, b.depth) / 2.0 + 16);
		}
		return (int) Math.ceil(r);
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		t.putInt("id", id);
		t.putString("name", name);
		t.putString("culture", cultureId.toString());
		t.putString("dim", dimension);
		t.putLong("center", center.asLong());
		NbtList b = new NbtList();
		for (BlockPos pos : bells) {
			b.add(NbtLong.of(pos.asLong()));
		}
		t.put("bells", b);
		t.putString("origin", origin.name());
		if (structureId != null) {
			t.putString("structure", structureId);
		}
		t.put("recorded", VillagerProfile.instantToNbt(recordedOn));
		NbtList m = new NbtList();
		for (UUID id : members) {
			m.add(NbtHelper.fromUuid(id));
		}
		t.put("members", m);
		NbtList c = new NbtList();
		for (String line : chronicle) {
			c.add(NbtString.of(line));
		}
		t.put("chronicle", c);
		NbtList pastList = new NbtList();
		for (String line : past) {
			pastList.add(NbtString.of(line));
		}
		t.put("past", pastList);
		if (founded != null) {
			t.put("founded", VillagerProfile.instantToNbt(founded));
		}
		NbtCompound pop = new NbtCompound();
		populationHistory.forEach((year, n) -> pop.putInt(String.valueOf(year), n));
		t.put("population", pop);
		if (society != null) {
			akru.villagers.core.LongStrings.put(t, "society", society.toJson());
		}
		if (environment != null) {
			t.putString("environment", GSON.toJson(environment));
		}
		if (economy != null) {
			akru.villagers.core.LongStrings.put(t, "economy", economy.toJson());
		}
		if (heraldry != null) {
			t.putString("heraldry", GSON.toJson(heraldry));
		}
		if (!buildings.isEmpty()) {
			akru.villagers.core.LongStrings.put(t, "buildings", GSON.toJson(buildings));
		}
		t.putLong("lastArrival", lastArrival);
		t.putLong("lastSettlers", lastSettlers);
		t.putBoolean("storied", storied);
		if (wall != null) {
			t.putIntArray("wall", wall);
		}
		t.putInt("beds", beds);
		t.putLong("lastDeparture", lastDeparture);
		t.putLong("lastBuildAttempt", lastBuildAttempt);
		t.putLong("emptySince", emptySince);
		if (abandoned != null) {
			t.putString("abandoned", abandoned);
		}
		if (!pendingRuin.isEmpty()) {
			t.putString("pendingRuin", String.join(",", pendingRuin));
		}
		if (project != null) {
			t.putString("project", GSON.toJson(project));
		}
		if (!justice.empty()) {
			akru.villagers.core.LongStrings.put(t, "justice", GSON.toJson(justice));
		}
		if (storesShown != null) {
			t.putString("storesShown", GSON.toJson(storesShown));
		}
		if (!roads.planned.isEmpty()) {
			akru.villagers.core.LongStrings.put(t, "roads", GSON.toJson(roads));
		}
		if (!disasters.isEmpty()) {
			t.putString("disasters", GSON.toJson(disasters));
		}
		if (players.busy()) {
			akru.villagers.core.LongStrings.put(t, "players", GSON.toJson(players));
		}
		return t;
	}

	public static Village fromNbt(NbtCompound t) {
		Village v = new Village(t.getInt("id"));
		v.name = t.getString("name");
		Identifier culture = Identifier.tryParse(t.getString("culture"));
		v.cultureId = culture != null ? culture : akru.villagers.content.CultureRegistry.FALLBACK;
		v.dimension = t.getString("dim");
		v.center = BlockPos.fromLong(t.getLong("center"));
		for (NbtElement e : t.getList("bells", NbtElement.LONG_TYPE)) {
			v.bells.add(BlockPos.fromLong(((NbtLong) e).longValue()));
		}
		try {
			v.origin = VillageOrigin.valueOf(t.getString("origin"));
		} catch (IllegalArgumentException e) {
			v.origin = VillageOrigin.PLAYER_BUILT;
		}
		v.structureId = t.contains("structure") ? t.getString("structure") : null;
		v.recordedOn = VillagerProfile.instantFromNbt(t.getCompound("recorded"));
		for (NbtElement e : t.getList("members", NbtElement.INT_ARRAY_TYPE)) {
			v.members.add(NbtHelper.toUuid(e));
		}
		for (NbtElement e : t.getList("chronicle", NbtElement.STRING_TYPE)) {
			v.chronicle.add(e.asString());
		}
		for (NbtElement e : t.getList("past", NbtElement.STRING_TYPE)) {
			v.past.add(e.asString());
		}
		v.founded = t.contains("founded") ? VillagerProfile.instantFromNbt(t.getCompound("founded")) : null;
		NbtCompound pop = t.getCompound("population");
		for (String k : pop.getKeys()) {
			try {
				v.populationHistory.put(Integer.parseInt(k), pop.getInt(k));
			} catch (NumberFormatException ignored) {
				// skip
			}
		}
		if (t.contains("society")) {
			try {
				v.society = akru.villagers.village.society.Society.fromJson(akru.villagers.core.LongStrings.get(t, "society"));
			} catch (RuntimeException e) {
				akru.villagers.Villagers.LOGGER.error("Couldn't read the society of village {}", v.id, e);
			}
		}
		try {
			if (t.contains("environment")) {
				v.environment = GSON.fromJson(t.getString("environment"), akru.villagers.village.environment.EnvironmentProfile.class);
			}
			if (t.contains("economy")) {
				v.economy = akru.villagers.village.economy.Economy.fromJson(akru.villagers.core.LongStrings.get(t, "economy"));
			}
			if (t.contains("heraldry")) {
				v.heraldry = GSON.fromJson(t.getString("heraldry"), Heraldry.class);
			}
			if (t.contains("project")) {
				v.project = GSON.fromJson(t.getString("project"), akru.villagers.village.build.Project.class);
				if (v.project != null && v.project.kind == null) {
					v.project = null;
				}
			}
			if (t.contains("justice")) {
				akru.villagers.village.justice.JusticeBook jb = GSON.fromJson(akru.villagers.core.LongStrings.get(t, "justice"), akru.villagers.village.justice.JusticeBook.class);
				if (jb != null) {
					if (jb.wanted == null) {
						jb.wanted = new java.util.LinkedHashMap<>();
					}
					if (jb.convictions == null) {
						jb.convictions = new java.util.LinkedHashMap<>();
					}
					if (jb.cases == null) {
						jb.cases = new java.util.ArrayList<>();
					}
					v.justice = jb;
				}
			}
			if (t.contains("storesShown")) {
				java.util.Map<akru.villagers.village.economy.Good, Integer> m = GSON.fromJson(t.getString("storesShown"),
						new com.google.gson.reflect.TypeToken<java.util.HashMap<akru.villagers.village.economy.Good, Integer>>() {
						}.getType());
				v.storesShown = m;
			}
			if (t.contains("roads")) {
				akru.villagers.village.build.Roads r = GSON.fromJson(akru.villagers.core.LongStrings.get(t, "roads"), akru.villagers.village.build.Roads.class);
				if (r != null && r.todo != null && r.planned != null) {
					r.todo.removeIf(x -> x == null || x.kind == null);
					v.roads = r;
				}
			}
			if (t.contains("disasters")) {
				akru.villagers.village.disaster.Disaster[] ds = GSON.fromJson(t.getString("disasters"), akru.villagers.village.disaster.Disaster[].class);
				for (akru.villagers.village.disaster.Disaster d : ds) {
					if (d != null && d.kind != null) {
						v.disasters.add(d);
					}
				}
			}
			if (t.contains("players")) {
				akru.villagers.player.VillagePlayers vp = GSON.fromJson(akru.villagers.core.LongStrings.get(t, "players"), akru.villagers.player.VillagePlayers.class);
				if (vp != null) {
					vp.quests.removeIf(q -> q == null || q.kind == null);
					if (vp.citizens == null) {
						vp.citizens = new java.util.LinkedHashMap<>();
					}
					if (vp.office == null) {
						vp.office = new akru.villagers.player.Office();
					}
					v.players = vp;
				}
			}
			if (t.contains("buildings")) {
				akru.villagers.village.build.Building[] bs = GSON.fromJson(akru.villagers.core.LongStrings.get(t, "buildings"), akru.villagers.village.build.Building[].class);
				for (akru.villagers.village.build.Building b : bs) {
					if (b != null && b.kind != null) {
						v.buildings.add(b);
					}
				}
			}
		} catch (RuntimeException e) {
			akru.villagers.Villagers.LOGGER.error("Couldn't read the land, stores or buildings of village {}", v.id, e);
		}
		if (t.contains("lastSettlers")) {
			v.lastSettlers = t.getLong("lastSettlers");
		}
		v.beds = t.getInt("beds");
		v.storied = t.getBoolean("storied");
		if (t.contains("wall")) {
			int[] w = t.getIntArray("wall");
			v.wall = w.length == 6 ? w : null;
		}
		if (t.contains("lastArrival")) {
			v.lastArrival = t.getLong("lastArrival");
			v.lastDeparture = t.getLong("lastDeparture");
			v.lastBuildAttempt = t.getLong("lastBuildAttempt");
		}
		v.emptySince = t.contains("emptySince") ? t.getLong("emptySince") : PEOPLED;
		v.abandoned = t.contains("abandoned") ? t.getString("abandoned") : null;
		if (t.contains("pendingRuin") && !t.getString("pendingRuin").isEmpty()) {
			v.pendingRuin.addAll(List.of(t.getString("pendingRuin").split(",")));
		}
		return v;
	}
}
