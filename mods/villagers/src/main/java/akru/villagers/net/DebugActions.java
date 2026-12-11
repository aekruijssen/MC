package akru.villagers.net;

import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.economy.Good;
import akru.villagers.village.society.CultureValue;
import akru.villagers.village.society.Governance;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.skills.Skill;
import akru.villagers.world.Relation;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Every command the debug screen offers, as data: a group (its tab), a label, a command template with
 * {@code {key}} slots, and the parameters that fill them. The client draws a button per action and a
 * dropdown or number box per parameter; it knows nothing about the commands themselves. Pure apart
 * from building NBT, and tested against the real command tree in-game.
 * <p>
 * Parameter sources ({@code src}): {@code village} (here or any village by id), {@code villageId}
 * (any village by id), {@code villager} (villager profile ids), {@code player} (player names),
 * {@code state} (saved state names), or fixed {@code options}.
 */
public final class DebugActions {
	public static final String VILLAGE = "Village";
	public static final String RELATIONS = "Relations";
	public static final String VILLAGER = "Villager";
	public static final String WORLD = "World";
	public static final String STATES = "States";
	public static final String PLAYERS = "Players";
	public static final List<String> GROUPS = List.of(VILLAGE, RELATIONS, VILLAGER, PLAYERS, WORLD, STATES);

	/** One parameter: a dropdown from a source or options, a number box, or a text box. */
	public record Param(String key, String label, String type, String src, List<String[]> options, double min, double max, String def, boolean integer) {
		NbtCompound toNbt() {
			NbtCompound t = new NbtCompound();
			t.putString("key", key);
			t.putString("label", label);
			t.putString("type", type);
			if (src != null) {
				t.putString("src", src);
			}
			if (options != null) {
				NbtList list = new NbtList();
				for (String[] o : options) {
					NbtCompound x = new NbtCompound();
					x.putString("v", o[0]);
					x.putString("l", o[1]);
					list.add(x);
				}
				t.put("options", list);
			}
			t.putDouble("min", min);
			t.putDouble("max", max);
			t.putString("def", def == null ? "" : def);
			t.putBoolean("int", integer);
			return t;
		}
	}

	public record Action(String group, String label, String template, String help, List<Param> params) {
		NbtCompound toNbt() {
			NbtCompound t = new NbtCompound();
			t.putString("group", group);
			t.putString("label", label);
			t.putString("cmd", template);
			t.putString("help", help);
			NbtList ps = new NbtList();
			params.forEach(p -> ps.add(p.toNbt()));
			t.put("params", ps);
			return t;
		}

		/** The command with each slot filled from {@code values} (missing ones from their defaults). */
		public String fill(java.util.Map<String, String> values) {
			String out = template;
			for (Param p : params) {
				String v = values.getOrDefault(p.key(), p.def() == null ? "" : p.def());
				out = out.replace("{" + p.key() + "}", v.replace('\n', ' '));
			}
			return out.trim();
		}
	}

	private DebugActions() {
	}

	// ------------------------------------------------------------------ parameter helpers

	static Param village() {
		return new Param("village", "Village", "choice", "village", null, 0, 0, "here", false);
	}

	static Param villageId(String key, String label) {
		return new Param(key, label, "choice", "villageId", null, 0, 0, "", false);
	}

	static Param villager() {
		return new Param("profile", "Villager", "choice", "villager", null, 0, 0, "", false);
	}

	static Param number(String key, String label, double min, double max, double def, boolean integer) {
		return new Param(key, label, "number", null, null, min, max, def == Math.rint(def) ? String.valueOf((long) def) : String.valueOf(def), integer);
	}

	static Param text(String key, String label, String def) {
		return new Param(key, label, "text", null, null, 0, 0, def, false);
	}

	static Param options(String key, String label, String... valueLabel) {
		List<String[]> out = new ArrayList<>();
		for (int i = 0; i + 1 < valueLabel.length; i += 2) {
			out.add(new String[]{valueLabel[i], valueLabel[i + 1]});
		}
		return new Param(key, label, "choice", null, out, 0, 0, out.isEmpty() ? "" : out.get(0)[0], false);
	}

	static <E extends Enum<E>> Param enumParam(String key, String label, Class<E> type, Function<E, String> name, String... extra) {
		List<String[]> out = new ArrayList<>();
		for (E e : type.getEnumConstants()) {
			out.add(new String[]{e.name().toLowerCase(Locale.ROOT), name.apply(e)});
		}
		for (int i = 0; i + 1 < extra.length; i += 2) {
			out.add(new String[]{extra[i], extra[i + 1]});
		}
		return new Param(key, label, "choice", null, out, 0, 0, out.get(0)[0], false);
	}

	static String pretty(Enum<?> e) {
		String s = e.name().toLowerCase(Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	static Param op() {
		return options("op", "How", "set", "Set to", "add", "Add", "take", "Take away");
	}

	static Action a(String group, String label, String template, String help, Param... params) {
		return new Action(group, label, template, help, List.of(params));
	}

	// ------------------------------------------------------------------ the actions

	public static List<Action> all() {
		List<Action> out = new ArrayList<>();
		String e = "villagers edit {village} ";
		// village
		out.add(a(VILLAGE, "Open village screen", "villagers village {id}", "The village's own screen.", villageId("id", "Village")));
		out.add(a(VILLAGE, "Show stores", e + "stock", "Treasury, food and every good in store.", village()));
		out.add(a(VILLAGE, "Change a good", e + "stock {good} {op} {amount}", "One good, or every good at once.", village(),
				enumParam("good", "Good", Good.class, Good::displayName, "all", "Every good"), op(), number("amount", "Amount", 0, 100000, 50, false)));
		out.add(a(VILLAGE, "Food in days", e + "food {days}", "Food to last this many days, keeping its mix. 0 makes a famine.", village(),
				number("days", "Days", 0, 999, 30, false)));
		out.add(a(VILLAGE, "Treasury", e + "treasury {op} {amount}", "Emeralds in the treasury.", village(), op(), number("amount", "Emeralds", 0, 100000, 50, false)));
		out.add(a(VILLAGE, "Policy", e + "policy {policy} {level}", "How the village is run.", village(),
				enumParam("policy", "Policy", Governance.Policy.class, Governance.Policy::displayName), number("level", "Level (0-100)", 0, 100, 50, false)));
		out.add(a(VILLAGE, "Value", e + "value {value} {level}", "How much the village cares about it; drives quarrels, trade and leaders.", village(),
				enumParam("value", "Value", CultureValue.class, CultureValue::displayName), number("level", "Level (0-100)", 0, 100, 50, false)));
		out.add(a(VILLAGE, "Start a project", e + "project start {kind}", "The village gathers materials and builds it over days.", village(),
				enumParam("kind", "Building", BuildingKind.class, BuildingKind::displayName)));
		out.add(a(VILLAGE, "Finish the project", e + "project finish", "It goes up on the village's next day.", village()));
		out.add(a(VILLAGE, "Cancel the project", e + "project cancel", "Materials go back into the stores.", village()));
		out.add(a(VILLAGE, "Disasters", e + "disaster", "The village's troubles under way.", village()));
		out.add(a(VILLAGE, "Disaster strikes", e + "disaster strike {kind} {severity}", "It strikes now: stores lost, people shaken, neighbours help, relief requests go up.",
				village(), enumParam("kind", "Disaster", akru.villagers.village.disaster.Disaster.Kind.class, akru.villagers.village.disaster.Disaster.Kind::displayName),
				number("severity", "How bad (5-100)", 5, 100, 60, false)));
		out.add(a(VILLAGE, "End disasters", e + "disaster end", "Every disaster under way ends now.", village()));
		out.add(a(VILLAGE, "Rename", e + "rename {name}", "Noted in the village's chronicle.", village(), text("name", "New name", "")));
		out.add(a(VILLAGE, "Build now (here)", "villagers village build {kind}{again}", "In the village you're standing in, on free land (docks on a shore).",
				enumParam("kind", "Building", BuildingKind.class, BuildingKind::displayName), options("again", "Even if it has one", "", "No", " again", "Yes")));
		out.add(a(VILLAGE, "Banner (here)", "villagers village banner", "A banner with the arms of the village you're in."));
		out.add(a(VILLAGE, "Survey the land (here)", "villagers village survey", "Read the land around the village you're in again."));
		// relations
		String r = e + "relation {other} ";
		out.add(a(RELATIONS, "Show", r.trim(), "How the two villages stand.", village(), villageId("other", "With")));
		out.add(a(RELATIONS, "Opinion", r + "opinion {level}", "What they think of each other.", village(), villageId("other", "With"),
				number("level", "Opinion (-100-100)", -100, 100, 0, false)));
		out.add(a(RELATIONS, "Trust", r + "trust {level}", "How far they trust each other.", village(), villageId("other", "With"),
				number("level", "Trust (0-100)", 0, 100, 30, false)));
		out.add(a(RELATIONS, "Status", r + "status {status}", "Peace, tension, embargo or raiding. Use War below for war.", village(), villageId("other", "With"),
				optionsWithout(enumParam("status", "Status", Relation.Status.class, Relation.Status::displayName), "war")));
		out.add(a(RELATIONS, "Treaty", r + "treaty {how} {treaty}", "Agree or break off a treaty.", village(), villageId("other", "With"),
				options("how", "How", "add", "Agree", "remove", "Break off"), enumParam("treaty", "Treaty", Relation.Treaty.class, Relation.Treaty::displayName)));
		out.add(a(RELATIONS, "End truce", r + "truce end", "Lets them fight again.", village(), villageId("other", "With")));
		out.add(a(RELATIONS, "Know the way", r + "know", "Both villages learn the way between them.", village(), villageId("other", "With")));
		for (String[] d : new String[][]{{"raid", "Raid (here)", "That village raids the one you're in; raiders come in the flesh."},
				{"caravan", "Caravan (here)", "That village sends a caravan to the one you're in."},
				{"war", "War (here)", "That village makes war on the one you're in."},
				{"peace", "Peace (here)", "That village makes peace with the one you're in."}}) {
			out.add(a(RELATIONS, d[1], "villagers debug " + d[0] + " {other}", d[2], villageId("other", "From")));
		}
		// villagers
		String v = "villagers edit villager {profile} ";
		out.add(a(VILLAGER, "Show", v + "show", "Needs, skills and personality.", villager()));
		out.add(a(VILLAGER, "Need", v + "need {need} {level}", "How well a need is met (0-100).", villager(),
				enumParam("need", "Need", Need.class, Need::displayName), number("level", "Level (0-100)", 0, 100, 75, false)));
		out.add(a(VILLAGER, "Skill", v + "skill {skill} {level}", "How good they are at it (0-100).", villager(),
				enumParam("skill", "Skill", Skill.class, Skill::displayName), number("level", "Level (0-100)", 0, 100, 50, false)));
		out.add(a(VILLAGER, "Personality", v + "personality {axis} {level}", "From one pole (-100) to the other (100), e.g. cautious to bold.", villager(),
				enumParam("axis", "Trait", Axis.class, x -> x.negative() + " – " + x.positive()), number("level", "Level (-100-100)", -100, 100, 0, false)));
		out.add(a(VILLAGER, "Rename", v + "name {name}", "Given name, or given and family name.", villager(), text("name", "New name", "")));
		// players
		out.add(a(PLAYERS, "My standing", "villagers standing", "Your standing with every village that knows you."));
		out.add(a(PLAYERS, "Set standing", e + "standing {player} {level}", "Moves a player's standing with the village to about this (-100 hated, 100 honoured).",
				village(), new Param("player", "Player", "choice", "player", null, 0, 0, "", false), number("level", "Standing (-100-100)", -100, 100, 50, false)));
		out.add(a(PLAYERS, "Show requests", e + "requests", "What the village is asking players for.", village()));
		out.add(a(PLAYERS, "Post requests now", e + "requests post", "Looks over the village's needs now instead of at the week's end.", village()));
		out.add(a(PLAYERS, "Clear requests", e + "requests clear", "Takes down every request.", village()));
		out.add(a(PLAYERS, "Citizen", e + "citizen {player} {how}", "Make a player a citizen of the village (leaving any other), or strike them off.", village(),
				new Param("player", "Player", "choice", "player", null, 0, 0, "", false), options("how", "How", "add", "Make a citizen", "remove", "Strike off")));
		out.add(a(PLAYERS, "Justice", e + "justice", "Fines owed, outlaws and recent cases in the village.", village()));
		out.add(a(PLAYERS, "Charge a player", e + "justice {player} charge {offence}", "As if the village saw them do it: a fine, a warning or outlawry.",
				village(), new Param("player", "Player", "choice", "player", null, 0, 0, "", false),
				enumParam("offence", "Offence", akru.villagers.village.justice.Justice.Offence.class, akru.villagers.village.justice.Justice.Offence::displayName)));
		out.add(a(PLAYERS, "Pardon", e + "justice {player} pardon", "Clears what the player owes the village, and outlawry.", village(),
				new Param("player", "Player", "choice", "player", null, 0, 0, "", false)));
		out.add(a(PLAYERS, "What I owe", "villagers justice", "Fines you owe and where you're an outlaw."));
		out.add(a(PLAYERS, "My citizenship", "villagers citizenship", "Where you belong, and what the village you're in asks of newcomers."));
		out.add(a(PLAYERS, "Open election", e + "election open", "Names the candidates for the coming election now (elected mayors only).", village()));
		out.add(a(PLAYERS, "Hold election", e + "election hold", "Counts the votes now, citizens' included.", village()));
		out.add(a(PLAYERS, "Government", e + "government {type}", "How the village is led. Elections only happen under an elected mayor.", village(),
				enumParam("type", "Government", akru.villagers.village.society.GovernmentType.class, akru.villagers.village.society.GovernmentType::displayName)));
		// world
		out.add(a(WORLD, "World screen", "villagers world", "Regions, routes, relations, news and the chronicle."));
		out.add(a(WORLD, "List villages", "villagers list", "Every recorded village with its id."));
		out.add(a(WORLD, "Date", "villagers date", "Today's date and season."));
		out.add(a(WORLD, "Advance the calendar", "villagers debug advance {days}", "Days pass for every village (not while Serene Seasons runs the date).",
				number("days", "Days", 1, 3650, 1, true)));
		out.add(a(WORLD, "Recent events", "villagers debug events {count}", "The latest world events.", number("count", "How many", 1, 100, 10, true)));
		out.add(a(WORLD, "Update villagers now", "villagers debug scan", "Process every loaded villager now."));
		// states
		out.add(a(STATES, "List states", "villagers state list", "Saved and bundled states."));
		out.add(a(STATES, "Load a state", "villagers state load {name}{spawn}", "Backs up the current state first. Test states place their villages around you.",
				new Param("name", "State", "choice", "state", null, 0, 0, "", false), options("spawn", "Spawn villagers", " spawn", "Yes", "", "No")));
		out.add(a(STATES, "Export the state", "villagers state export {name}", "Saves every village (and the world) to a file.", text("name", "File name", "my-state")));
		out.add(a(STATES, "Invent history", "villagers state generate {years}{replace}", "Invents a past for the villages and the world.",
				number("years", "Years", 1, 200, 10, true), options("replace", "Replace existing history", "", "No", " replace", "Yes")));
		return out;
	}

	static Param optionsWithout(Param p, String value) {
		List<String[]> kept = p.options().stream().filter(o -> !o[0].equals(value)).toList();
		return new Param(p.key(), p.label(), p.type(), p.src(), kept, p.min(), p.max(), kept.get(0)[0], p.integer());
	}

	public static NbtList toNbt() {
		NbtList list = new NbtList();
		all().forEach(x -> list.add(x.toNbt()));
		return list;
	}
}
