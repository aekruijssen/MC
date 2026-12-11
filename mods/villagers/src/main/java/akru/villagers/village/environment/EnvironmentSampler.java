package akru.villagers.village.environment;

import akru.villagers.Villagers;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.SpawnSettings;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Surveys the land around a village from the loaded world: a grid of columns for biomes, surface,
 * trees and water, and a shallow dig for ores. Only reads chunks that are already loaded, so it
 * never forces chunks to generate. Everything is classified from biome data and tags.
 */
public final class EnvironmentSampler {
	public static final int RADIUS = 48;
	public static final int STEP = 6;
	public static final int ORE_RADIUS = 32;
	public static final int ORE_STEP = 4;
	public static final int ORE_DEPTH = 24;

	private static final Map<String, Float> DOWNFALL = new ConcurrentHashMap<>();
	private static final Map<String, TagKey<net.minecraft.block.Block>> ORES = new LinkedHashMap<>();

	static {
		ORES.put("coal", BlockTags.COAL_ORES);
		ORES.put("iron", BlockTags.IRON_ORES);
		ORES.put("copper", BlockTags.COPPER_ORES);
		ORES.put("gold", BlockTags.GOLD_ORES);
		ORES.put("redstone", BlockTags.REDSTONE_ORES);
		ORES.put("lapis", BlockTags.LAPIS_ORES);
		ORES.put("emerald", BlockTags.EMERALD_ORES);
		ORES.put("diamond", BlockTags.DIAMOND_ORES);
	}

	private EnvironmentSampler() {
	}

	/** @return null if too little of the area is loaded to say anything. */
	@Nullable
	public static EnvironmentProfile survey(ServerWorld world, BlockPos center) {
		List<Sample> samples = new ArrayList<>();
		for (int dx = -RADIUS; dx <= RADIUS; dx += STEP) {
			for (int dz = -RADIUS; dz <= RADIUS; dz += STEP) {
				if (dx * dx + dz * dz > RADIUS * RADIUS) {
					continue;
				}
				Sample s = column(world, center.getX() + dx, center.getZ() + dz);
				if (s != null) {
					samples.add(s);
				}
			}
		}
		if (samples.size() < 20) {
			return null;
		}
		Map<String, Integer> ores = new HashMap<>();
		int scanned = 0;
		BlockPos.Mutable m = new BlockPos.Mutable();
		for (int dx = -ORE_RADIUS; dx <= ORE_RADIUS; dx += ORE_STEP) {
			for (int dz = -ORE_RADIUS; dz <= ORE_RADIUS; dz += ORE_STEP) {
				int x = center.getX() + dx;
				int z = center.getZ() + dz;
				if (!loaded(world, x, z)) {
					continue;
				}
				int top = world.getTopY(Heightmap.Type.OCEAN_FLOOR, x, z);
				for (int y = top - 1; y > top - 1 - ORE_DEPTH && y > world.getBottomY(); y--) {
					BlockState b = world.getBlockState(m.set(x, y, z));
					scanned++;
					for (Map.Entry<String, TagKey<net.minecraft.block.Block>> o : ORES.entrySet()) {
						if (b.isIn(o.getValue())) {
							ores.merge(o.getKey(), 1, Integer::sum);
						}
					}
				}
			}
		}
		return EnvironmentProfile.compute(samples, ores, scanned);
	}

	private static boolean loaded(ServerWorld world, int x, int z) {
		return world.getChunkManager().isChunkLoaded(x >> 4, z >> 4);
	}

	@Nullable
	static Sample column(ServerWorld world, int x, int z) {
		if (!loaded(world, x, z)) {
			return null;
		}
		int ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
		int canopy = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
		int surfaceTop = world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
		BlockPos below = new BlockPos(x, ground - 1, z);
		BlockState top = world.getBlockState(below);
		BlockState cover = world.getBlockState(new BlockPos(x, surfaceTop - 1, z));
		FluidState fluid = top.getFluidState();
		Surface surface;
		if (fluid.isIn(FluidTags.WATER)) {
			surface = Surface.WATER;
		} else if (top.isIn(BlockTags.ICE)) {
			surface = Surface.ICE;
		} else if (cover.isOf(Blocks.SNOW) || top.isOf(Blocks.SNOW_BLOCK) || top.isOf(Blocks.POWDER_SNOW)) {
			surface = Surface.SNOW;
		} else if (top.isIn(BlockTags.SAND) || top.isIn(BlockTags.TERRACOTTA)) {
			surface = Surface.SAND;
		} else if (top.isOf(Blocks.GRASS_BLOCK) || top.isOf(Blocks.MYCELIUM) || top.isOf(Blocks.PODZOL) || top.isOf(Blocks.MOSS_BLOCK)) {
			surface = Surface.GRASS;
		} else if (top.isIn(BlockTags.DIRT) || top.isOf(Blocks.FARMLAND) || top.isOf(Blocks.DIRT_PATH) || top.isOf(Blocks.MUD)) {
			surface = Surface.DIRT;
		} else if (top.isIn(BlockTags.BASE_STONE_OVERWORLD) || top.isIn(BlockTags.STONE_ORE_REPLACEABLES) || top.isOf(Blocks.GRAVEL)) {
			surface = Surface.STONE;
		} else {
			surface = Surface.OTHER;
		}
		boolean tree = canopy > ground + 2 || top.isIn(BlockTags.LOGS);

		RegistryEntry<Biome> entry = world.getBiome(below);
		Biome biome = entry.value();
		String id = entry.getKey().map(k -> k.getValue().toString()).orElse("unknown");
		Set<String> animals = new LinkedHashSet<>();
		for (SpawnSettings.SpawnEntry e : biome.getSpawnSettings().getSpawnEntries(SpawnGroup.CREATURE).getEntries()) {
			animals.add(Registries.ENTITY_TYPE.getId(e.type).toString());
		}
		for (SpawnSettings.SpawnEntry e : biome.getSpawnSettings().getSpawnEntries(SpawnGroup.WATER_AMBIENT).getEntries()) {
			animals.add(Registries.ENTITY_TYPE.getId(e.type).toString());
		}
		return new Sample(id, biome.getTemperature(), downfall(id, biome), surface, tree, ground,
				entry.isIn(BiomeTags.IS_OCEAN) || entry.isIn(BiomeTags.IS_DEEP_OCEAN), entry.isIn(BiomeTags.IS_RIVER),
				entry.isIn(BiomeTags.IS_BEACH), entry.isIn(BiomeTags.IS_MOUNTAIN) || entry.isIn(BiomeTags.IS_HILL), animals);
	}

	/** A biome's rainfall ("downfall"), read through its network codec since there's no getter; cached per biome. */
	static float downfall(String id, Biome biome) {
		return DOWNFALL.computeIfAbsent(id, k -> {
			try {
				JsonElement json = Biome.NETWORK_CODEC.encodeStart(JsonOps.INSTANCE, biome).result().orElse(null);
				if (json != null && json.isJsonObject() && json.getAsJsonObject().has("downfall")) {
					return json.getAsJsonObject().get("downfall").getAsFloat();
				}
			} catch (RuntimeException e) {
				Villagers.LOGGER.debug("Couldn't read the rainfall of biome {}", id, e);
			}
			return 0.4f;
		});
	}
}
