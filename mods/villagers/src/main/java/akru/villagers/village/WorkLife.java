package akru.villagers.village;

import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.economy.Good;
import akru.villagers.village.economy.Kitchen;
import akru.villagers.village.economy.StoreDisplay;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * The village's goods as real things in its buildings: the stores set out in the storehouse's
 * barrels and chests (so taking from them takes from the stores, and putting in adds to them),
 * produce carried there by the farmers and fishers, the tavern's pantry and what the cook makes of
 * it, and what's served of an evening.
 */
public final class WorkLife {
	private WorkLife() {
	}

	// ------------------------------------------------------------------ containers

	/** The chests and barrels in a building, in a steady order. */
	public static List<Inventory> containers(ServerWorld world, Building b) {
		List<Inventory> out = new ArrayList<>();
		for (int y = b.y; y < b.y + Math.max(3, b.height); y++) {
			for (int x = b.x; x < b.x + b.width; x++) {
				for (int z = b.z; z < b.z + b.depth; z++) {
					BlockPos p = new BlockPos(x, y, z);
					if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
						return List.of();
					}
					var st = world.getBlockState(p);
					if (!st.isOf(Blocks.CHEST) && !st.isOf(Blocks.BARREL) && !st.isOf(Blocks.TRAPPED_CHEST)) {
						continue;
					}
					BlockEntity be = world.getBlockEntity(p);
					if (be instanceof Inventory inv) {
						out.add(inv);
					}
				}
			}
		}
		return out;
	}

	static String id(ItemStack s) {
		return Registries.ITEM.getId(s.getItem()).toString();
	}

	static ItemStack stack(String id, int n) {
		Item item = Registries.ITEM.get(new Identifier(id));
		return item == net.minecraft.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(item, n);
	}

	/** Everything in these containers that {@code managed} takes in, by item id. */
	public static Map<String, Integer> contents(List<Inventory> invs, Predicate<String> managed) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (Inventory inv : invs) {
			for (int i = 0; i < inv.size(); i++) {
				ItemStack s = inv.getStack(i);
				if (!s.isEmpty() && !s.hasNbt() && managed.test(id(s))) {
					out.merge(id(s), s.getCount(), Integer::sum);
				}
			}
		}
		return out;
	}

	/**
	 * Replaces what {@code managed} takes in with {@code want}, filling free slots in turn and
	 * leaving everything else (a player's own things) where it is. Returns what didn't fit.
	 */
	public static Map<String, Integer> rewrite(List<Inventory> invs, Predicate<String> managed, Map<String, Integer> want) {
		for (Inventory inv : invs) {
			for (int i = 0; i < inv.size(); i++) {
				ItemStack s = inv.getStack(i);
				if (!s.isEmpty() && !s.hasNbt() && managed.test(id(s))) {
					inv.setStack(i, ItemStack.EMPTY);
				}
			}
		}
		Map<String, Integer> left = new LinkedHashMap<>(want);
		left.values().removeIf(n -> n <= 0);
		for (Inventory inv : invs) {
			for (int i = 0; i < inv.size() && !left.isEmpty(); i++) {
				if (!inv.getStack(i).isEmpty()) {
					continue;
				}
				Map.Entry<String, Integer> e = left.entrySet().iterator().next();
				ItemStack s = stack(e.getKey(), 1);
				if (s.isEmpty()) {
					left.remove(e.getKey());
					i--;
					continue;
				}
				int n = Math.min(e.getValue(), s.getMaxCount());
				s.setCount(n);
				inv.setStack(i, s);
				if (e.getValue() - n <= 0) {
					left.remove(e.getKey());
				} else {
					e.setValue(e.getValue() - n);
				}
			}
			inv.markDirty();
		}
		return left;
	}

	/** Puts these into the containers alongside what's there. Returns what didn't fit. */
	public static Map<String, Integer> put(List<Inventory> invs, Map<String, Integer> items) {
		Map<String, Integer> all = contents(invs, items::containsKey);
		items.forEach((k, n) -> all.merge(k, n, Integer::sum));
		return rewrite(invs, items::containsKey, all);
	}

	/** Takes up to these from the containers. Returns what was actually taken. */
	public static Map<String, Integer> take(List<Inventory> invs, Map<String, Integer> items) {
		Map<String, Integer> have = contents(invs, items::containsKey);
		Map<String, Integer> taken = new LinkedHashMap<>();
		items.forEach((k, n) -> {
			int t = Math.min(n, have.getOrDefault(k, 0));
			if (t > 0) {
				taken.put(k, t);
				have.merge(k, -t, Integer::sum);
			}
		});
		rewrite(invs, items::containsKey, have);
		return taken;
	}

	// ------------------------------------------------------------------ the stores

	static boolean stores(String id) {
		return Good.ofItem(id) != null;
	}

	/**
	 * Counts what's in the storehouse against what was set out last time (what a player took or put
	 * in is taken from or given to the stores), then sets the stores out afresh. Does nothing if the
	 * village has no storehouse or its land isn't loaded.
	 *
	 * @return what was found changed, by good (taken negative)
	 */
	public static Map<Good, Integer> setOutStores(ServerWorld world, Village v) {
		Building b = v.building(BuildingKind.STOREHOUSE);
		if (b == null || v.economy == null) {
			return Map.of();
		}
		List<Inventory> invs = containers(world, b);
		if (invs.isEmpty()) {
			return Map.of();
		}
		Map<String, Integer> found = contents(invs, WorkLife::stores);
		List<StoreDisplay.Stack> foundStacks = new ArrayList<>();
		found.forEach((k, n) -> foundStacks.add(new StoreDisplay.Stack(k, n)));
		Map<Good, Integer> delta = v.storesShown == null ? Map.of() : StoreDisplay.delta(v.storesShown, StoreDisplay.count(foundStacks));
		delta.forEach((g, d) -> {
			if (d > 0) {
				v.economy.add(g, d);
			} else {
				v.economy.take(g, -d);
			}
		});
		int free = 0;
		for (Inventory inv : invs) {
			for (int i = 0; i < inv.size(); i++) {
				ItemStack s = inv.getStack(i);
				free += s.isEmpty() || (!s.hasNbt() && stores(id(s))) ? 1 : 0;
			}
		}
		List<StoreDisplay.Stack> plan = StoreDisplay.plan(v.economy.stock, free);
		// written slot by slot, so a good's items fill the barrels in order
		for (Inventory inv : invs) {
			for (int i = 0; i < inv.size(); i++) {
				ItemStack s = inv.getStack(i);
				if (!s.isEmpty() && !s.hasNbt() && stores(id(s))) {
					inv.setStack(i, ItemStack.EMPTY);
				}
			}
		}
		int k = 0;
		for (Inventory inv : invs) {
			for (int i = 0; i < inv.size() && k < plan.size(); i++) {
				if (inv.getStack(i).isEmpty()) {
					StoreDisplay.Stack st = plan.get(k++);
					ItemStack s = stack(st.item(), st.count());
					if (!s.isEmpty()) {
						inv.setStack(i, s);
					}
				}
			}
			inv.markDirty();
		}
		v.storesShown = new EnumMap<>(StoreDisplay.count(plan));
		return delta;
	}

	/**
	 * Produce carried into the storehouse by a villager: put in the barrels, and counted as set out
	 * (the economy already counted it as made).
	 */
	public static void deliver(ServerWorld world, Village v, Map<String, Integer> items) {
		Building b = v.building(BuildingKind.STOREHOUSE);
		if (b == null || items.isEmpty()) {
			return;
		}
		List<Inventory> invs = containers(world, b);
		if (invs.isEmpty()) {
			return;
		}
		Map<String, Integer> left = put(invs, items);
		if (v.storesShown == null) {
			v.storesShown = new EnumMap<>(Good.class);
		}
		items.forEach((k, n) -> {
			Good g = Good.ofItem(k);
			int in = n - left.getOrDefault(k, 0);
			if (g != null && in > 0) {
				v.storesShown.merge(g, in, Integer::sum);
			}
		});
		BlockPos at = new BlockPos(b.x + b.width / 2, b.y + 1, b.z + b.depth / 2);
		world.playSound(null, at, SoundEvents.BLOCK_BARREL_OPEN, SoundCategory.BLOCKS, 0.6f, 1f);
	}

	/**
	 * Takes these from the stores for the tavern (or anyone else with the right): from the
	 * economy, and the same items out of the storehouse's barrels, if they're there.
	 *
	 * @return what was got, by item
	 */
	public static Map<String, Integer> fetch(ServerWorld world, Village v, Map<String, Integer> items) {
		Map<String, Integer> got = new LinkedHashMap<>();
		if (v.economy == null) {
			return got;
		}
		for (Map.Entry<String, Integer> e : items.entrySet()) {
			Good g = Good.ofItem(e.getKey());
			if (g == null) {
				continue;
			}
			int n = (int) Math.floor(v.economy.take(g, e.getValue()));
			if (n > 0) {
				got.put(e.getKey(), n);
			}
		}
		Building b = v.building(BuildingKind.STOREHOUSE);
		if (b != null && !got.isEmpty()) {
			Map<String, Integer> out = take(containers(world, b), got);
			if (v.storesShown != null) {
				out.forEach((k, n) -> {
					Good g = Good.ofItem(k);
					if (g != null) {
						v.storesShown.merge(g, -n, Integer::sum);
					}
				});
			}
		}
		return got;
	}

	// ------------------------------------------------------------------ the tavern

	static boolean kitchen(String id) {
		if (Kitchen.TO_HAND.contains(id) || Kitchen.READY.contains(id)) {
			return true;
		}
		for (Kitchen.Recipe r : Kitchen.RECIPES) {
			if (r.result().equals(id) || r.ingredients().containsKey(id)) {
				return true;
			}
		}
		return false;
	}

	/** What's in the tavern's pantry. */
	public static Map<String, Integer> pantry(ServerWorld world, Building tavern) {
		return contents(containers(world, tavern), WorkLife::kitchen);
	}

	/** The bowls, bottles, buckets and fuel a cook simply has to hand, topped up. */
	public static void toHand(ServerWorld world, Building tavern) {
		List<Inventory> invs = containers(world, tavern);
		if (invs.isEmpty()) {
			return;
		}
		Map<String, Integer> have = contents(invs, Kitchen.TO_HAND::contains);
		Map<String, Integer> want = new LinkedHashMap<>();
		Map<String, Integer> full = Map.of("minecraft:bowl", 16, "minecraft:glass_bottle", 16, "minecraft:bucket", 3, "minecraft:charcoal", 32);
		full.forEach((k, n) -> {
			if (have.getOrDefault(k, 0) < n) {
				want.put(k, n - have.getOrDefault(k, 0));
			}
		});
		if (!want.isEmpty()) {
			put(invs, want);
		}
	}

	/**
	 * The cook at work: a couple of dishes made from the pantry, with smoke from the smoker. Returns
	 * what was made.
	 */
	public static Map<String, Integer> cook(ServerWorld world, Building tavern, int batches) {
		List<Inventory> invs = containers(world, tavern);
		if (invs.isEmpty()) {
			return Map.of();
		}
		Map<String, Integer> pantry = contents(invs, WorkLife::kitchen);
		Map<String, Integer> before = new LinkedHashMap<>(pantry);
		Map<String, Integer> made = Kitchen.cook(pantry, batches);
		if (made.isEmpty()) {
			return made;
		}
		// write back only what changed, so the bowls and the rest stay put
		Map<String, Integer> changed = new LinkedHashMap<>();
		for (String k : before.keySet()) {
			changed.put(k, pantry.getOrDefault(k, 0));
		}
		for (String k : pantry.keySet()) {
			changed.put(k, pantry.get(k));
		}
		rewrite(invs, changed::containsKey, changed);
		BlockPos smoker = find(world, tavern, Blocks.SMOKER);
		if (smoker != null) {
			world.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, smoker.getX() + 0.5, smoker.getY() + 1.1, smoker.getZ() + 0.5, 3, 0.15, 0.1, 0.15, 0.01);
			world.spawnParticles(ParticleTypes.FLAME, smoker.getX() + 0.5, smoker.getY() + 0.4, smoker.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.0);
			world.playSound(null, smoker, SoundEvents.BLOCK_SMOKER_SMOKE, SoundCategory.BLOCKS, 0.8f, 1f);
		}
		return made;
	}

	/** A dish from the pantry for someone at the tavern, or null if there's nothing to eat. */
	@Nullable
	public static String serve(ServerWorld world, Building tavern, Random r) {
		List<Inventory> invs = containers(world, tavern);
		if (invs.isEmpty()) {
			return null;
		}
		Map<String, Integer> pantry = contents(invs, WorkLife::kitchen);
		String dish = Kitchen.serve(pantry, r);
		if (dish != null) {
			Map<String, Integer> changed = new LinkedHashMap<>();
			changed.put(dish, pantry.getOrDefault(dish, 0));
			rewrite(invs, changed::containsKey, changed);
		}
		return dish;
	}

	@Nullable
	public static BlockPos find(ServerWorld world, Building b, net.minecraft.block.Block block) {
		for (int y = b.y; y < b.y + 3; y++) {
			for (int x = b.x; x < b.x + b.width; x++) {
				for (int z = b.z; z < b.z + b.depth; z++) {
					BlockPos p = new BlockPos(x, y, z);
					if (world.getBlockState(p).isOf(block)) {
						return p;
					}
				}
			}
		}
		return null;
	}
}
