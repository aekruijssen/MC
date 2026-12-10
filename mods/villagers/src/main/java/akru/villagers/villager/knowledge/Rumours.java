package akru.villagers.villager.knowledge;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.VillagerProfile;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Makes the facts villagers learn first-hand. */
public final class Rumours {
	private Rumours() {
	}

	public static Fact rumour(String key, String text, CalendarInstant now) {
		return new Fact(FactKind.RUMOUR, key, text, now, null, null, "", 0f);
	}

	/** News about a player: good ({@code sentiment} &gt; 0) or bad. */
	public static Fact aboutPlayer(String key, String text, UUID player, String playerName, float sentiment, CalendarInstant now) {
		return new Fact(FactKind.RUMOUR, key, text, now, null, player, playerName, sentiment);
	}

	public static Fact place(String key, String text, CalendarInstant now) {
		return new Fact(FactKind.PLACE, key, text, now, null, null, "", 0f);
	}

	public static Fact technique(String skillId, String rank, String text, CalendarInstant now) {
		return new Fact(FactKind.TECHNIQUE, "technique:" + skillId + ":" + rank, text, now, null, null, "", 0f);
	}

	/** Give a fact to a villager who has a mind. */
	public static void tell(@Nullable VillagerProfile p, Fact f) {
		if (p != null && p.hasMind()) {
			p.knowledge.learn(f);
		}
	}

	/** Compass direction from (x1,z1) to (x2,z2), e.g. "north-east". */
	public static String direction(int x1, int z1, int x2, int z2) {
		double angle = Math.toDegrees(Math.atan2(z2 - z1, x2 - x1)); // 0 = east, 90 = south
		String[] names = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};
		int i = (int) Math.round(((angle % 360) + 360) % 360 / 45.0) % 8;
		return names[i];
	}
}
