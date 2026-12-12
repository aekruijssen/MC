package akru.villagers.world;

import java.util.ArrayList;
import java.util.List;

/** A realm: a capital village with the villages that owe it fealty, sharing its law and paying it tribute. */
public final class Kingdom {
	public int id;
	public String name = "";
	public int capital;
	/** Every village in it, the capital first. */
	public List<Integer> members = new ArrayList<>();
	public String founded = "";
	/** How it came about: "conquest" or "union". */
	public String how = "union";
	/** The realm's coin, for banknotes ("Ashford crowns"). */
	public String coin = "";
	public List<String> history = new ArrayList<>();

	public boolean has(int village) {
		return members.contains(village);
	}
}
