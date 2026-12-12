package akru.villagers.village;

import akru.villagers.Villagers;
import akru.villagers.content.Culture;
import akru.villagers.content.CultureRegistry;
import akru.villagers.content.NameGenerator;
import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.village.build.Builder;
import akru.villagers.village.build.Building;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.build.Layout;
import akru.villagers.village.build.Ruins;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.world.WorldLife;
import akru.villagers.world.WorldState;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SignBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Ruins in the world: a village that's emptied falls into ruin (its buildings decay, its dead get
 * a graveyard, and a diary of its last days is left in a chest); a sacked village is left half
 * ruined; and the lost villages of the past stand in ruins some way from the living ones, raised
 * when a player first comes near.
 */
public final class RuinLife {
	/** How near a player must come for a lost village's ruins to be raised. */
	static final int RAISE_RANGE = 96;
	/** Chance a village remembers a lost neighbour. */
	static final double LOST_CHANCE = 0.45;

	private RuinLife() {
	}

	// ------------------------------------------------------------------ decay

	/** Decays one building: roofs fall in, glass and furnishings go, stone goes mossy, cobwebs gather. Returns blocks changed. */
	public static int decay(ServerWorld world, Building b, double severity, Random r) {
		int top = Math.max(3, b.height) + 1;
		return decay(world, b.x, b.y, b.z, b.x + b.width - 1, b.y + top, b.z + b.depth - 1, severity, r);
	}

	public static int decay(ServerWorld world, int x0, int y0, int z0, int x1, int y1, int z1, double severity, Random r) {
		int changed = 0;
		int height = y1 - y0 + 1;
		for (int y = y1; y >= y0; y--) {
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					BlockPos p = new BlockPos(x, y, z);
					if (!world.isChunkLoaded(x >> 4, z >> 4)) {
						continue;
					}
					BlockState s = world.getBlockState(p);
					if (s.isAir()) {
						if (y > y0 && y < y1 - 1 && r.nextDouble() < 0.015 * severity && !world.getBlockState(p.down()).isAir()) {
							world.setBlockState(p, Blocks.COBWEB.getDefaultState(), Block.NOTIFY_LISTENERS);
						}
						continue;
					}
					if (!s.getFluidState().isEmpty()) {
						continue;
					}
					String id = Registries.BLOCK.getId(s.getBlock()).toString();
					Ruins.Fate fate = Ruins.fragile(id) && severity >= 0.2 ? Ruins.Fate.GONE : Ruins.fate(y - y0, height, severity, r);
					if (fate == Ruins.Fate.GONE && y > y0) {
						world.removeBlockEntity(p); // (so nothing spills)
						world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
						changed++;
					} else if (fate != Ruins.Fate.KEEP) {
						String w = Ruins.weathered(id, r);
						Block nb = w == null ? null : Registries.BLOCK.get(new Identifier(w));
						if (nb != null && nb != Blocks.AIR) {
							world.setBlockState(p, nb.getStateWithProperties(s), Block.NOTIFY_LISTENERS);
							changed++;
						}
					}
				}
			}
		}
		return changed;
	}

	// ------------------------------------------------------------------ graves and diaries

	/** Digs a little graveyard near {@code near}: a mossy headstone and a sign for each. Returns how many. */
	public static int graves(ServerWorld world, BlockPos near, List<List<String>> epitaphs, Random r) {
		if (epitaphs.isEmpty()) {
			return 0;
		}
		int rows = (epitaphs.size() + 3) / 4;
		BlockPos base = null;
		outer:
		for (int d = 10; d <= 26; d += 4) {
			for (int k = 0; k < 8; k++) {
				double a = Math.PI / 4 * k + r.nextDouble() * 0.3;
				BlockPos c = new BlockPos((int) (near.getX() + Math.cos(a) * d), 0, (int) (near.getZ() + Math.sin(a) * d));
				if (plot(world, c, rows)) {
					base = c;
					break outer;
				}
			}
		}
		if (base == null) {
			return 0;
		}
		int n = 0;
		for (int i = 0; i < epitaphs.size(); i++) {
			int x = base.getX() + (i % 4) * 2;
			int z = base.getZ() + (i / 4) * 3;
			int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos stone = new BlockPos(x, y, z);
			world.setBlockState(stone, Blocks.MOSSY_COBBLESTONE_WALL.getDefaultState(), Block.NOTIFY_ALL);
			BlockPos signAt = stone.south();
			world.setBlockState(signAt, Blocks.SPRUCE_SIGN.getDefaultState().with(SignBlock.ROTATION, 0), Block.NOTIFY_ALL);
			if (world.getBlockEntity(signAt) instanceof SignBlockEntity sign) {
				SignText t = new SignText();
				List<String> lines = epitaphs.get(i);
				for (int l = 0; l < Math.min(4, lines.size()); l++) {
					t = t.withMessage(l, Text.literal(lines.get(l)));
				}
				sign.setText(t, true);
				sign.setWaxed(true);
				sign.markDirty();
			}
			BlockPos mound = signAt.south().down();
			if (Builder.natural(world.getBlockState(mound))) {
				world.setBlockState(mound, Blocks.COARSE_DIRT.getDefaultState(), Block.NOTIFY_LISTENERS);
			}
			n++;
		}
		return n;
	}

	/** True if the ground is natural, dry and fairly level for a graveyard of so many rows. */
	static boolean plot(ServerWorld world, BlockPos c, int rows) {
		int min = Integer.MAX_VALUE;
		int max = Integer.MIN_VALUE;
		for (int x = c.getX() - 1; x <= c.getX() + 7; x++) {
			for (int z = c.getZ() - 1; z <= c.getZ() + rows * 3; z++) {
				if (!world.isChunkLoaded(x >> 4, z >> 4)) {
					return false;
				}
				int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
				BlockState ground = world.getBlockState(new BlockPos(x, y - 1, z));
				if (!Builder.natural(ground) || !world.getBlockState(new BlockPos(x, y, z)).isReplaceable()) {
					return false;
				}
				min = Math.min(min, y);
				max = Math.max(max, y);
			}
		}
		return max - min <= 1;
	}

	/** Leaves a chest with a diary in it at {@code at} (on the ground there). */
	@Nullable
	public static BlockPos diary(ServerWorld world, BlockPos at, String title, String author, List<String> pages) {
		if (!world.isChunkLoaded(at.getX() >> 4, at.getZ() >> 4)) {
			return null;
		}
		BlockPos p = at;
		for (int i = 0; i < 6 && !world.getBlockState(p).isReplaceable(); i++) {
			p = p.up();
		}
		world.setBlockState(p, Blocks.CHEST.getDefaultState(), Block.NOTIFY_ALL);
		if (world.getBlockEntity(p) instanceof ChestBlockEntity chest) {
			chest.setStack(13, book(title, author, pages));
			chest.markDirty();
		}
		return p;
	}

	/** A written book. */
	public static ItemStack book(String title, String author, List<String> pages) {
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		NbtList list = new NbtList();
		for (String page : pages) {
			list.add(NbtString.of(Text.Serializer.toJson(Text.literal(page))));
		}
		book.getOrCreateNbt().putString("title", title.length() > 32 ? title.substring(0, 32) : title);
		book.getOrCreateNbt().putString("author", author);
		book.getOrCreateNbt().put("pages", list);
		return book;
	}

	// ------------------------------------------------------------------ villages that empty

	/**
	 * Each day: a village with nobody left is given up after {@link Ruins#ABANDON_DAYS}, and falls into
	 * ruin when its land is next loaded; one people come back to lives again.
	 */
	public static void daily(WorldData data, Village v, List<VillagerProfile> members, CalendarInstant now) {
		String today = SocietyLife.date(now);
		long day = VillageLife.dayIndex(now);
		if (!members.isEmpty()) {
			v.emptySince = Village.PEOPLED;
			if (v.abandoned != null) {
				v.abandoned = null;
				v.pendingRuin.remove("abandon");
				v.addChronicle(today + "  People came to live in " + v.name + " again.");
				data.world.ruins.removeIf(r -> r.name.equals(v.name) && r.near == v.id);
			}
			return;
		}
		boolean everLived = v.populationHistory.values().stream().anyMatch(n -> n > 0) || !v.chronicle.isEmpty() && v.society != null;
		if (!everLived || v.abandoned != null) {
			return;
		}
		if (v.emptySince == Village.PEOPLED) {
			v.emptySince = day;
			return;
		}
		if (day - v.emptySince < Ruins.ABANDON_DAYS) {
			return;
		}
		v.abandoned = today;
		v.addChronicle(today + "  The last of " + v.name + "'s people were gone, and the village was left to fall into ruin.");
		data.world.addChronicle(today + "  " + v.name + " was abandoned.");
		WorldState.Ruin ruin = new WorldState.Ruin();
		ruin.name = v.name;
		ruin.dimension = v.dimension;
		ruin.x = v.center.getX();
		ruin.z = v.center.getZ();
		ruin.fate = "its people died or went away";
		ruin.near = v.id;
		ruin.built = true;
		data.world.ruins.add(ruin);
		if (VillagersConfig.get().ruins && !v.pendingRuin.contains("abandon")) {
			v.pendingRuin.add("abandon");
		}
		data.markDirty();
	}

	/** A sacking, to be shown on the village's buildings when its land is loaded. */
	public static void sacked(Village v) {
		if (VillagersConfig.get().ruins && VillagersConfig.get().conflictBlockDamage) {
			v.pendingRuin.add("sack");
		}
	}

	/** Shows what's waiting on a village whose land is loaded now. Returns true if it did. */
	public static boolean ruin(ServerWorld world, WorldData data, Village v) {
		if (v.pendingRuin.isEmpty() || !world.isChunkLoaded(v.center.getX() >> 4, v.center.getZ() >> 4)) {
			return false;
		}
		Random r = new Random(v.id * 31L + v.chronicle.size());
		for (String what : new ArrayList<>(v.pendingRuin)) {
			if (what.equals("abandon")) {
				for (Building b : v.buildings) {
					decay(world, b, Ruins.ABANDONED, r);
				}
				List<List<String>> epitaphs = new ArrayList<>();
				data.profiles().stream().filter(p -> p.villageId == v.id && p.death != null)
						.sorted((a, b) -> Double.compare(b.death.asSeasons(), a.death.asSeasons())).limit(Ruins.MAX_GRAVES)
						.forEach(p -> epitaphs.add(Ruins.epitaph(p.givenName, p.familyName, SocietyLife.date(p.death))));
				graves(world, v.center, epitaphs, r);
				Building hall = v.building(BuildingKind.TOWN_HALL);
				BlockPos at = hall != null ? new BlockPos(hall.x + hall.width / 2, hall.y + 1, hall.z + hall.depth / 2) : ground(world, v.center);
				diary(world, at, "The last days of " + v.name, v.name, Ruins.diary("The chronicle of " + v.name + ", its last pages.",
						Ruins.lastLines(v.chronicle, 30)));
			} else if (what.equals("sack") && !v.buildings.isEmpty()) {
				for (int i = 0; i < Math.min(2, v.buildings.size()); i++) {
					decay(world, v.buildings.get(r.nextInt(v.buildings.size())), Ruins.SACKED, r);
				}
			}
		}
		v.pendingRuin.clear();
		data.markDirty();
		return true;
	}

	static BlockPos ground(ServerWorld world, BlockPos at) {
		return new BlockPos(at.getX(), world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), at.getZ());
	}

	// ------------------------------------------------------------------ lost villages

	/**
	 * When a village goes on the map, it may remember a lost neighbour: a village some way off that's
	 * long gone, whose ruins will stand there.
	 */
	@Nullable
	public static WorldState.Ruin remember(WorldData data, Village v, long seed, String today) {
		if (!VillagersConfig.get().ruins || data.world.ruins.stream().anyMatch(r -> r.near == v.id)) {
			return null;
		}
		Random r = new Random(seed ^ (v.id * 0x9E3779B97F4A7C15L));
		if (r.nextDouble() >= LOST_CHANCE) {
			return null;
		}
		Culture culture = v.cultureId == null ? null : CultureRegistry.get(v.cultureId);
		Set<String> taken = new HashSet<>();
		data.villages().forEach(o -> taken.add(o.name));
		data.world.ruins.forEach(o -> taken.add(o.name));
		WorldState.Ruin ruin = new WorldState.Ruin();
		ruin.name = culture == null ? "Old " + v.name : NameGenerator.settlementName(culture.settlementRoots(), culture.settlementSuffixes(), r, taken);
		int[] off = Ruins.whereLost(r);
		ruin.dimension = v.dimension;
		ruin.x = v.center.getX() + off[0];
		ruin.z = v.center.getZ() + off[1];
		ruin.yearsAgo = 15 + r.nextInt(140);
		String enemy = null;
		for (Village o : data.villages()) {
			if (o.id != v.id && o.dimension.equals(v.dimension) && r.nextBoolean()) {
				enemy = o.name;
				break;
			}
		}
		ruin.fate = Ruins.fate(r, enemy, v.name);
		ruin.near = v.id;
		ruin.style = VillageLife.style(v);
		data.world.ruins.add(ruin);
		String side = Math.abs(off[0]) > Math.abs(off[1]) ? (off[0] > 0 ? "east" : "west") : (off[1] > 0 ? "south" : "north");
		v.addChronicle(today + "  The old folk tell of " + ruin.name + ", a village that stood out to the " + side + ", some " + ruin.yearsAgo
				+ " years ago, until " + ruin.fate + ".");
		data.markDirty();
		return ruin;
	}

	/** Every ten seconds: raises the ruins of lost villages players have come near, and shows waiting ruin on villages. */
	public static void tick(MinecraftServer server, WorldData data) {
		if (!VillagersConfig.get().ruins) {
			return;
		}
		for (Village v : data.villages()) {
			if (!v.pendingRuin.isEmpty()) {
				ServerWorld world = WorldLife.world(server, v.dimension);
				if (world != null && near(world, v.center.getX(), v.center.getZ(), RAISE_RANGE)) {
					try {
						ruin(world, data, v);
					} catch (RuntimeException e) {
						Villagers.LOGGER.error("Couldn't ruin village {}", v.id, e);
						v.pendingRuin.clear();
					}
				}
			}
		}
		for (WorldState.Ruin r : data.world.ruins) {
			if (r.built) {
				continue;
			}
			ServerWorld world = WorldLife.world(server, r.dimension);
			if (world != null && near(world, r.x, r.z, RAISE_RANGE) && loaded(world, r.x, r.z, 32)) {
				try {
					raise(world, data, r);
				} catch (RuntimeException e) {
					Villagers.LOGGER.error("Couldn't raise the ruins of {}", r.name, e);
				}
				r.built = true;
				data.markDirty();
			}
		}
	}

	static boolean near(ServerWorld world, int x, int z, int range) {
		for (ServerPlayerEntity p : world.getPlayers()) {
			if (!p.isSpectator() && Math.hypot(p.getX() - x, p.getZ() - z) < range) {
				return true;
			}
		}
		return false;
	}

	static boolean loaded(ServerWorld world, int x, int z, int r) {
		for (int dx = -r; dx <= r; dx += 16) {
			for (int dz = -r; dz <= r; dz += 16) {
				if (!world.isChunkLoaded((x + dx) >> 4, (z + dz) >> 4)) {
					return false;
				}
			}
		}
		return true;
	}

	/** Raises a lost village's ruins: a few tumbledown houses and a well, its graves, and the tale of its end in a chest. Returns the buildings. */
	public static List<Building> raise(ServerWorld world, WorldData data, WorldState.Ruin ruin) {
		Random r = new Random(ruin.name.hashCode() * 31L + ruin.x);
		Village near = data.village(ruin.near);
		String style = ruin.style == null || ruin.style.isEmpty() ? (near == null ? "plains" : VillageLife.style(near)) : ruin.style;
		List<Building> built = new ArrayList<>();
		Layout.Context ctx = new Layout.Context(ruin.x, ruin.z, built, List.of(), world.getSeed() ^ ruin.name.hashCode());
		String date = "long ago";
		List<BuildingKind> kinds = new ArrayList<>(List.of(BuildingKind.WELL, BuildingKind.HOUSE, BuildingKind.HOUSE));
		if (r.nextBoolean()) {
			kinds.add(BuildingKind.HOUSE);
		}
		if (ruin.fate.contains("raiders") || ruin.fate.contains("war")) {
			kinds.add(BuildingKind.WATCHTOWER);
		}
		for (BuildingKind k : kinds) {
			Building b = Builder.build(world, ctx, k, style, List.of(), null, date, 0, 30, null);
			if (b != null) {
				built.add(b);
			}
		}
		double severity = Ruins.severity(ruin.yearsAgo);
		for (Building b : built) {
			decay(world, b, severity, r);
		}
		Culture culture = near == null || near.cultureId == null ? null : CultureRegistry.get(near.cultureId);
		List<List<String>> epitaphs = new ArrayList<>();
		int graves = 2 + r.nextInt(5);
		for (int i = 0; i < graves && culture != null; i++) {
			epitaphs.add(Ruins.epitaph(NameGenerator.pick(culture.givenNames(), r, "Someone"), NameGenerator.pick(culture.familyNames(), r, ""),
					ruin.yearsAgo + i / 2 + " years ago"));
		}
		graves(world, new BlockPos(ruin.x, 0, ruin.z), epitaphs, r);
		BlockPos at = built.isEmpty() ? ground(world, new BlockPos(ruin.x, 0, ruin.z))
				: new BlockPos(built.get(built.size() > 1 ? 1 : 0).centre()[0], built.get(built.size() > 1 ? 1 : 0).y + 1, built.get(built.size() > 1 ? 1 : 0).centre()[2]);
		List<String> tale = new ArrayList<>();
		tale.add("I write this in " + ruin.name + ", or what is left of it.");
		tale.add(switch (ruin.fate.contains("fever") ? 0 : ruin.fate.contains("fire") ? 1 : ruin.fate.contains("harvest") ? 2
				: ruin.fate.contains("flood") ? 3 : ruin.fate.contains("winter") ? 4 : ruin.fate.contains("raiders") || ruin.fate.contains("war") ? 5 : 6) {
			case 0 -> "The fever came with the spring rains. First the children, then the old ones. We have buried too many.";
			case 1 -> "The fire started in the bakehouse. By morning there was nothing to save.";
			case 2 -> "Another harvest lost. The stores are empty and the young ones have gone to look for work elsewhere.";
			case 3 -> "The river rose in the night. The houses by the water are gone, and the fields are mud.";
			case 4 -> "The snow has not stopped for a month. There is no more wood to burn.";
			case 5 -> "They came at dusk with torches. We could not hold them.";
			default -> "One by one the families have packed their carts and gone. Soon there will be no one.";
		});
		tale.add("If anyone finds this: " + ruin.name + " was a good place once. Remember us.");
		if (near != null) {
			tale.add("(In " + near.name + " they still say that " + ruin.fate + ".)");
		}
		diary(world, at, "The fall of " + ruin.name, "A villager of " + ruin.name, Ruins.diary("", tale));
		return built;
	}
}
