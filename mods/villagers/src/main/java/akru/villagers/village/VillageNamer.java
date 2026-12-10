package akru.villagers.village;

import akru.villagers.content.Culture;
import akru.villagers.content.NameGenerator;
import akru.villagers.core.SeededRandom;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/** Names a village from its culture and its surroundings (water, hills, forest). */
public final class VillageNamer {
	private static final int SAMPLE_RADIUS = 48;

	private VillageNamer() {
	}

	public static String name(ServerWorld world, BlockPos center, Culture culture, Collection<String> taken) {
		boolean water = false;
		boolean hill = center.getY() > world.getSeaLevel() + 28;
		boolean forest = false;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				RegistryEntry<Biome> biome = world.getBiome(center.add(dx * SAMPLE_RADIUS, 0, dz * SAMPLE_RADIUS));
				water |= biome.isIn(BiomeTags.IS_RIVER) || biome.isIn(BiomeTags.IS_OCEAN) || biome.isIn(BiomeTags.IS_BEACH);
				hill |= biome.isIn(BiomeTags.IS_MOUNTAIN) || biome.isIn(BiomeTags.IS_HILL);
				forest |= biome.isIn(BiomeTags.IS_FOREST) || biome.isIn(BiomeTags.IS_TAIGA) || biome.isIn(BiomeTags.IS_JUNGLE);
			}
		}
		Random random = SeededRandom.of(world.getSeed(), center.asLong(), "village-name");
		List<List<String>> special = new ArrayList<>();
		if (water && !culture.waterSuffixes().isEmpty()) {
			special.add(culture.waterSuffixes());
		}
		if (hill && !culture.hillSuffixes().isEmpty()) {
			special.add(culture.hillSuffixes());
		}
		if (forest && !culture.forestSuffixes().isEmpty()) {
			special.add(culture.forestSuffixes());
		}
		List<String> suffixes = culture.settlementSuffixes();
		if (!special.isEmpty() && random.nextFloat() < 0.6f) {
			suffixes = special.get(random.nextInt(special.size()));
		}
		return NameGenerator.settlementName(culture.settlementRoots(), suffixes, random, taken);
	}
}
