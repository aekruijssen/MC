package akru.villagers.village.economy;

import java.util.List;
import java.util.Map;

/**
 * What each profession makes in a day and what it uses up. Rates are per day for a grown worker of
 * ordinary skill on ordinary land. Professions we don't know (and the jobless) do general labour:
 * cutting wood, quarrying, digging, and tending gardens when food is short.
 */
public final class Trades {
	public record Output(Good good, double rate) {
	}

	/** {@code perUnit}: how much of the input one unit of output uses. */
	public record Input(Good good, double perUnit) {
	}

	/** @param tools whether the work wears out tools (and goes slower without them) */
	public record Trade(String name, List<Output> outputs, List<Input> inputs, boolean tools) {
	}

	public static final Trade LABOUR = new Trade("labour", List.of(), List.of(), true);
	public static final double LABOUR_RATE = 2.0;

	static final Map<String, Trade> BY_PROFESSION = Map.ofEntries(
			Map.entry("farmer", new Trade("farming", List.of(new Output(Good.GRAIN, 5.0), new Output(Good.PRODUCE, 3.0)), List.of(), true)),
			Map.entry("fisherman", new Trade("fishing", List.of(new Output(Good.FISH, 4.5)), List.of(), true)),
			Map.entry("butcher", new Trade("butchery", List.of(new Output(Good.MEAT, 4.0)), List.of(), true)),
			Map.entry("shepherd", new Trade("herding", List.of(new Output(Good.WOOL, 1.5), new Output(Good.MEAT, 1.0)), List.of(), true)),
			Map.entry("leatherworker", new Trade("leatherwork", List.of(new Output(Good.LEATHER, 1.2)), List.of(), true)),
			Map.entry("mason", new Trade("masonry", List.of(new Output(Good.STONE, 3.0)), List.of(), true)),
			Map.entry("toolsmith", new Trade("toolmaking", List.of(new Output(Good.TOOLS, 0.3)), List.of(new Input(Good.ORE, 1.5), new Input(Good.WOOD, 0.8)), false)),
			Map.entry("armorer", new Trade("armouring", List.of(new Output(Good.ARMS, 0.2)), List.of(new Input(Good.ORE, 2.5)), false)),
			Map.entry("weaponsmith", new Trade("weaponsmithing", List.of(new Output(Good.ARMS, 0.25)), List.of(new Input(Good.ORE, 2.0), new Input(Good.WOOD, 0.4)), false)),
			Map.entry("fletcher", new Trade("fletching", List.of(new Output(Good.ARMS, 0.2), new Output(Good.WOOD, 0.6)), List.of(new Input(Good.WOOD, 1.0)), true)),
			Map.entry("librarian", new Trade("scholarship", List.of(new Output(Good.PAPER, 0.8)), List.of(new Input(Good.WOOD, 0.1)), false)),
			Map.entry("cartographer", new Trade("mapmaking", List.of(new Output(Good.PAPER, 0.6)), List.of(new Input(Good.WOOD, 0.1)), false)),
			Map.entry("cleric", new Trade("healing", List.of(new Output(Good.HERBS, 1.2)), List.of(), false)));

	private Trades() {
	}

	/** The trade of a profession id ("minecraft:farmer" or "farmer"); labour for none, nitwits and unknown ones. */
	public static Trade of(String profession) {
		if (profession == null) {
			return LABOUR;
		}
		String p = profession.contains(":") ? profession.substring(profession.indexOf(':') + 1) : profession;
		return BY_PROFESSION.getOrDefault(p, LABOUR);
	}

	/** True if the good is gathered or grown from the land (so the land's yield matters), not made from other goods. */
	public static boolean raw(Good g) {
		return switch (g) {
			case TOOLS, ARMS, PAPER -> false;
			default -> true;
		};
	}
}
