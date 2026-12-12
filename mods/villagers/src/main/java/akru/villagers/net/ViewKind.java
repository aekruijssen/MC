package akru.villagers.net;

/** What a screen shows / what a link points to. Shared by server and client. */
public enum ViewKind {
	/** A villager, by entity network id (looked at in the world). */
	VILLAGER_ENTITY,
	/** A villager, by profile id (works for unloaded and dead villagers). */
	VILLAGER_PROFILE,
	/** A village, by id. */
	VILLAGE,
	/** The village the player is standing in. */
	VILLAGE_HERE,
	/** A village's notice board: news, laws, the market and the ledger, by village id. */
	NOTICE_BOARD,
	/** The world: regions, routes, relations between villages, news and the world chronicle. */
	WORLD,
	/** A realm, by kingdom id. */
	KINGDOM,
	/** A culture, by culture id. */
	CULTURE,
	/** A faith across the villages that keep it, by name. */
	FAITH,
	/** The guilds of a craft across the villages, by craft. */
	GUILD,
	/** One of a village's establishments, by "villageId:key". */
	ESTABLISHMENT
}
