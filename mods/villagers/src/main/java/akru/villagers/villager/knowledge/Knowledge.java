package akru.villagers.villager.knowledge;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * What one villager knows: places, rumours and techniques. Knowledge is held by individuals and
 * passed on in conversation; nobody knows everything.
 */
public final class Knowledge {
	public static final int MAX = 40;
	/** Each technique a villager knows for a skill speeds up learning it by this much. */
	public static final float TECHNIQUE_BONUS = 0.1f;
	private final LinkedHashMap<String, Fact> facts = new LinkedHashMap<>();

	public Collection<Fact> all() {
		return facts.values();
	}

	public boolean knows(String key) {
		return facts.containsKey(key);
	}

	@Nullable
	public Fact get(String key) {
		return facts.get(key);
	}

	public int size() {
		return facts.size();
	}

	/** Learn a fact. Returns false if it was already known. Old rumours are forgotten first when full. */
	public boolean learn(Fact f) {
		if (facts.containsKey(f.key())) {
			return false;
		}
		facts.put(f.key(), f);
		while (facts.size() > MAX) {
			String drop = null;
			for (Fact old : facts.values()) {
				if (old.kind() == FactKind.RUMOUR) {
					drop = old.key();
					break;
				}
			}
			if (drop == null) {
				drop = facts.keySet().iterator().next();
			}
			facts.remove(drop);
		}
		return true;
	}

	/** Something worth telling {@code listener}: a fact they don't know yet (rumours first), or null. */
	@Nullable
	public Fact somethingToTell(Knowledge listener, Random random) {
		List<Fact> rumours = new ArrayList<>();
		List<Fact> other = new ArrayList<>();
		for (Fact f : facts.values()) {
			if (!listener.knows(f.key())) {
				(f.kind() == FactKind.RUMOUR ? rumours : other).add(f);
			}
		}
		List<Fact> from = !rumours.isEmpty() && (other.isEmpty() || random.nextFloat() < 0.7f) ? rumours : other;
		return from.isEmpty() ? null : from.get(random.nextInt(from.size()));
	}

	/** Number of known techniques whose key starts with "technique:&lt;skill&gt;:". */
	public int techniques(String skillId) {
		String prefix = "technique:" + skillId + ":";
		int n = 0;
		for (String k : facts.keySet()) {
			if (k.startsWith(prefix)) {
				n++;
			}
		}
		return n;
	}

	public NbtList toNbt() {
		NbtList list = new NbtList();
		for (Fact f : facts.values()) {
			list.add(f.toNbt());
		}
		return list;
	}

	public static Knowledge fromNbt(NbtList list) {
		Knowledge k = new Knowledge();
		for (NbtElement e : list) {
			Fact f = Fact.fromNbt((NbtCompound) e);
			if (f != null) {
				k.facts.put(f.key(), f);
			}
		}
		return k;
	}

	/** For views: facts grouped by kind, newest first. */
	public Map<FactKind, List<Fact>> byKind() {
		Map<FactKind, List<Fact>> out = new LinkedHashMap<>();
		for (FactKind kind : FactKind.values()) {
			out.put(kind, new ArrayList<>());
		}
		List<Fact> list = new ArrayList<>(facts.values());
		for (int i = list.size() - 1; i >= 0; i--) {
			out.get(list.get(i).kind()).add(list.get(i));
		}
		return out;
	}
}
