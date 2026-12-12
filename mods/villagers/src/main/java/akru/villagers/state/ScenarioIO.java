package akru.villagers.state;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Reads and writes scenario files in {@code config/villagers/states/<name>.json}. */
public final class ScenarioIO {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
			.registerTypeAdapterFactory(akru.villagers.village.society.LenientEnums.INSTANCE).create();

	private ScenarioIO() {
	}

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("villagers").resolve("states");
	}

	/** Only simple names: letters, digits, dash, underscore. Keeps files inside the folder. */
	public static boolean validName(String name) {
		return name.matches("[A-Za-z0-9_-]{1,64}");
	}

	public static Path path(String name) {
		return folder().resolve(name + ".json");
	}

	public static Scenario fromJson(String json) {
		return normalise(GSON.fromJson(json, Scenario.class));
	}

	/** Fill in what a hand-written file left out. */
	public static Scenario normalise(Scenario s) {
		if (s == null) {
			return null;
		}
		if (s.villages == null) {
			s.villages = new java.util.ArrayList<>();
		}
		for (Scenario.ScenarioVillage v : s.villages) {
			if (v.society != null) {
				v.society.normalise();
			}
		}
		return s;
	}

	public static String toJson(Scenario s) {
		return GSON.toJson(s);
	}

	/** Examples bundled with the mod, used when there's no file of that name in the states folder. */
	public static final List<String> EXAMPLES = List.of("millbrook", "border-war", "raiders", "trade-league", "vassal", "harbour", "realm");

	public static Scenario read(String name) throws IOException {
		if (!Files.exists(path(name)) && EXAMPLES.contains(name)) {
			try (var in = ScenarioIO.class.getResourceAsStream("/villagers/example_states/" + name + ".json")) {
				if (in == null) {
					throw new IOException("bundled example missing");
				}
				return normalise(GSON.fromJson(new java.io.InputStreamReader(in, StandardCharsets.UTF_8), Scenario.class));
			}
		}
		try (Reader r = Files.newBufferedReader(path(name), StandardCharsets.UTF_8)) {
			return normalise(GSON.fromJson(r, Scenario.class));
		}
	}

	public static Path write(String name, Scenario s) throws IOException {
		Files.createDirectories(folder());
		Path p = path(name);
		try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
			GSON.toJson(s, w);
		}
		return p;
	}

	/** Saved states plus the bundled examples. */
	public static List<String> list() {
		java.util.TreeSet<String> names = new java.util.TreeSet<>(EXAMPLES);
		if (Files.isDirectory(folder())) {
			try (Stream<Path> files = Files.list(folder())) {
				files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
						.map(n -> n.substring(0, n.length() - 5)).forEach(names::add);
			} catch (IOException ignored) {
				// just the examples
			}
		}
		return List.copyOf(names);
	}
}
