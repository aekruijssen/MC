package akru.villagers.village.environment;

/** What the top of a sampled column is, simplified. */
public enum Surface {
	GRASS, DIRT, SAND, SNOW, ICE, STONE, WATER, OTHER;

	public boolean farmable() {
		return this == GRASS || this == DIRT;
	}
}
