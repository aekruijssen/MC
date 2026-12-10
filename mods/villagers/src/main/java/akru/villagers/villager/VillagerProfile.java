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

import java.util.ArrayList;
import java.util.List;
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

	/** Life history, as short dated lines (newest last). Memories (Phase 1) are separate. */
	public final List<String> history = new ArrayList<>();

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
