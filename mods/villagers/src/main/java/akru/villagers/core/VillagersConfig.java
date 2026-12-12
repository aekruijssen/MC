package akru.villagers.core;

import akru.villagers.Villagers;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Server config, stored at config/villagers.json. Missing fields fall back to the defaults below,
 * and the file is rewritten so new options appear for the player.
 */
public final class VillagersConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static VillagersConfig instance = new VillagersConfig();

	// --- Calendar ---
	/** Days per season for our own calendar. Ignored while Serene Seasons is installed (its setting wins). */
	public int seasonLengthDays = 30;
	/** Year number of the first Spring after the mod starts tracking a world. Villagers that already exist get birth years before this. */
	public int startingYear = 10;

	// --- Simulation ---
	/** Ticks between scans of loaded villagers (registration, village assignment, nameplates). */
	public int scanIntervalTicks = 100;
	/** Max villagers processed per tick during a scan, to spread the work. */
	public int villagersPerTick = 40;

	// --- Villages ---
	/** Blocks from a village centre within which a villager counts as belonging to it. */
	public int villageRadius = 64;
	/** Extra structure ids (e.g. "somemod:big_village") to treat as villages, for mods that don't use the #minecraft:village tag. */
	public List<String> extraVillageStructures = new ArrayList<>();

	// --- Display ---
	/** Put the villager's name on their nameplate. Names set with a name tag are respected and become a nickname. */
	public boolean showNameplates = true;
	/** Show nameplates at all times, not only when looking at the villager. */
	public boolean nameplatesAlwaysVisible = false;

	// --- Phase 1: people ---
	/** Run the villager simulation (needs, mood, decisions, relationships, skills). */
	public boolean simulateVillagers = true;
	/** Let the decision layer steer where villagers walk (home, friends, away from danger, wandering). */
	public boolean decisionsSteerMovement = true;
	/** Elders pass away at the end of the Elder stage. */
	public boolean naturalDeath = true;
	/** Villagers can starve if hunger stays at zero (off until the village economy arrives in Phase 2). */
	public boolean lethalNeeds = false;
	/** Mood and relationships change trade prices. */
	public boolean moodAffectsPrices = true;
	/** Show mood particles (happy/angry villager) now and then. */
	public boolean moodParticles = true;
	public int maxRelationships = 30;
	/** Villagers ask players for items that help their life goals (sneak + right-click to talk, give and gift). */
	public boolean villagerRequests = true;
	/** Villagers pass on rumours, places and techniques in conversation. */
	public boolean villagerGossip = true;
	/** Villagers whose loved ones are killed seek justice against the killer. */
	public boolean seekJustice = true;
	/**
	 * Every village gets a society (customs, faith, leaders, groups, holidays) when first recorded,
	 * and it runs day to day: holidays, elections, groups, laws.
	 */
	public boolean villageSocieties = true;
	/** Villages keep stores: villagers' work fills them, they feed and warm the village, and prices follow supply. */
	public boolean villageEconomy = true;
	/** Newcomers move to thriving villages with free beds; villagers unhappy for a long time move away. */
	public boolean migration = true;
	/**
	 * Villages keep themselves going in the record, loaded or not: couples form, children are born,
	 * and settlers come to small and empty villages (their villagers appear when the land loads).
	 */
	public boolean households = true;
	/**
	 * Villages found in new land start lived-in: a little after a village is first found, it's
	 * given a history of {@link #livedInYears} years (its families, past leaders, faith and
	 * guilds, and its place among its neighbours), as {@code /villagers state generate} would.
	 */
	public boolean livedIn = true;
	/** Towns, and villages raided lately, ring themselves with a wall (a palisade in the woods), and villages doing well do their buildings up. */
	public boolean walls = true;
	public int livedInYears = 60;
	/**
	 * Add a notice board, storehouse and town hall to generated villages (on free land near the
	 * centre, in the village's style). Settlements players built never get buildings unless an op
	 * uses {@code /villagers village build}.
	 */
	public boolean placeCivicBuildings = true;

	// --- The world (Phase 3) ---
	/**
	 * How far quarrels between villages may go: {@code peaceful} (insults and embargoes only),
	 * {@code skirmishes} (raids, no wars), {@code conquest} (wars; the beaten may become vassals) or
	 * {@code total} (raids kill, and the beaten may be sacked).
	 */
	public String conflict = "conquest";
	/** Raiding parties you can see: when a village near you is raided, raiders (pillagers) come for it. */
	public boolean liveRaids = true;
	/** Live raids may break blocks (a ravager comes too, in total war only). */
	public boolean conflictBlockDamage = false;
	/** Players' offences in villages are judged (fines, outlawry, golems), and villagers steal and brawl and are punished. */
	public boolean justice = true;
	/** Villages suffer disasters from their land and the season: fires, floods, droughts, harsh winters, storms, rockfalls, sickness. */
	public boolean disasters = true;
	/** How often disasters strike: 1 as designed, 0.5 half as often, 2 twice. */
	public double disasterRate = 1.0;
	/** Villagers keep routines by who they are: lessons, office hours, the watch, market, the tavern, and laying roads. */
	public boolean routines = true;
	/** Villagers speak their minds in bubbles over their heads, greet players, and talk among themselves. */
	public boolean chatter = true;
	/** Villages lay roads: paths to their buildings, and trails with lamps and signposts toward villages they know by land. */
	public boolean roads = true;
	/** Peddlers, caravans and boats come and go on the ways between villages while players are about. */
	public boolean traffic = true;
	/** Villages that empty out fall into ruin, sacked villages are left half ruined (with conflictBlockDamage), and lost villages of the past stand in ruins near living ones. Only the mod's own buildings ever decay. */
	public boolean ruins = true;
	/** Settlements players built themselves can be raided in the flesh too (their stores are raided either way). */
	public boolean conflictInvolvesPlayerBuilds = false;
	/** Caravans you can see: a trader and llamas walk into a village near you when a trade route brings goods. */
	public boolean caravans = true;

	// --- Players (Phase 4) ---
	/** Villages remember what each player does, word of it travels, and standing moves prices (Hated: no trade). */
	public boolean reputation = true;
	/** Villages post requests from what they really need (supplies, materials, hunts, letters), paid from their treasury. */
	public boolean villageRequests = true;
	/** Players can become citizens of a village (with standing and days lived there), vote in its elections, stand, and lead it. */
	public boolean citizenship = true;

	// --- Events / history ---
	/** Max entries kept in the world event log (older ones are dropped; village chronicles are kept separately). */
	public int maxWorldEvents = 5000;

	public static VillagersConfig get() {
		return instance;
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("villagers.json");
		VillagersConfig loaded = null;
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				loaded = GSON.fromJson(reader, VillagersConfig.class);
			} catch (Exception e) {
				Villagers.LOGGER.error("Could not read {}, using defaults", path, e);
			}
		}
		instance = loaded != null ? loaded : new VillagersConfig();
		instance.sanitize();
		try (Writer writer = Files.newBufferedWriter(path)) {
			GSON.toJson(instance, writer);
		} catch (IOException e) {
			Villagers.LOGGER.warn("Could not write {}", path, e);
		}
	}

	private void sanitize() {
		seasonLengthDays = Math.max(1, seasonLengthDays);
		scanIntervalTicks = Math.max(20, scanIntervalTicks);
		villagersPerTick = Math.max(1, villagersPerTick);
		villageRadius = Math.max(16, villageRadius);
		maxWorldEvents = Math.max(100, maxWorldEvents);
		maxRelationships = Math.max(5, maxRelationships);
		if (conflict == null) {
			conflict = "conquest";
		}
		if (extraVillageStructures == null) {
			extraVillageStructures = new ArrayList<>();
		}
	}
}
