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

	public Standing of(String player, String name) {
		Standing s = standing.computeIfAbsent(player, k -> new Standing(name));
		if (name != null && !name.isEmpty()) {
			s.name = name;
		}
		return s;
	}
}
