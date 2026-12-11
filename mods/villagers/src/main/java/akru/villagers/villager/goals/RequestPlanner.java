package akru.villagers.villager.goals;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.skills.Skill;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Turns a life goal into a concrete request to players. */
public final class RequestPlanner {
	/** Time to wait after a request is fulfilled or lapses before asking again. */
	public static final double COOLDOWN_SEASONS = 0.2;

	private RequestPlanner() {
	}

	private record Ask(String item, int count, String reason) {
	}

	@Nullable
	public static Request create(LifeGoal goal, @Nullable Skill primary, boolean hasPartner, @Nullable Goals.Justice justice,
			CalendarInstant now, Random random) {
		Ask ask = switch (goal) {
			case MASTER_CRAFT -> primary == null ? null : craft(primary);
			case START_FAMILY -> hasPartner
					? new Ask("minecraft:cake", 1, "to celebrate with my partner")
					: new Ask("minecraft:poppy", 3, "as a gift for someone special");
			case MAKE_FRIENDS -> new Ask("minecraft:cookie", 8, "to share with new friends");
			case EXPLORE -> pick(random, new Ask("minecraft:map", 1, "to find my way beyond the hills"),
					new Ask("minecraft:compass", 1, "so I don't get lost exploring"));
			case GET_RICH -> new Ask("minecraft:gold_ingot", 4, "to start my savings");
			case EARN_RESPECT -> pick(random, new Ask("minecraft:cake", 1, "for a village feast"),
					new Ask("minecraft:lantern", 4, "to light the village square"),
					new Ask("minecraft:white_banner", 2, "to hang over the meeting place"),
					new Ask("minecraft:bell", 1, "to ring for gatherings"));
			case LIVE_PEACEFULLY -> pick(random, new Ask("minecraft:candle", 4, "to make my home cosy"),
					new Ask("minecraft:flower_pot", 2, "to brighten my home"));
			case SEEK_JUSTICE -> justice == null ? null : justice.againstPlayer()
					? new Ask("minecraft:poppy", 6, "as an apology, for " + justice.forName() + "'s grave")
					: new Ask("minecraft:arrow", 16, "to defend us against " + justice.targetName());
		};
		if (ask == null) {
			return null;
		}
		UUID onlyFrom = goal == LifeGoal.SEEK_JUSTICE && justice != null && justice.againstPlayer() ? justice.playerId() : null;
		int reward = onlyFrom != null ? 0 : Math.max(1, Math.min(8, 1 + ask.count() / 3 + random.nextInt(2)));
		return new Request(goal, ask.item(), ask.count(), ask.reason(), reward, now, onlyFrom);
	}

	private static Ask craft(Skill s) {
		return switch (s) {
			case FARMING -> new Ask("minecraft:bone_meal", 16, "to grow a prize harvest");
			case FISHING -> new Ask("minecraft:string", 8, "to mend my nets");
			case HUSBANDRY -> new Ask("minecraft:wheat", 16, "to feed the herd");
			case SMITHING -> new Ask("minecraft:iron_ingot", 10, "to finish my forge");
			case CRAFTING -> new Ask("minecraft:leather", 8, "to practise my craft");
			case BUILDING -> new Ask("minecraft:stone_bricks", 32, "for a proper workshop");
			case SCHOLARSHIP -> new Ask("minecraft:book", 5, "for my studies");
			case HEALING -> new Ask("minecraft:glowstone_dust", 8, "for my remedies");
			case TRADING -> new Ask("minecraft:paper", 12, "for my ledgers");
		};
	}

	private static Ask pick(Random random, Ask... asks) {
		return List.of(asks).get(random.nextInt(asks.length));
	}
}
