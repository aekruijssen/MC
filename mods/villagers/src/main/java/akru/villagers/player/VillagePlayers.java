package akru.villagers.player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A village's dealings with players: what it remembers of each, and what it's asking for. Saved with the village. */
public final class VillagePlayers {
	/** By player id (as text). */
	public Map<String, Standing> standing = new LinkedHashMap<>();
	public List<Quest> quests = new ArrayList<>();
	public int nextQuest = 1;
	/** Day the requests were last looked over. */
	public long planned = -1000;

	/** Players who belong to the village, by player id. */
	public Map<String, Citizen> citizens = new LinkedHashMap<>();
	/** The coming election, once its candidates are named. */
	@org.jetbrains.annotations.Nullable
	public Ballot ballot;
	/** What a player leader has done this season. */
	public Office office = new Office();
	/** Election news for the village's citizens who are about, sent once. */
	@org.jetbrains.annotations.Nullable
	public String announce;

	public static final class Citizen {
		public String name = "";
		public String since = "";
		/** Wants to stand at the next election. */
		public boolean stands;

		public Citizen() {
		}

		public Citizen(String name, String since) {
			this.name = name;
			this.since = since;
		}
	}

	public boolean busy() {
		return !standing.isEmpty() || !quests.isEmpty() || nextQuest > 1 || !citizens.isEmpty() || ballot != null;
	}

	public Standing of(String player, String name) {
		Standing s = standing.computeIfAbsent(player, k -> new Standing(name));
		if (name != null && !name.isEmpty()) {
			s.name = name;
		}
		return s;
	}
}
