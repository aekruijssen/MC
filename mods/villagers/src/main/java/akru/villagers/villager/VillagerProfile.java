package akru.villagers.villager;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import akru.villagers.villager.ai.DecisionMaker;
import akru.villagers.villager.ai.Intent;
import akru.villagers.villager.goals.GoalAction;
import akru.villagers.villager.goals.Goals;
import akru.villagers.villager.goals.LifeGoal;
import akru.villagers.villager.knowledge.Knowledge;
import akru.villagers.villager.needs.Mood;
import akru.villagers.villager.needs.Needs;
import akru.villagers.villager.personality.Personality;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.Skills;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.Relationships;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent data for one villager. The profile, not the entity, is the source of truth: it survives
 * the entity unloading, converting (zombie and back), and dying (it then becomes a historical record).
 */
public final class VillagerProfile {
	public static final int MAX_HISTORY = 200;

	/** Our own id for this person. Stays the same across zombie conversion and curing. */
	public final UUID profileId;
	/** Current entity UUID (changes when converted). */
	public UUID entityUuid;

	public String givenName;
	public String familyName;
	/** Name given by a player with a name tag; shown instead of the generated name. */
	@Nullable
	public String nickname;
	/** What we last put on the nameplate, to tell our names apart from player name tags. */
	@Nullable
	public String lastNameplate;

	public CalendarInstant birth;
	/** True if we saw this villager being born; false if it already existed when first recorded. */
	public boolean bornObserved;
	public List<UUID> parents = new ArrayList<>();

	public Identifier cultureId;
	public int birthVillageId = -1;
	public int villageId = -1;

	public ProfileStatus status = ProfileStatus.ALIVE;
	@Nullable
	public CalendarInstant death;
	@Nullable
	public String deathCause;

	// cached from the entity for display while unloaded
	public String profession = "minecraft:none";
	public String villagerType = "minecraft:plains";
	public String dimension = "minecraft:overworld";
	public BlockPos lastKnownPos = BlockPos.ORIGIN;

	/** Life history, as short dated lines (newest last). Memories are separate. */
	public final List<String> history = new ArrayList<>();
	/** History from before we observed them (generated or loaded), dated lines oldest first. */
	public final List<String> past = new ArrayList<>();
	/** Invented by the history generator or a loaded state (no real villager ever had this life). */
	public boolean generated;
	/** Born or arrived while the village's land wasn't loaded: their villager is made when it next is. */
	public boolean awaitingBody;
	/** Key of the faith they follow in their village's society, if any. */
	@org.jetbrains.annotations.Nullable
	public String faith;

	// --- Phase 1: the person ---
	/** Null until the villager's mind has been initialised (also null for profiles saved by Phase 0). */
	@Nullable
	public Personality personality;
	public final EnumSet<Trait> traits = EnumSet.noneOf(Trait.class);
	public Needs needs = new Needs();
	public Skills skills = new Skills();
	public Relationships relationships = new Relationships();
	public Memories memories = new Memories();
	public Goals goals = new Goals();
	public Knowledge knowledge = new Knowledge();
	/** Chosen on reaching Journeyman, e.g. "Vintner". Null until then (or if the profession has none). */
	@Nullable
	public String specialisation;
	/** Recently eaten food item ids (newest last), for diet variety. */
	public final List<String> recentFoods = new ArrayList<>();
	public int playerTrades;
	/** Days in a row spent stressed or miserable (drives leaving the village). */
	public int unhappyDays;
	/** Meals the village stores still owe them today. */
	public float storesMeals;
	/** Chunks visited (packed ChunkPos), for the Explore goal. */
	public final Set<Long> placesVisited = new LinkedHashSet<>();
	/** World time (ticks) of the last simulation update; -1 = never. */
	public long lastSimTick = -1;
	/** Calendar time of the last slow update (fading memories, skills, feelings). */
	@Nullable
	public CalendarInstant lastSlowUpdate;
	public float homeQuality = 30f;
	public long homeQualityCheckedDay = -1;

	// transient (recomputed, not saved)
	public transient Mood mood = Mood.CONTENT;
	public transient List<String> moodReasons = List.of();
	public transient Intent intent = Intent.FOLLOW_ROUTINE;
	/** What their routine has them doing (at school, on the watch), and the item we put in their hand for it. */
	public transient Duties.Duty duty = Duties.Duty.NONE;
	@Nullable
	public transient String dutyName;
	@Nullable
	public transient String carrying;
	/** The day they last sold at market. */
	public transient long soldDay = -1;
	/** The day they last took their produce to the stores, fetched for the tavern, were served at it, and fetched water. */
	public transient long deliveredDay = -1;
	public transient long fetchedDay = -1;
	public transient long servedDay = -1;
	public transient long wateredDay = -1;
	/** What they're carrying back from the stores for the tavern, by item id. */
	public transient java.util.Map<String, Integer> basket = new java.util.LinkedHashMap<>();
	/** Where they've already taken today's load (the stores, the tavern). */
	public transient java.util.Set<akru.villagers.village.build.BuildingKind> delivered = java.util.EnumSet.noneOf(akru.villagers.village.build.BuildingKind.class);
	public transient List<DecisionMaker.Option> lastOptions = List.of();
	@Nullable
	public transient UUID mentor;
	public transient long mentorCheckedDay = -1;
	/** The life goal they're focusing on, and what they're doing for it. */
	@Nullable
	public transient LifeGoal focusGoal;
	@Nullable
	public transient GoalAction goalAction;
	/** Who/where their goal action is aimed at, for display ("Courting Mira"). */
	@Nullable
	public transient String goalTargetName;
	@Nullable
	public transient UUID goalTargetId;
	/** Where their goal is taking them, if anywhere. */
	@Nullable
	public transient BlockPos goalTarget;

	public static final int MAX_RECENT_FOODS = 8;
	public static final int MAX_PLACES = 64;

	public boolean hasMind() {
		return personality != null;
	}

	public void ateFood(String itemId) {
		recentFoods.add(itemId);
		while (recentFoods.size() > MAX_RECENT_FOODS) {
			recentFoods.remove(0);
		}
	}

	/** 0..1: distinct foods among the last few meals. */
	public float dietVariety() {
		if (recentFoods.isEmpty()) {
			return 0f;
		}
		return Math.min(1f, new java.util.HashSet<>(recentFoods).size() / 4f);
	}

	/** Records a visited chunk. Returns true the first time (a new place). */
	public boolean visited(long chunk) {
		if (placesVisited.contains(chunk)) {
			return false;
		}
		if (placesVisited.size() >= MAX_PLACES) {
			placesVisited.remove(placesVisited.iterator().next());
		}
		placesVisited.add(chunk);
		return true;
	}

	public VillagerProfile(UUID profileId, UUID entityUuid) {
		this.profileId = profileId;
		this.entityUuid = entityUuid;
	}

	public String fullName() {
		if (familyName == null || familyName.isBlank()) {
			return givenName;
		}
		return givenName + " " + familyName;
	}

	public String displayName() {
		return nickname != null ? nickname : fullName();
	}

	public boolean isAlive() {
		return status == ProfileStatus.ALIVE;
	}

	/** Life stage at {@code now}. For the dead, the stage they died in. */
	public LifeStage.Info lifeStage(CalendarInstant now) {
		CalendarInstant at = death != null ? death : now;
		return LifeStage.at(at.seasonsSince(birth));
	}

	public void addHistory(String line) {
		history.add(line);
		while (history.size() > MAX_HISTORY) {
			history.remove(0);
		}
	}

	// --- persistence ---

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		t.putUuid("id", profileId);
		t.putUuid("entity", entityUuid);
		t.putString("given", givenName);
		t.putString("family", familyName == null ? "" : familyName);
		if (nickname != null) {
			t.putString("nickname", nickname);
		}
		if (lastNameplate != null) {
			t.putString("nameplate", lastNameplate);
		}
		t.put("birth", instantToNbt(birth));
		t.putBoolean("bornObserved", bornObserved);
		NbtList p = new NbtList();
		for (UUID id : parents) {
			p.add(NbtHelper.fromUuid(id));
		}
		t.put("parents", p);
		t.putString("culture", cultureId.toString());
		t.putInt("birthVillage", birthVillageId);
		t.putInt("village", villageId);
		t.putString("status", status.name());
		if (death != null) {
			t.put("death", instantToNbt(death));
		}
		if (deathCause != null) {
			t.putString("deathCause", deathCause);
		}
		t.putString("profession", profession);
		t.putString("type", villagerType);
		t.putString("dim", dimension);
		t.putLong("pos", lastKnownPos.asLong());
		NbtList h = new NbtList();
		for (String line : history) {
			h.add(NbtString.of(line));
		}
		t.put("history", h);
		if (!past.isEmpty()) {
			NbtList pl = new NbtList();
			for (String line : past) {
				pl.add(NbtString.of(line));
			}
			t.put("past", pl);
		}
		if (generated) {
			t.putBoolean("generated", true);
		}
		if (awaitingBody) {
			t.putBoolean("awaitingBody", true);
		}
		if (faith != null) {
			t.putString("faith", faith);
		}
		if (personality != null) {
			NbtCompound mind = new NbtCompound();
			mind.put("personality", personality.toNbt());
			mind.putString("traits", String.join(",", traits.stream().map(Trait::id).toList()));
			mind.put("needs", needs.toNbt());
			mind.put("skills", skills.toNbt());
			mind.put("relationships", relationships.toNbt());
			mind.put("memories", memories.toNbt());
			mind.put("goals", goals.toNbt());
			mind.put("knowledge", knowledge.toNbt());
			if (specialisation != null) {
				mind.putString("specialisation", specialisation);
			}
			NbtList foods = new NbtList();
			for (String f : recentFoods) {
				foods.add(NbtString.of(f));
			}
			mind.put("foods", foods);
			mind.putInt("playerTrades", playerTrades);
			mind.putInt("unhappyDays", unhappyDays);
			mind.putFloat("storesMeals", storesMeals);
			mind.putLongArray("places", placesVisited.stream().mapToLong(Long::longValue).toArray());
			mind.putLong("lastSimTick", lastSimTick);
			if (lastSlowUpdate != null) {
				mind.put("lastSlow", instantToNbt(lastSlowUpdate));
			}
			mind.putFloat("homeQuality", homeQuality);
			mind.putLong("homeQualityDay", homeQualityCheckedDay);
			t.put("mind", mind);
		}
		return t;
	}

	public static VillagerProfile fromNbt(NbtCompound t) {
		VillagerProfile p = new VillagerProfile(t.getUuid("id"), t.getUuid("entity"));
		p.givenName = t.getString("given");
		p.familyName = t.getString("family");
		p.nickname = t.contains("nickname") ? t.getString("nickname") : null;
		p.lastNameplate = t.contains("nameplate") ? t.getString("nameplate") : null;
		p.birth = instantFromNbt(t.getCompound("birth"));
		p.bornObserved = t.getBoolean("bornObserved");
		for (NbtElement e : t.getList("parents", NbtElement.INT_ARRAY_TYPE)) {
			p.parents.add(NbtHelper.toUuid(e));
		}
		Identifier culture = Identifier.tryParse(t.getString("culture"));
		p.cultureId = culture != null ? culture : akru.villagers.content.CultureRegistry.FALLBACK;
		p.birthVillageId = t.getInt("birthVillage");
		p.villageId = t.getInt("village");
		try {
			p.status = ProfileStatus.valueOf(t.getString("status"));
		} catch (IllegalArgumentException e) {
			p.status = ProfileStatus.ALIVE;
		}
		p.death = t.contains("death") ? instantFromNbt(t.getCompound("death")) : null;
		p.deathCause = t.contains("deathCause") ? t.getString("deathCause") : null;
		p.profession = t.getString("profession");
		p.villagerType = t.getString("type");
		p.dimension = t.getString("dim");
		p.lastKnownPos = BlockPos.fromLong(t.getLong("pos"));
		for (NbtElement e : t.getList("history", NbtElement.STRING_TYPE)) {
			p.history.add(e.asString());
		}
		for (NbtElement e : t.getList("past", NbtElement.STRING_TYPE)) {
			p.past.add(e.asString());
		}
		p.generated = t.getBoolean("generated");
		p.awaitingBody = t.getBoolean("awaitingBody");
		p.faith = t.contains("faith") ? t.getString("faith") : null;
		if (t.contains("mind")) {
			NbtCompound mind = t.getCompound("mind");
			p.personality = Personality.fromNbt(mind.getCompound("personality"));
			for (String id : mind.getString("traits").split(",")) {
				Trait trait = Trait.byId(id);
				if (trait != null) {
					p.traits.add(trait);
				}
			}
			p.needs = Needs.fromNbt(mind.getCompound("needs"));
			p.skills = Skills.fromNbt(mind.getCompound("skills"));
			p.relationships = Relationships.fromNbt(mind.getCompound("relationships"));
			p.memories = Memories.fromNbt(mind.getCompound("memories"));
			p.goals = Goals.fromNbt(mind.getCompound("goals"));
			p.knowledge = Knowledge.fromNbt(mind.getList("knowledge", NbtElement.COMPOUND_TYPE));
			p.specialisation = mind.contains("specialisation") ? mind.getString("specialisation") : null;
			for (NbtElement e : mind.getList("foods", NbtElement.STRING_TYPE)) {
				p.recentFoods.add(e.asString());
			}
			p.playerTrades = mind.getInt("playerTrades");
			p.unhappyDays = mind.getInt("unhappyDays");
			p.storesMeals = mind.getFloat("storesMeals");
			for (long l : mind.getLongArray("places")) {
				p.placesVisited.add(l);
			}
			p.lastSimTick = mind.contains("lastSimTick") ? mind.getLong("lastSimTick") : -1;
			p.lastSlowUpdate = mind.contains("lastSlow") ? instantFromNbt(mind.getCompound("lastSlow")) : null;
			p.homeQuality = mind.getFloat("homeQuality");
			p.homeQualityCheckedDay = mind.getLong("homeQualityDay");
		}
		return p;
	}

	public static NbtCompound instantToNbt(CalendarInstant i) {
		NbtCompound t = new NbtCompound();
		t.putLong("season", i.seasonIndex());
		t.putInt("day", i.day());
		t.putInt("len", i.seasonLength());
		return t;
	}

	public static CalendarInstant instantFromNbt(NbtCompound t) {
		return new CalendarInstant(t.getLong("season"), Math.max(1, t.getInt("day")), Math.max(1, t.getInt("len")));
	}
}
