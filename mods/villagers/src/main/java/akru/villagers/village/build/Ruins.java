package akru.villagers.village.build;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ruins: how a building falls apart (roofs first, glass and doors and furnishings gone, stone gone
 * mossy and cracked), what a lost village's fate was, and the diary left in its ruins. Pure.
 */
public final class Ruins {
	/** How far a village that's emptied falls into ruin. */
	public static final double ABANDONED = 0.35;
	/** How far buildings fall in a sacking. */
	public static final double SACKED = 0.5;
	/** Days a village stands empty before it's given up as abandoned. */
	public static final int ABANDON_DAYS = 10;
	/** Most graves dug in a village's graveyard. */
	public static final int MAX_GRAVES = 12;
	/** Characters on a page of a written book. */
	public static final int PAGE = 230;

	public enum Fate {
		KEEP, GONE, WEATHER
	}

	private Ruins() {
	}

	/**
	 * What becomes of one block of a building in ruins: the higher up, the likelier it's fallen (roofs
	 * go first); what's left has a chance of weathering.
	 *
	 * @param severity 0 untouched .. 1 hardly anything left
	 */
	public static Fate fate(int y, int height, double severity, Random r) {
		double up = height <= 1 ? 0 : Math.min(1, Math.max(0, y / (double) (height - 1)));
		double gone = severity * (0.1 + 0.9 * Math.pow(up, 1.5));
		if (r.nextDouble() < gone) {
			return Fate.GONE;
		}
		return r.nextDouble() < 0.3 + 0.5 * severity ? Fate.WEATHER : Fate.KEEP;
	}

	/** Things that don't last in a ruin: glass, doors, beds, lights, cloth, furnishings, workstations, stores. */
	public static boolean fragile(String id) {
		String n = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		return n.contains("glass") || n.endsWith("_door") || n.endsWith("_bed") || n.contains("torch") || n.contains("lantern") || n.contains("carpet")
				|| n.contains("candle") || n.equals("flower_pot") || n.startsWith("potted_") || n.contains("banner") || n.equals("bell")
				|| n.equals("barrel") || n.equals("chest") || n.equals("lectern") || n.equals("composter") || n.equals("smoker")
				|| n.equals("blast_furnace") || n.equals("brewing_stand") || n.equals("cauldron") || n.equals("cartography_table")
				|| n.equals("fletching_table") || n.equals("smithing_table") || n.equals("grindstone") || n.equals("loom") || n.equals("stonecutter")
				|| n.equals("crafting_table") || n.equals("bookshelf") || n.equals("campfire") || n.equals("anvil") || n.equals("hay_block")
				|| n.endsWith("_sign") || n.endsWith("_wall_sign") || n.equals("ladder") || n.equals("bee_nest") || n.equals("beehive");
	}

	/** The weathered form of a block, or null if it doesn't weather. */
	@Nullable
	public static String weathered(String id, Random r) {
		return switch (id) {
			case "minecraft:cobblestone" -> "minecraft:mossy_cobblestone";
			case "minecraft:cobblestone_wall" -> "minecraft:mossy_cobblestone_wall";
			case "minecraft:cobblestone_stairs" -> "minecraft:mossy_cobblestone_stairs";
			case "minecraft:cobblestone_slab" -> "minecraft:mossy_cobblestone_slab";
			case "minecraft:stone_bricks" -> r.nextBoolean() ? "minecraft:mossy_stone_bricks" : "minecraft:cracked_stone_bricks";
			case "minecraft:stone_brick_wall" -> "minecraft:mossy_stone_brick_wall";
			case "minecraft:stone_brick_stairs" -> "minecraft:mossy_stone_brick_stairs";
			case "minecraft:stone_brick_slab" -> "minecraft:mossy_stone_brick_slab";
			case "minecraft:polished_blackstone_bricks" -> "minecraft:cracked_polished_blackstone_bricks";
			case "minecraft:deepslate_bricks" -> "minecraft:cracked_deepslate_bricks";
			case "minecraft:sandstone", "minecraft:cut_sandstone" -> "minecraft:smooth_sandstone";
			case "minecraft:dirt_path", "minecraft:farmland" -> "minecraft:coarse_dirt";
			case "minecraft:grass_block" -> "minecraft:podzol";
			default -> null;
		};
	}

	/** How ruined a lost village is after so many years. */
	public static double severity(int yearsAgo) {
		return Math.min(0.85, 0.35 + yearsAgo / 200.0);
	}

	/**
	 * How a lost village came to its end.
	 *
	 * @param enemy a village that might have sacked it, or null
	 * @param heirs a village its people might have gone to, or null
	 */
	public static String fate(Random r, @Nullable String enemy, @Nullable String heirs) {
		List<String> fates = new ArrayList<>(List.of("a fever took most of its people, and the rest went away",
				"a fire swept through it one dry summer", "the harvests failed three years running, and its people starved or left",
				"the river flooded it, and it was never rebuilt", "a hard winter emptied it"));
		if (enemy != null) {
			fates.add("raiders from " + enemy + " burnt it");
			fates.add("it was sacked in a war with " + enemy);
		}
		if (heirs != null) {
			fates.add("its people went to " + heirs + ", and it was left to fall down");
		}
		return fates.get(r.nextInt(fates.size()));
	}

	/** Where a lost village lies from one that's still there: some way off in some direction, with its distance. */
	public static int[] whereLost(Random r) {
		double a = r.nextDouble() * Math.PI * 2;
		double d = 90 + r.nextDouble() * 90;
		return new int[]{(int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d)};
	}

	/**
	 * A written book's pages for a ruin's diary: a heading, then the lines, never splitting a line
	 * across pages if it fits on one.
	 */
	public static List<String> diary(String heading, List<String> lines) {
		List<String> pages = new ArrayList<>();
		StringBuilder page = new StringBuilder(heading);
		for (String line : lines) {
			String l = line.strip();
			if (l.isEmpty()) {
				continue;
			}
			if (page.length() + l.length() + 2 > PAGE && page.length() > 0) {
				pages.add(page.toString());
				page = new StringBuilder();
			}
			while (l.length() > PAGE) {
				pages.add(l.substring(0, PAGE));
				l = l.substring(PAGE);
			}
			if (page.length() > 0) {
				page.append("\n\n");
			}
			page.append(l);
		}
		if (page.length() > 0) {
			pages.add(page.toString());
		}
		return pages.subList(0, Math.min(pages.size(), 50));
	}

	/** What's written on a grave. */
	public static List<String> epitaph(String given, String family, @Nullable String died) {
		List<String> out = new ArrayList<>();
		out.add("Here lies");
		out.add(given);
		out.add(family == null ? "" : family);
		out.add(died == null ? "" : died);
		return out;
	}

	/** The last lines of a chronicle, the newest last, for a diary. */
	public static List<String> lastLines(List<String> chronicle, int n) {
		return new ArrayList<>(chronicle.subList(Math.max(0, chronicle.size() - n), chronicle.size()));
	}
}
