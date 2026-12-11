package akru.villagers.village.environment;

import java.util.Set;

/**
 * One column sampled around a village. The flags come from biome data and tags, never names, so
 * modded biomes are classified the same way.
 *
 * @param animals entity ids of creatures that spawn in this biome
 */
public record Sample(String biome, float temperature, float rainfall, Surface surface, boolean tree, int height,
		boolean ocean, boolean river, boolean beach, boolean mountain, Set<String> animals) {

	public static Sample of(String biome, float temperature, float rainfall, Surface surface, boolean tree, int height) {
		return new Sample(biome, temperature, rainfall, surface, tree, height, false, false, false, false, Set.of());
	}

	public Sample withWater(boolean ocean, boolean river, boolean beach) {
		return new Sample(biome, temperature, rainfall, surface, tree, height, ocean, river, beach, mountain, animals);
	}

	public Sample withAnimals(Set<String> animals) {
		return new Sample(biome, temperature, rainfall, surface, tree, height, ocean, river, beach, mountain, animals);
	}

	public Sample withMountain(boolean mountain) {
		return new Sample(biome, temperature, rainfall, surface, tree, height, ocean, river, beach, mountain, animals);
	}
}
