package akru.villagers.world;

import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.noise.NoiseConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the land between villages straight from the world generator (heights and biomes), so it
 * works for land nobody has visited and never loads or generates chunks. Player changes to the land
 * aren't seen, which is fine for the lie of the land.
 */
public final class TerrainProbe {
	/** Blocks between samples (more for long ways, so a way never takes more than {@link #MAX_SAMPLES}). */
	public static final int STEP = 16;
	public static final int MAX_SAMPLES = 64;
	/** How far out to look for the sea around a village. */
	static final int COAST_RADIUS = 64;

	private TerrainProbe() {
	}

	/** Fills in the edge from samples along the straight line between the two places. */
	public static void survey(ServerWorld world, WorldState.Node from, WorldState.Node to, Edge e) {
		double d = Math.hypot(to.x - from.x, to.z - from.z);
		int n = (int) Math.max(1, Math.min(MAX_SAMPLES, Math.round(d / STEP)));
		List<TravelCost.Step> steps = new ArrayList<>(n);
		for (int i = 1; i <= n; i++) {
			double t = i / (double) (n + 1);
			steps.add(sample(world, (int) Math.round(from.x + (to.x - from.x) * t), (int) Math.round(from.z + (to.z - from.z) * t)));
		}
		TravelCost.apply(e, steps, d, from.boats() && to.boats(), (from.harbour ? 1 : 0) + (to.harbour ? 1 : 0));
	}

	/** Is there sea within reach of the place (so it has boats)? */
	public static boolean coastal(ServerWorld world, int x, int z) {
		for (int r = COAST_RADIUS / 2; r <= COAST_RADIUS; r += COAST_RADIUS / 2) {
			for (int k = 0; k < 8; k++) {
				double a = k * Math.PI / 4;
				if (sample(world, x + (int) Math.round(Math.cos(a) * r), z + (int) Math.round(Math.sin(a) * r)).terrain() == Terrain.OCEAN) {
					return true;
				}
			}
		}
		return false;
	}

	public static TravelCost.Step sample(ServerWorld world, int x, int z) {
		ChunkGenerator gen = world.getChunkManager().getChunkGenerator();
		NoiseConfig noise = world.getChunkManager().getNoiseConfig();
		int h = gen.getHeight(x, z, Heightmap.Type.OCEAN_FLOOR_WG, world, noise);
		int sea = gen.getSeaLevel();
		RegistryEntry<Biome> b = gen.getBiomeSource().getBiome(x >> 2, Math.max(h, sea) >> 2, z >> 2, noise.getMultiNoiseSampler());
		boolean ocean = b.isIn(BiomeTags.IS_OCEAN) || b.isIn(BiomeTags.IS_DEEP_OCEAN);
		boolean river = b.isIn(BiomeTags.IS_RIVER);
		String path = b.getKey().map(k -> k.getValue().getPath()).orElse("");
		boolean swampy = path.contains("swamp") || path.contains("mangrove");
		boolean dry = path.contains("desert") || path.contains("savanna") || b.isIn(BiomeTags.IS_BADLANDS);
		boolean wooded = b.isIn(BiomeTags.IS_FOREST) || b.isIn(BiomeTags.IS_JUNGLE) || b.isIn(BiomeTags.IS_TAIGA);
		boolean snowy = b.value().getTemperature() < 0.15f;
		Terrain t = Terrain.classify(ocean, river, b.isIn(BiomeTags.IS_BEACH), b.isIn(BiomeTags.IS_MOUNTAIN), wooded, swampy, dry, snowy, h);
		return new TravelCost.Step(t, Math.max(h, sea));
	}
}
