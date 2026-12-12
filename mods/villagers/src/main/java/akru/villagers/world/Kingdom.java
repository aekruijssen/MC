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
	/** Who reigns: the capital's leader. */
	public String ruler = "";
	/** The ruler's title ("Monarch", "High Lord"...). */
	public String rulerTitle = "";
	public String reignSince = "";
	/** Those who reigned before, oldest first ("Ada Fenn, 12Sp1 to 15Wi3"). */
	public List<String> rulers = new ArrayList<>();
	/** The crown's own treasury, in emeralds, from the members' taxes. */
	public double treasury;
	/** The share of each member's treasury taken in tax each season. */
	public double taxRate = Kingdoms.TAX;
	/** Taxes taken last season, and relief given. */
	public double lastTaxes;
	public double lastRelief;

	public boolean has(int village) {
		return members.contains(village);
	}
}
