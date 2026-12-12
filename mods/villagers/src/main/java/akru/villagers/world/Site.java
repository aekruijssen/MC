package akru.villagers.world;

import akru.villagers.village.economy.Economy;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Customs;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A village as the world sees it: enough to trade, talk, quarrel and share ways. Built from a real
 * village in the game, or made up for the headless world harness. The customs and economy are the
 * village's own (changes to them stick).
 */
public final class Site {
	public final int id;
	public final String name;
	public String culture = "";
	@Nullable
	public String faith;
	public Customs customs = new Customs();
	@Nullable
	public Economy economy;
	public int population;
	public int militia;
	/** The leader's temperament, -1..1. */
	public float boldness;
	public float warmth;
	public float temper;
	@Nullable
	public String leader;
	/** The leader's name alone, without their title. */
	@Nullable
	public String leaderName;
	/** The village's laws (its own list: laws added here are its laws). */
	public java.util.List<akru.villagers.village.society.Governance.Law> laws = new java.util.ArrayList<>();
	/** Where the village's own chronicle lines go. */
	public Consumer<String> chronicle = s -> {
	};

	public Site(int id, String name) {
		this.id = id;
		this.name = name;
	}

	public float value(CultureValue v) {
		return customs.value(v);
	}

	/** -1..1 how alike two villages' values are (1 = the same). */
	public static float similarity(Site x, Site y) {
		double dot = 0;
		double nx = 0;
		double ny = 0;
		for (CultureValue v : CultureValue.values()) {
			double a = x.value(v) - 0.5;
			double b = y.value(v) - 0.5;
			dot += a * b;
			nx += a * a;
			ny += b * b;
		}
		if (nx < 1e-9 || ny < 1e-9) {
			return 0.5f;
		}
		return (float) (dot / Math.sqrt(nx * ny));
	}

	/** Strength in a fight: people who can hold a weapon, the militia, and the arms in store. */
	public double strength() {
		double arms = economy == null ? 0 : economy.stock(akru.villagers.village.economy.Good.ARMS);
		return population * 0.5 + militia * 2 + Math.min(arms, population) * 0.8 + value(CultureValue.MARTIAL) * 5;
	}
}
