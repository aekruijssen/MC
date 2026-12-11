package akru.villagers.world;

import java.util.ArrayList;
import java.util.List;

/** A cluster of villages bounded by mountains, seas or distance, with a name and shared history. */
public final class Region {
	public int id;
	public String name;
	public String description = "";
	public List<Integer> villages = new ArrayList<>();
	public String recorded = "";
	public List<String> history = new ArrayList<>();
}
