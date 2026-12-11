package akru.villagers.player;

import akru.villagers.village.economy.Good;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Something a village asks of passing players, from what it really needs: goods its stores are short
 * of, materials for what it's building, monsters hunted after an attack, or a letter carried to a
 * neighbour. Anyone can help; each delivery is paid for as it's made. Pure; saved with the village.
 */
public final class Quest {
	public enum Kind {
		SUPPLY("Supplies"), BUILD("Building materials"), HUNT("Hunt"), LETTER("Letter");

		private final String displayName;

		Kind(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	public int id;
	public Kind kind;
	public String title = "";
	public String reason = "";
	/** For supplies and materials: the good wanted (any item that counts as it will do). */
	@Nullable
	public Good good;
	public int count;
	public int done;
	/** Emeralds promised for the whole of it, paid out as it's done. */
	public int reward;
	public int paid;
	public String posted = "";
	public long postedDay;
	public long expires;
	/** For letters: where it goes, whether it's a peace offer, and who took it. */
	@Nullable
	public Integer to;
	public String toName = "";
	public boolean peace;
	/** Asked for after a disaster: helping earns more standing. */
	public boolean relief;
	@Nullable
	public String carrier;
	public String carrierName = "";
	/** Who helped, by player id, and how much. */
	public Map<String, Integer> helpers = new LinkedHashMap<>();

	public int remaining() {
		return Math.max(0, count - done);
	}

	public boolean complete() {
		return done >= count;
	}

	public boolean expired(long today) {
		return today >= expires;
	}

	/** How much more standing relief after a disaster earns. */
	public static final float RELIEF_STANDING = 1.5f;

	/** One delivery's worth: what was taken, the emeralds owed for it, and the standing it earns. */
	public record Delivery(int taken, int emeralds, float standing) {
		public static final Delivery NONE = new Delivery(0, 0, 0);
	}

	/**
	 * Takes up to {@code offered} towards the quest from this player.
	 *
	 * @param treasury what the village can pay with now
	 */
	public Delivery deliver(String player, int offered, double treasury) {
		int taken = Math.min(Math.max(0, offered), remaining());
		if (taken == 0) {
			return Delivery.NONE;
		}
		int before = done;
		done += taken;
		helpers.merge(player, taken, Integer::sum);
		int owed = (int) Math.floor((double) reward * done / count) - (int) Math.floor((double) reward * before / count);
		int pay = (int) Math.max(0, Math.min(owed, Math.floor(treasury)));
		paid += pay;
		float worth = (kind == Kind.LETTER ? Reputation.LETTER_CARRIED : Reputation.REQUEST_DONE) * (relief ? RELIEF_STANDING : 1f);
		return new Delivery(taken, pay, worth * taken / count);
	}

	/** A short line for boards and chat: "Grain: 12 of 40 brought (pays 5 emeralds)". */
	public String progress() {
		String pays = reward > 0 ? " · pays " + reward + " emerald" + (reward == 1 ? "" : "s") : " · no pay, but remembered";
		return switch (kind) {
			case HUNT -> done + " of " + count + " monsters" + pays;
			case LETTER -> (carrier == null ? "waiting for someone to carry it" : "carried by " + carrierName) + pays;
			default -> done + " of " + count + " brought" + pays;
		};
	}
}
