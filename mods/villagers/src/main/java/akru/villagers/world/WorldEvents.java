package akru.villagers.world;

/**
 * What the world simulation tells the game about: raids and battles (so the game can show them and
 * count the dead), wars and peace, and goods on the road (caravans). The headless harness ignores them.
 */
public interface WorldEvents {
	WorldEvents NONE = new WorldEvents() {
	};

	default void raid(Site attacker, Site defender, Conflict.Raid raid, String today) {
	}

	default void war(Site attacker, Site defender, String cause, String today) {
	}

	default void peace(Site a, Site b, String terms, String today) {
	}

	/** The leading families of two allied villages are joined by a marriage. */
	default void marriage(Site a, Site b, String today) {
	}

	/** Goods worth {@code worth} emeralds set out from one village to the other along a trade route. */
	default void trade(Site from, Site to, double worth, Relation rel) {
	}
}
