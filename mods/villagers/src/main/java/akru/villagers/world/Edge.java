package akru.villagers.world;

import org.jetbrains.annotations.Nullable;

/** A way between two villages: how far, how hard, by what route, and whether they know of each other. */
public final class Edge {
	public int a;
	public int b;
	public double distance;
	/** Effort to travel it, in flat-land blocks. */
	public double cost;
	public boolean passable;
	/** "overland", "along the river", "by sea", "through the forest", "over the mountains", ... */
	public String route = "overland";
	public float mountain;
	public float forest;
	public float water;
	public float river;
	public boolean known;
	@Nullable
	public String discovered;
	/** How they came to know of each other ("neighbours", "through Oakbury", "a traveller"). */
	@Nullable
	public String how;

	public boolean joins(int x, int y) {
		return (a == x && b == y) || (a == y && b == x);
	}

	public int other(int v) {
		return v == a ? b : a;
	}

	/** Days a traveller (or news) takes along it. */
	public int travelDays() {
		return 1 + (int) (cost / 1500);
	}
}
