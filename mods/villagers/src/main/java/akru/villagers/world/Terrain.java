package akru.villagers.world;

/** What a traveller crosses, simplified from biomes and heights. */
public enum Terrain {
	PLAIN(1.0), DESERT(1.3), SNOW(1.4), FOREST(1.6), SWAMP(2.2), BEACH(1.1), RIVER(0.6), MOUNTAIN(3.5), OCEAN(Double.NaN);

	/** Cost per block of land travel ({@link #RIVER} is the cost along its course; crossing it costs more). */
	private final double cost;

	Terrain(double cost) {
		this.cost = cost;
	}

	public double cost() {
		return cost;
	}

	/** Heights at or above this count as mountain whatever the biome says. */
	public static final int MOUNTAIN_HEIGHT = 110;

	/** What a biome (by its tags) and ground height add up to for a traveller. Pure. */
	public static Terrain classify(boolean ocean, boolean river, boolean beach, boolean mountainous, boolean wooded, boolean swampy,
			boolean dry, boolean snowy, int height) {
		if (ocean) {
			return OCEAN;
		}
		if (river) {
			return RIVER;
		}
		if (mountainous || height >= MOUNTAIN_HEIGHT) {
			return MOUNTAIN;
		}
		if (beach) {
			return BEACH;
		}
		if (swampy) {
			return SWAMP;
		}
		if (wooded) {
			return FOREST;
		}
		if (snowy) {
			return SNOW;
		}
		return dry ? DESERT : PLAIN;
	}
}
