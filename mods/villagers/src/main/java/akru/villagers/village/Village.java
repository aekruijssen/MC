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
		return dimension.equals(dim) && center.getSquaredDistance(pos) <= (double) radius * radius;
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
		return v;
	}
}
