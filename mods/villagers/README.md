# Villagers (Fabric 1.20.1)

Villagers become people, villages become communities, and the world becomes a web of villages with history.
See [PROJECT_PLAN.md](PROJECT_PLAN.md) for the full design and roadmap.

**Current state: Phase 1 (the individual).**

## Build & run

Requires JDK 17 (e.g. Temurin 17).

```sh
./gradlew build        # builds build/libs/villagers-<version>.jar and runs the unit tests
./gradlew runClient    # dev client
./gradlew runServer    # dev server (run/ folder)
./gradlew test         # unit tests (fast)
./gradlew runGametest  # in-game tests on a headless server
./gradlew check        # all tests: required before merging a phase
```

See [TESTING.md](TESTING.md) for how tests are organised and the rules for new features.

## License

[MIT](LICENSE): the mod's own code and resources are open source. Minecraft itself is not included
or distributed; you need your own copy of the game.

## What Phase 0 does

- **Villager profiles.** Every villager gets a persistent profile: name (from their culture), birthdate, life stage, culture, village, parents and life history. Profiles survive unloading, zombie conversion and curing. After death they stay on as historical records.
- **Names.** Shown on villagers' nameplates (configurable). Renaming a villager with a name tag is respected and becomes their nickname.
- **Births.** Babies from breeding get their parents and the family name of a parent.
- **Village detection.** Villages are found from bells/meeting points, homes and job sites. They're named from their culture and surroundings (water, hills, forest). Each village records its origin: vanilla, modded, or player-built.
- **Calendar.** Dates use `YearSeasonDay` form (e.g. `22Sp17`). Seasons are 30 days and years are 4 seasons. If Serene Seasons is installed, it controls the seasons.
- **Life stages.** Baby (1 season), Child (3 seasons), Teenager (1 year), Young adult (2 years), Adult (2 years), Elder (1 year).
- **Event log.** Feeds villager life histories and village chronicles.
- **Tabbed screens** for villagers and villages. Tabs for later phases show what's planned.

## What Phase 1 adds

- **Personality and traits.** Five personality axes: Bold/Timid, Warm/Cold, Diligent/Lazy, Curious/Traditional and Calm/Hot-tempered. Each villager also has 1–3 traits (e.g. Brave, Gossip, Green thumb, Holds grudges). Children inherit from their parents, and cultures make some traits more common.
- **Needs and mood.** Eight needs: hunger, rest, safety, comfort, company, purpose, respect and fulfilment. Their surroundings affect them: shelter, rain, cold and seasons, monsters, home, friends nearby, work. Mood ranges from Miserable to Inspired. Every mood comes with its reasons.
- **Decisions.** Villagers pick what to do next (follow routine, eat, rest, seek shelter or safety, socialise, wander, stay home) by weighing needs and personality. The choice steers vanilla AI. The **Decisions** tab shows every option's score and why.
- **Skills and ranks.** Nine skills improve with practice, with diminishing returns. Ranks are Apprentice, Journeyman and Master. Apprentices learn faster with a master mentor in the village.
- **Relationships.** Villagers get to know their neighbours and form friendships and rivalries. Family ties are recorded. Feelings toward each player lean toward vanilla gossip and are kept per player.
- **Memories.** Life events (births, deaths, being attacked, promotions, new friends) are remembered and fade over time. Grudge-holders forget slowly. Family members grieve.
- **Life goals they act on.** Each villager has 1–2 goals: master their craft, start a family, make friends, explore, grow rich, earn respect or live peacefully. They work on the goal they care most about when their needs allow. Examples: practising at the job site, courting someone, seeking out strangers, exploring land they've never seen, looking for customers, comforting unhappy neighbours, or tending their home.
- **Requests.** Villagers ask players for items that help their goal (e.g. "10 iron ingots to finish my forge"). They pay in emeralds, feel grateful, and the goal moves closer.
- **Talking and gifts.** Sneak + right-click a villager to talk: they greet you according to how they feel, say what they need, and share a rumour. Sneak + right-click while holding what they asked for to hand it over, or anything else to give a gift (food, flowers, valuables). Gifts suit the receiver (romantics love flowers, the greedy love emeralds); a second gift on the same day counts for less. Normal right-click still trades.
- **Justice.** When a villager is killed, their family and close friends swear to seek justice. If a player did it, they shun that player and spread the word; the player can make amends by bringing the apology they ask for. If monsters did it, the goal is fulfilled when enough of that kind die near them.
- **Partners.** Romantic villagers, and those who want a family, court the person they get on with best. When the feeling is mutual they become partners.
- **Everyday relationships.** Working the same craft side by side, and facing danger together, bring villagers closer. Hot-tempered villagers sometimes quarrel.
- **Knowledge.** Villagers know places (home, other villages, lands they've explored), rumours (deaths, partners, quarrels, what players have done) and techniques of their craft. They pass these on in conversation; gossips share the most. Good and bad news about a player changes what people think of them, even people who never met them. Techniques learned from masters speed up learning.
- **Specialisations.** On reaching Journeyman, a villager takes up a specialisation suited to their traits (e.g. Farmer → Vintner, Herbalist or Orchardist; Armorer → Shieldwright). Specialists learn faster.
- **Growing older.** Early Teenagers still play; the apprenticeship starts halfway through the stage. New Elders work part-time, then retire halfway through the stage and stay home; elder masters teach better.
- **Growing up and dying.** Babies and Children stay small until they become Teenagers. Only Young adults and Adults who aren't miserable have children. Villagers die of old age at the end of the Elder stage.
- **Prices.** Mood, feelings toward the player, traits and rank move trade prices by up to ±30%.
- **New screen tabs:** Needs, Personality, Skills, Relationships, Allegiances, Goals (focus, progress bars, justice, open request), Memories, Knowledge and Decisions. The village overview shows a mood distribution.

## Pre-seeded worlds: `/villagers state`

To see a lived-in world without waiting for decades of play, generate or load a history.

- **Generate.** `/villagers state generate <years>` gives every recorded village a past of 1–200 years. It works back from today's villagers: parents, grandparents and further ancestors (mostly dead now), siblings, cousins, partners, people who moved away, raids, and how the population changed. It also gives each village a **society** that grew up over those years (see below). The living get memories, relationships, knowledge, skills, ranks and specialisations that fit that past, and their family names follow their parents. `village <id>` limits it to one village. Villages that already have a past, or a generated or loaded society, are skipped unless you add `replace`. A society that was only recorded in play (see below) doesn't count, so a new world can still be given a history. Generated people who were already there are replaced, never doubled up. Generating is reproducible: the same world seed gives the same history.
- **Export.** `/villagers state export <name> [village <id>]` saves everything (villages, their societies, stores and arms, chronicles, people living and dead, families, relationships, memories, knowledge, faiths) to `config/villagers/states/<name>.json`.
- **Load.** `/villagers state load <name> [spawn]` applies a saved or hand-written state. Villages bind by id, or else to the nearest village. Living people bind to existing villagers of a similar age; with `spawn`, missing ones are spawned. The dead and moved away are recorded as history. The bundled example `millbrook` (three generations of the Miller, Reed and Cooper families) works in any world with a village.
- **List.** `/villagers state list` shows saved states and bundled examples.
- **Test states.** Bundled states for trying out the world, each self-contained: they make their villages (with a bell) at set distances from where you stand, so load them with `spawn` in open land. `border-war` (two villages at war), `raiders` (a village harried by raiders), `trade-league` (three allied trading villages, for caravans), `vassal` (a resentful vassal and its weakened overlord) and `harbour` (a fishing village about to finish its dock; load it beside the sea, a lake or a river). A village in a state file can say where it goes with `"at": {"x": 300, "z": 0}` (blocks east and south of where the state is loaded); the village already there is used, or one is made. It can also carry what the village is building (`"project"`).

All of these need op (level 2). `generate` and `load` first save a backup of the current state (only when they're about to change something) as `backup-<date>-<time>` in the same folder, so you can always go back. Note that `generate` rewrites the living villagers' personalities, traits, family names and pasts.

A state file is plain JSON. A minimal example:

```json
{
  "version": 1,
  "name": "Small hamlet",
  "date": "40Su3",
  "villages": [{
    "key": "home",
    "name": "Ashford",
    "founded": "12Sp1",
    "past": ["The well was dug in the first spring."],
    "population": { "30": 8, "40": 12 },
    "people": [
      { "key": "old_tom", "given": "Tom", "family": "Ash", "status": "dead",
        "born": "12Sp4", "died": "38Au20", "deathCause": "old age" },
      { "key": "mara", "given": "Mara", "family": "Ash", "born": "31Wi2",
        "parents": ["old_tom"], "profession": "minecraft:farmer",
        "skills": { "farming": 60 }, "traits": ["green_thumb"],
        "relationships": [{ "to": "old_tom", "affinity": 80 }],
        "memories": [{ "type": "RELATIVE_DIED", "about": "old_tom", "date": "38Au20" }] }
    ]
  }],
  "world": {}
}
```

Add a `"society"` object to a village to give it customs, faiths, government, groups, places, holidays, events and politics. People in it are `{"id": "<person key>", "name": "..."}`. Kinds such as `"elected_mayor"`, `"guild"` or `"tavern"` can be written in any case. Leave any field out to keep what's there. The top-level `world` section holds how villages stand with each other: `relations` (`a`, `b` village keys, `status`, `opinion`, `trust`, `treaties`, `memories`, `overlord`, `war` with its `attacker`, `cause` and `score`, `truceDays`), `regions` (a `name` for the villages listed) and `chronicle`. See `src/main/resources/villagers/example_states/millbrook.json` for every field in use, including a full society.

**Village societies.** Every generated or loaded village can have a society, shaped by its culture (each culture file has a `society` section a data pack can change):

- **Culture.** What it holds dear (community, tradition, faith, honour, wealth, knowledge, strength, freedom, the land), its attitudes to outsiders, trade and violence, and its customs: greetings, partnerships, funerals, inheritance, coming of age, dress, foods, taboos and sayings.
- **Faith.** One or more invented faiths, with tenets, taboos, a symbol, a head of the faith, and how devout people are. Long histories can see a schism, where a newer teaching splits off. Each villager follows one.
- **Government.** Elder council, elected mayor, hereditary chief, guild council, theocracy or strongman, with culture-flavoured titles ("Reeve", "Jarl", "Emir of the Wells"). There's a leader, a council, legitimacy, policies, laws and every past leader: how they came to power (heir, vote, the council's choice, a coup) and how their term ended. A village may reform its government once, or rise up if things go badly.
- **Politics.** Factions (for example "The Old Ways" and "The New Furrow"), alliances, rivalries, family feuds that may end in reconciliation, and the questions the village is arguing about now.
- **Guilds and groups.** Guilds form when enough villagers share a trade, a militia forms after raids, plus religious orders and societies. Each has a founder, a leader, members, influence and a motto.
- **Establishments.** The well, shrine or temple, burial ground, market, tavern, town hall, school, library, mill, granary, watchtower, healer's house, guild halls and family workshops. Each has a founder and a keeper, and some burn down and are rebuilt. These are records for now; Phase 2 puts buildings in the world.
- **Holidays.** Seasonal festivals, holy days, the village's founding day, days of remembrance after deadly raids, and fairs. Each has a date, its customs and how it began. The village overview shows the next holiday, and today's if one is on.
- **Events.** Founding, raids, fires, floods, famines, fevers, hard winters, droughts, good harvests, visitors and discoveries, elections, successions, coups, reforms, new laws, new groups, feuds and schisms. Events have consequences: a famine leads to a granary and a tithe law, a deadly raid to a militia, a watchtower and a day of remembrance.

**Societies in play.** A village that has none (a new world, or one made before this version) gets one recorded from the people living there: today's leader chosen by its culture's rules, a well and shrine, its culture's faith and holidays, but no invented past. Then the society runs day by day:
- children take their parents' faith; leaders who die or leave are replaced, and elections are held when their date comes round;
- on a holiday the village celebrates: villagers who aren't busy feel they belong and are fulfilled (more so the pious on their own faith's holy days), remember it, and the chronicle notes it;
- legitimacy drifts with how happy the village is; once a year a law may be passed, old arguments settle, feuds may end, and a village whose leaders have lost all trust may rise up;
- guilds form when three villagers share a trade and break up when fewer than two remain; members join and leave as they change trade;
- a monster killing a villager is recorded as an attack, shakes trust in the leaders, and, if there are bold adults, a village watch forms.

**Village stats.** The village overview shows Prosperity, Happiness, Comfort, Fulfilment, Safety, Cohesion, Culture strength and Renown, each with what drives it. Happiness, Comfort and Fulfilment also show their spread (lowest, highest and how many are struggling), so a good average can't hide a miserable few.

It's all consistent with the people: every leader, founder, member and keeper was alive and grown at the time. Villagers' life histories mention their part, the living know some of the lore, and feuding families think less of each other. When a leader dies in the game, the office passes on by the village's own rules: an heir, an early election, the council's choice. Groups get new leaders, and family or the same trade takes over the places they kept.

The village screen's **Governance**, **Politics**, **Guilds & Groups**, **Culture**, **Faith**, **Holidays** and **Establishments** tabs show all of this. A villager's **Allegiances** tab shows their faith and roles, and the **Chronicle** merges these events into the village's history.

**Family trees.** The villager screen has a **Family Tree** tab: ancestors up to great-grandparents, partner, siblings and half-siblings, and descendants, each with their lifespan and a link. The village screen has a **Families** tab listing each family, how many generations it spans, and who's alive. Life History shows "Before we knew them", the Chronicle shows "Earlier history", and Population charts the population over the years.

## What Phase 2 adds: the village as a working place

**The land.** When the area around a village is loaded, the mod surveys it: climate (frozen, cold, temperate, tropical, hot and dry), rainfall, water (wells only, ponds, a river, the sea), woods, soil, pasture, fish, stone and ores near the surface, which biomes and animals are there, which crops grow, and its hazards (floods, droughts, harsh winters, wildfires, storms, rockfalls, night raiders). Everything comes from biome data and tags, never biome names, so modded biomes work too. The village screen's **Environment** tab shows it, along with what the current season means for crops and fuel.

**The stores.** Each village keeps stores of grain, vegetables and fruit, meat, fish, wood, stone, ore and coal, tools, arms and armour, wool, leather, paper and herbs, plus a treasury of emeralds. Every day:
- villagers work: what they make depends on their trade, skill, mood, the land and the season (farmers feed about eight people on good land, fewer on sand or snow, and little grows in a frozen winter); smiths turn ore and wood into tools and arms; the jobless cut wood, quarry and dig, and tend gardens when food runs low; without tools, work goes slower;
- the stores feed people (a mix of what's there), warm homes in the cold, clothe people and heal the old; food spoils, more slowly in a granary or storehouse;
- surplus is sold to passing traders and shortages bought, if there's money and the village is open to trade;
- prices follow supply. Villagers' trade prices follow them too: they charge more for what's scarce and pay more for what the village needs. Goods players sell go into the stores and the emeralds they pay go into the treasury.

A hungry villager with nothing in their pockets eats from the stores (up to three meals a day, fewer when food is short). Lean stores leave the village hungry, cold homes in winter cost warmth, and a shortage is noted in the chronicle. Policies matter: the stores levy decides how much is kept back, openness to trade how much is bought and sold, festival spending how much a feast eats, defence how many arms the militia uses. The **Economy** tab shows the stores, how long they'll last, prices, and what was made, used, sold, bought and spoiled this season and last. Prosperity now comes from the stores and treasury as well as work.

**Moving in and out.** Thriving, happy, safe villages with free beds that welcome outsiders draw newcomers, who arrive at the bell. Villagers who stay stressed or miserable for ten days or more may leave for distant lands; family, friends and holding office make them likelier to stay. Their record stays, their offices pass on, and their friends remember them going.

**Arms.** Each village has arms drawn from its culture's colours and what it values most (a cross for faith, a saltire for strength, a roundel for community, a lozenge for wealth, waves for a river or sea village), described on the overview. `/villagers village banner` gives you one.

**Civic buildings.** Generated villages get a **notice board**, then a **storehouse** (it counts as the village granary) and a **town hall** (with the village banner inside), built a few days apart in the village's style (plains, desert, savanna, taiga, snowy, jungle, swamp) on free, flat land near the centre. They're only built on natural ground with nothing standing on it, never over houses, paths, farms or trees. Settlements players build themselves never get buildings unless an op uses `/villagers village build`.

**Building projects.** Once a generated village has its starter buildings, it decides for itself what else to build: a **house** when every bed is taken (if there's food and the leaders favour building), a **watchtower** after monsters attack or when defence is a priority, and **market stalls** in a village open to trade (awnings in the village's colours). Materials (wood, stone, wool) and emeralds come out of the stores, never more than half of what's there at once; then the work takes days, faster with more hands and a higher Building policy. A new house means a free bed, which can bring a newcomer. If there's no free land it tries again a few times, then gives up and returns the materials. The overview and notice board show what's being built and how far along it is.

**Leaders set policy.** At the start of each season the leader looks over the village and nudges its policies, at most ten points at a time: keep more in store and buy food when the larder is low, more for defence after attacks (more still under a bold leader), more building when the village is full, feasts when it's restless, and a warmer or cooler welcome for outsiders depending on room. The chronicle says what changed and why.

**The notice board.** Right-click it to read the village's notices: who leads, the next election and holiday, what the village is arguing about and the latest news; the market (what the village pays well for and what's going cheap); its laws; and its ledger. The lectern in the town hall opens the village's records.

**Factions** now also recruit through friendship: someone who leans their way and has a good friend inside may be won over.

## What Phase 3 adds: the world beyond the village

**The map.** Every village goes on a world map, with a way to every other village within 2000 blocks. The mod reads the land along each way straight from the world generator (heights and biomes), so it works for land nobody has visited and never loads chunks. Flat land is quick, forests and swamps slow, mountains and steep climbs hard. Travelling along a river is easy but crossing one isn't. The open sea cuts off land routes, though two villages on the coast can go by boat. Each way gets a route ("along the river", "over the mountains", "by sea") and a number of days' travel.

**Knowing each other.** Villages within 400 blocks know each other from the start. Others learn of each other through the neighbours they share (faster between trading partners), through rare explorers who cross even mountains, and through you: walk from one village to another within ten days and you bring word of each to the other.

**Regions.** Villages joined by easy ways form regions; mountains, seas and long distances divide them. A region is named for its biggest village and its land ("the Ashford Valley", "the Duneholm Coast", "the Kestrel Highlands"), and keeps its name as villages join it.

**Relations.** Every pair of villages that know each other has a standing: opinion, trust, memories and agreements. Opinion settles where their values, culture and faith, the trade between them, their memories of each other and their openness to outsiders put it, and moves weekly. Leaders' temperaments matter: warm leaders send envoys with gifts, hot-tempered ones trade insults. Friendly villages with goods to swap make **trade agreements**, then **pacts of peace**, **alliances** and **marriages** between leading families. Villages that fall out grow tense, put **embargoes** on each other and break alliances. Each village's chronicle records all this, and the world keeps its own.

**Trade routes.** Goods move daily along trade routes from where they're plentiful to where they're scarce, and emeralds move back. Easy ways carry more.

**News.** Notable events (raids, fires, famines, good harvests, elections, coups, schisms, new buildings...) travel from village to village along known ways at a traveller's pace, and fade after a few villages.

**Cultures.** Trade and alliances slowly pull cultures together; villages cut off from each other drift apart.

**Screens.** The village screen's **Relations** tab shows the village's region and every village it knows: the way there, how they stand, their agreements, trade and recent memories. `/villagers world` opens the **world screen**: regions, routes, relations between villages, news on the roads and the world's chronicle.

**Raids and wars.** How far quarrels go depends on the `conflict` setting (below). Two villages that loathe each other may start raiding, if the bolder, more warlike of them thinks it can win. Raiders carry off food, goods and emeralds; the raided village counts it as an attack (it raises its defence and may form a militia). A pact of peace holds back an honourable village better than a faithless one. Raiding that drags on turns into **war**: allies send help and think the worse of the attacker. Wars are fought in battles and end in victory, defeat or exhaustion. The winner takes tribute, makes the loser a **vassal** (it then pays a tenth of its treasury every season, and may rebel when it grows strong), or in total war **sacks** it. A truce of two years follows. With `conflict` at `total`, people die in raids and battles; otherwise they're wounded.

**Kingdoms.** A village that holds two or more vassals proclaims a realm (the Kingdom of Ashford, the Realm of Brook, the Cley Crown...) with its own coin. A realm can also be made in peace: a big village whose allies love and trust it may unite them, and they swear fealty of their own free will (though a proud, bold village won't bow); later, warm allies may come in one by one. Vassals' vassals are part of the realm too. Each season the members take up one of the capital's laws they haven't got, as the law of the realm, and keep paying tribute. Villages of one realm never raid each other (though a vassal may still rise against its lord), and they stand together in war. A realm loses villages that win their freedom, and falls apart when none are left, or when its capital is itself conquered. Villagers talk about it: the capital's people are proud of it, vassals' people say the crown keeps the peace, or grumble about the tribute. The world view lists the realms.

**Ruins.** A village whose people are all gone is given up as abandoned after ten days, and falls into ruin the next time a player comes near: roofs fall in, doors, glass, beds, lights and workstations are gone, stone goes mossy and cracked, and cobwebs gather. Its dead are buried in a little graveyard nearby (a mossy headstone and a sign each: "Here lies Hilda Moss, 3 Summer, Year 2"), and the last pages of its chronicle are left in a chest in the town hall. If people come to live there again, it's a village again. In total war (with `conflictBlockDamage` on), a sacked village is left with a couple of its buildings half ruined. And villages remember lost neighbours: when a village goes on the map it may tell of a village that stood some 90 to 180 blocks away, long ago, until a fever, a fire, a flood, a hard winter, failed harvests or raiders from a real neighbour ended it, or its people moved away. When a player first comes near, its ruins are there: a broken well, two or three tumbledown houses (and a watchtower, if it fell to raiders), its graves, and a diary of its last days in a chest. The older it is, the less is left. Villagers talk about the ruins near them. Only the mod's own buildings ever decay (config `ruins`).

**Mending.** A living village mends its buildings: each day it puts back blocks of its most damaged building (knocked out by a player, fallen in a sacking, or left from its ruin if people have come back), walls before roofs, a few for each of its people, paid for in wood from the stores. It only fills gaps: anything someone has put in its place is left alone, and crops, flowers, signs and paving aren't touched. The chronicle notes a building made whole again. The healer now gets herbs (ferns) and wax (honeycomb, which beekeepers now take from the hives too) carried to their chest.

**Printing.** Each village prints at its notice board (right-click, not sneaking, with the thing in hand): a sheet of paper gets you this week's news sheet ("The Ashford Herald": news heard from other villages, what's happened at home, the realm, and market prices); a book gets you a copy of the village's chronicle; a book and quill gets you the record of its treaties and dealings with every village it knows (agreements, lordship, wars and what's remembered). In a realm, emeralds are changed for the realm's banknotes ("1 Ashford crown note", good for one emerald anywhere in the realm; the emeralds go to the treasury) and notes are paid out again at any village of the realm, as long as its treasury can; villages outside the realm won't take them, and a fallen realm's notes are worth nothing. With the **Printing Press** mod installed, the news sheet is its newspaper and notes are its printed pages; without it, written books and paper.

**Raiding parties and caravans you can see.** When a village near you is raided, a raiding party of pillagers comes for it from the direction of the raiders' village (and in total war with `conflictBlockDamage`, a ravager). Settlements you built yourself only get raiders in the flesh with `conflictInvolvesPlayerBuilds`. When a trade route brings goods to a village near you, a caravan (a trader with two pack llamas) walks in from the other village. Villagers killed in a raid while their land was unloaded are gone when you get there.

**Docks.** A village on the coast or a river builds a dock when it has sea routes to trade along, or when food runs low and its fishermen could land more. The dock is a plank pier on log piles, running out over the water from a stretch of shore that faces the village. It counts as the village's jetty, so a harbourmaster takes charge. Fishermen land a quarter more fish. Every sea voyage from a village with a dock costs a fifth less, and a village that was cut off by the sea can now reach other villages that have boats.

**The world in state files.** `/villagers state export` now saves the world too: how every pair of villages stands (opinion, trust, agreements, memories, wars, vassals, truces), region names and the world's history, in the file's `world` section. `load` puts it back (villages bind by their keys). `generate` now also invents the world's past: the same years are played out between the villages, so they start with friendships, old grudges, alliances, vassals and wars that have a history.

## What Phase 4 adds: you and the villages

**Standing.** Every village keeps its own opinion of each player, built from what they've done there: trading, gifts, helping villagers, defending the village from monsters, finishing its requests and carrying its letters raise it; hurting its people lowers it, and killing one lowers it a lot. Small everyday deeds count for less the more of them there are, and all deeds fade over the years. How the village's people feel about you counts too. Standing runs from **hated** through **distrusted**, **stranger**, **welcome** and **friend** to **honoured**. It moves prices (friends get a discount, the distrusted pay more), and nobody in a village that hates you will trade with you or take your help.

**Word travels.** A notable deed (a killing, a finished request, a letter delivered) goes in the village's chronicle and travels to the villages that know it, at a traveller's pace, losing half its weight at each village and going no further than two. Villages that hear of it note "Heard that ..." in their opinion of you.

**Requests.** Each week a village looks at its stores and posts up to four requests on its notice board: food or materials it's running short of, what its building project still needs, a hunt when monsters have been at it, and a letter to carry to a neighbour (a letter of peace to one it has fallen out with). Rewards are paid from the treasury at a fair price, and a village never promises more than half of what it has. Sneak + right-click a villager (or sneak on the notice board) with the goods to hand them in; it takes only what's still wanted and pays as you go. Talk to a villager with an empty hand to be told what the village needs, or be given its letter. A letter is a written book: hand it to anyone in the village it's addressed to. A letter of peace may end the tension between them.

**Citizenship.** Live in a village long enough and earn its welcome, and you can become one of its people (`/villagers citizenship apply` while you're there; a villager will mention it once you can). How long and how well liked depends on the village: open villages ask a few days, closed ones a couple of weeks; elders take longer, a Warden less, and chiefs and priests take in only friends. You can belong to one village at a time. A citizen counts for more at home, and other villages see you through your home's eyes: at war with it, they distrust you; allied to it, they warm to you. Fall too far in a village's eyes and it casts you out.

**Elections.** In a village with an elected mayor (or reeve...), the candidates are named a week before each election: the most respected villagers, the one in office, and citizens who stand (`/villagers citizenship stand`, if the village counts you a friend). Every grown villager votes, for whoever they rate highest and like best, and so does every citizen who uses `/villagers vote <name>`. The count goes in the chronicle ("elected Reeve with 9 votes to 6").

**Holding office.** A citizen who wins leads the village. `/villagers office` shows how it's run. Each season you can move each policy by up to 25 (`/villagers office policy taxes 30`); people mind a higher levy and enjoy festival spending, which moves the government's legitimacy, and a government that loses it may be overthrown. You can make one law a season from the village's tradition, or undo one (`/villagers office law enact|repeal <law>`), or step down (`/villagers office resign`). You leave office if you lose the next election, give up your citizenship, or fall out of favour with the village.

**Disasters.** Villages suffer what their land and the season bring: floods on rivers and coasts (mostly in spring), droughts in dry country (summer), harsh winters in the cold, storms on the coast (autumn and winter), rockfalls in the mountains, fires anywhere (twice as often in dry woods and grass, and most in summer), and sickness anywhere (likelier when people are crowded or hungry). A fire burns wood, tools and stores, a flood spoils grain and produce, a storm wrecks the catch, and everyone is shaken. A drought, a harsh winter, a flood or a storm goes on for days, cutting what the land gives or making the cold bite harder, and sickness keeps people from work and needs herbs. Each goes into the village's history and travels as news. Neighbours who think well of the village send what they can spare (and it's remembered), and the village puts up a relief request that pays half as much again and earns more standing. Players in the village see and hear it: smoke and flames, lightning, falling rock, snow. The overview lists troubles under way.

**Crime and justice.** What you do in a village, if one of its people sees it, is judged by its government: breaking the beds, bells, workplaces or buildings of a village (generated villages and the civic buildings the mod places), emptying its chests and barrels, attacking its people, killing one, and, where there's a forest law, felling its trees. Elders are merciful, a Warden or a chief harsh, the guilds hard on theft, and priests set a penance; repeat offenders pay more. A first small offence may be let off with a warning (always for a first tree, and for any small first offence by guest right). Pay a fine within ten days (`/villagers justice pay` in the village, or hand emeralds to anyone there) or be declared an outlaw: nobody there deals with you, its iron golems hunt you, and citizenship is lost, until everything is paid. Killing someone makes you an outlaw at once, unless the village keeps a blood price. The village's own people steal and brawl too, the miserable, hungry, greedy, scheming and hot-tempered most, the honest hardly ever; a watchful village (defence, militia, a watchtower, a night watch) catches more of them, and each government punishes its own way: making amends, fines, penance, the stocks, and exile for the incorrigible. Uncaught thefts cost the government some legitimacy.

**Laws that matter.** Some laws now do something, by name, in every culture and in data packs: a lantern law or fire right means fewer fires, a night watch catches more wrongdoers, a blood price lets a killing be paid for, guest right forgives a stranger's first small offence, a forest law or no felling protects the trees, a healer's due eases sickness, and a water right or shade law eases droughts. The notice board's Laws tab says what each does, with the village's recent cases.

**Places you can see.** Each of a village's establishments gets a building of its own in time, built one at a time as a project from its stores: a well, a tavern (barrels and the cook's smoker behind a bar, stools, tables), a shrine (altar candles, the keeper's brewing stand, benches), a healer's house (brewing stand, cauldron, a sickbed), a workshop (smithing table, grindstone, blast furnace, stonecutter, anvil), a schoolhouse (the teacher's lectern, desks in rows), a library, and the market stall, storehouse, town hall, watchtower and dock as before. Each has its name on a sign over the door ("The Drunken Goose"), and its workstations are the vanilla job sites, so the right villagers come to work there. The Establishments tab says where each one's building stands, or that it has none yet.

**Routines.** Villagers keep a day by who they are: children go to school in the morning, the teacher, healer, smith and other keepers to the places they keep, the innkeeper to the tavern until late, the leader to the town hall for morning office hours, the militia on the watch (at the watchtower or walking a round of the village, sword in hand), tradesmen to the market stall in the afternoon carrying what they make (bread, fish, wool, tools...) and back with an emerald, and most grown folk to the tavern of an evening, the sociable more often. The villager screen says what they're about ("At school", "Keeping The Drunken Goose").

**How a village grows.** New buildings go where they belong, not just on the first free patch. The village gets a square in the middle (paved in its own stones inside an edging, round its bell, with a fountain, a tree in a raised bed or flower beds, benches facing in and lamps at the corners: chiselled sandstone and red sandstone in the desert, stone bricks and andesite on the plains, cobble and mossy cobble in the taiga, and so on). The town hall stands near the square with the notice board beside it; the market and the tavern sit round the square; houses cluster together with the school and the library among them and well away from the tavern; the workshop and the storehouse go further out, near the village's own farmers', butchers' and smiths' job sites; the watchtower stands at the edge. Each site is scored on how flat it is, how far from the middle its kind likes to be, its neighbours, and whether its door opens onto a street; buildings keep a lane between them and never stand in front of each other's doors, and the front faces the street. Flower gardens go in among the houses as the village grows. The buildings themselves have a stone plinth, timber posts along long walls, eaves that hang past the walls, a window in each gable, lanterns on posts by the door and, where there's a hearth or a forge, a smoking chimney. Anyone standing where a building goes is moved out of the way first. A village never runs out of room: when the land near the middle is taken, it looks further out ring by ring (up to 160 blocks), and the next buildings of that kind gather round the first one there, so a new neighbourhood or quarter grows (the chronicle notes it: "Ashford grew out to the north, and a new neighbourhood of houses was begun there."). Woods and hillsides are no bar: builders fell the trees on a site (the whole tree, not just the bit in the way) and terrace a slope of up to five blocks, cutting into the high side with a low stone wall holding back the bank, though open level land is still preferred. The village's border grows with its buildings, so its newest quarters still count as part of it.

**Villagers speak their minds.** Words appear in a bubble over a villager's head (only when a player is near enough to see them). They greet you in their village's own way when you walk up (a clasp of the forearm; two claps and "May your herds grow."; a friend greets you by name, someone who dislikes you glares), say where they're off to ("I could do with a drink.", "Time for bed.", "Fresh breads! Off to market."), and now and then say what's on their mind. That comes from everything the mod knows about them: hunger, tiredness, cold or fear; what happened to them lately ("I still hear the raiders at night.", "I miss Old Tom."); the people in their life; what they think of the leader, the laws (a greedy villager hates a high stores levy, a coward wants more guards), the matters the village is divided on, and their guild, faction or order; the village's sayings and festivals; and other villages, vaguely if they've only heard ("I hear they follow the Moon in Brightwater.", "Have you heard? There's a village called Saltmere, off to the east.") and with opinions if they've been ("When I was in Dunmoor, their warden, Grim Holt, was a fool: they rule by fear there.", "In Fenwick, one family runs everything.", "Gullhaven has a port. I wish we were as far along as them."). When two stand together they talk: one says something, the other agrees, disagrees, or if they feel strongly and have a temper, rows (angry faces, and both remember the quarrel); agreeing makes them fonder of each other. Children chatter about games, not politics. Turn it off with `chatter: false`.

**Quarrels, making up and festivals happen in front of you.** When two villagers fall out, you see it: a sharp exchange in bubbles ("You always do this, Tom!" "Me? Look at yourself!") and angry faces. They make up in person too: some days after a falling-out, a forgiving or warm-hearted villager who runs into their rival apologises ("Can we start over, Tom?" "*nods* I'd like that."), with hearts, and both remember it (grudge-holders hardly ever do). Partners propose in words. On a festival day the whole village (but the tavern keeper, who's never busier, and some of the watch) leaves work at midday and gathers in a ring round the square, dancing, with music, and fireworks over the square as it gets dark.

**Work you can see.** The village stores are really in the storehouse: its barrels and chests hold the village's grain, vegetables, meat, wood, stone, tools and the rest, one item for each unit the stores count, set out afresh each day. Take from them and the stores are the poorer (the chronicle notices a lot going missing); leave things there and the village has them. Farmers, fishers, butchers and shepherds carry the day's harvest or catch to the storehouse late in the afternoon, carrying it in hand (a farmer takes the wheat and beetroot out of their own pockets, keeping back seed potatoes and carrots for sowing). The tavern keeper goes to the stores in the morning for what the kitchen needs (beetroot, potatoes, wheat, meat, fish, mushrooms, but only what the village can spare), carries it back, puts it in the tavern's barrels and cooks at the smoker through the day (beetroot soup, mushroom stew, bread, baked potatoes, steaks), smoke rising. Guests of an evening are served from what's been made, and eat it there ("Mm, beetroot soup!"), or grumble if there's nothing. Bowls, bottles, buckets and charcoal are simply kept to hand in the tavern, not fetched. Each morning someone from the village walks to the well with a bucket and carries it home full; the well never runs dry. At school the teacher stands at the front by the lectern and the children sit at their desks (and get up when lessons end).

**Farms.** Villages build the farm they're short of, out on the edge with the other farms: a fenced field of wheat when bread runs low (tilled either side of a water channel, with a composter and a headland path), carrots, potatoes or beetroot for the pot, sugar cane along two channels when the library wants paper; a cow farm for beef and the tavern's milk; a sheep farm for wool; a poultry farm (a run and coop) for eggs and chicken; an apiary (three hives among flowers) for the tavern's honey; an orchard of fruit trees and berry bushes; a fish pond by the water. Each is fenced with a gate and lamps, and pens have a roofed shelter with hay and a water trough. Animals are brought in when it's built and the herd's made up when it dwindles. The farm's trade works it through the day: farmers harvest what's ripe and sow it again (hoe in hand), cut cane, pick berries and apples, and take honey from full hives; butchers milk the cows and gather eggs; shepherds shear; fishers fish the pond. What they gather is in their pockets, and late in the day they carry it round: wheat, wool, meat and the rest to the storehouse, honey, milk and eggs to the tavern's kitchen, cane to the library. Each farm also adds its yield to the village stores. `/villagers village build crop_farm` (or `orchard`, `bee_farm`, `cow_farm`, `sheep_farm`, `poultry_farm`, `fish_farm`) builds one at once.

**Ports.** A village keeps its little dock, but once it's grown (14 or more people), trades by sea along two or more routes and is keen on trade, it builds a port too: a broad plank wharf along the shore with the harbour's chests, barrels and hay, a long railed pier out into the water, and a two-masted cargo ship (dark timber hull sitting down in the water, white sails, a raised stern with a lantern, a bowsprit) moored alongside the pier, with a gap in its rail to step aboard and its hold in chests on deck. Rowing boats are tied up on the far side of the pier, and replaced if someone takes them. A port fits a shore that isn't dead straight: its wharf is laid over the water and the bank alike. Boat traders sail in to the port rather than the dock, come alongside across from the ship and unload into its hold what their own village has most of (fish, wool, grain and so on; never weapons or tools, and only so much as the hold takes); boats setting out load from the hold. `/villagers village build port` builds one at once.

**Roads.** Builders (the unemployed, masons and a few others, with a shovel) lay a lane from each door to the nearest street, a block at a time, finding the way round buildings, walls and fields, and a two-wide main street with lamps from the middle out to where each trail leaves. Trails to the villages they know by land run all the way between the two (each village lays its half, by road crews out in the country, a few blocks at a time where the land is loaded and no one's standing right there), with a signpost where each end leaves ("To Saltmere, 420 blocks") and a lamp post every 24 blocks. The way is found like the road mods and settlement generators do (A* over the land): it keeps to the contours and valleys rather than climbing, goes round ponds and bridges rivers where it must, follows roads already there, and sways gently from side to side, so it winds with the land rather than running straight. Roads are dirt path on grass, dirt and sand, gravel over bare rock, packed mud on mud, and plank bridges over water; they go round floors, crops and anything built.

**Traffic.** While you're in a village, peddlers and caravans (a trader with pack llamas) walk its trails in and out, and on sea routes boats with a trader aboard sail in to its dock (landing them to walk into the village) or out to sea. Routes that trade more are busier, enemies' are empty, and there are never more than three about at once.

**Screens.** The village screen has **Requests** and **Standing** tabs (your standing there and what it does to prices, what the village remembers of you, how its guilds and factions see you, citizenship and the coming election, and how other travellers stand). The notice board shows the requests too.

## What Phase 5 adds: a living world

**Villages that last.** Villages no longer quietly die out:
- **Families grow in the record.** Couples form and children are born each day, whether or not the village's land is loaded. Children born while no one is there (and settlers who came) are given their villagers, as babies or grown, as soon as the land loads.
- **Settlers** come to small villages, and to empty ones, even ruins, which are lived in again.
- **Better fed.** The stores give a full day's meals, newcomers are drawn to ordinary villages and not just thriving ones, a conviction is forgiven after a season out of trouble, and villagers already living when first seen lean younger.
- **Recorded once.** A big village is no longer recorded twice (once at its middle and once at its bell), which used to leave an empty village with nobody in it. Villages already recorded twice are tidied away when their land is loaded.

**One person, one post.** Posts are shared out:
- **No one keeps everything.** Whoever holds a post already (a place kept, the leadership, a faith or a group) is the last choice for another while anyone holds none. Someone who keeps several places hands one on to a villager with none, now and then (it's in the chronicle). When a keeper dies, a child or one of the same trade with no other post takes over, or the place waits for a new keeper. Places that go with a post stay with it: the temple with its priest, the watchtower with the militia's captain, the hall with the guild's master.
- **Everyone with a trade works at its place.** Clerics go to the healer's or the shrine, librarians to the library or school, fishermen to the port or dock, smiths and masons to the workshop, butchers to the tavern's kitchen, cartographers to the town hall.
- **Age shapes the day.** Teenagers have lessons in the morning and learn a parent's trade in the afternoon. Children play in the square after school. The old teach at the school now and then, sit out in the square of an afternoon, and tell tales at the tavern.
- **The routine holds.** In working hours, villagers keep to their routine rather than wandering off with vanilla's own plans (hunger, danger and storms still come first).

**Together.** Villagers seek each other out:
- **Meeting up.** A villager with time on their hands goes to find someone: their partner, family, a friend (children go to other children, or their own family). The two walk to each other, greet and talk, and know each other a little better for it.
- **Conversations that go on.** A line and its answer can lead to another, each taking a turn to bring something up, for a few turns, unless it ends in an argument.
- **The talk of the village.** Villagers pass on the latest news from the village's chronicle (who was born, who came, who took over the mill) and, for the grown, word from abroad (wars, realms, abandoned villages). Talk is three times as likely at the tavern, in the square and at festivals.
- **The old walk a little slower.**

**Realms.** Kingdoms have a crown:
- **A ruler.** The capital's leader reigns, with a title by the realm's style (Monarch, Sovereign, High Lord, Crowned Head). A new leader at the capital is crowned or succeeds the last, and the whole realm hears of it. Past reigns are remembered.
- **Taxes and relief.** Each season every member but the capital pays the crown 5% of its treasury. The crown sends relief to members going hungry.

**Screens for what spans villages.** Linked from the village screen and from the world screen (`/villagers world`), which gains Realms, Cultures, Faiths and Guilds tabs:
- **A realm:** its capital, ruler, coin, treasury and taxes; its members and their leaders; the court and who reigned before; its history.
- **A culture:** names, the traits its people lean to, its villages, how they're governed and what they believe.
- **A faith:** its tenets and taboos, and every village that keeps it, with how many follow it there and who leads them.
- **A craft's guilds:** every guild of the trade, its master, members and influence.
- **A place:** an establishment's founder, keeper, guild or faith, and who else works there.

**Politics and drama.** History, not calamity: no one dies of any of it.
- **Plots.** When a leader loses their people's trust, someone plots against them: a faction's head, or the boldest of the village. A plot that succeeds puts the ringleader in their place. One that's found out shames them, costs them their council seat and halves their faction's influence, makes the leader surer, and sets the two families against each other.
- **Feuds.** A deep rivalry between families hardens into a feud, and feuds flare up now and then (blows at the well, animals let out, a pointed absence from a wedding).
- **Marriages.** A marriage between two feuding families ends their feud. When two villages agree to a marriage, a real one takes place: an unwed grown villager from each, the leader's kin first, and the one from the smaller village goes to live in the larger (their villager leaves, and arrives in the new home when its land is loaded).
- **Pretenders.** When a realm's crown passes to a new ruler, a bold member's leader may claim it. If their village is strong enough beside the capital, the realm splits and their village breaks away. Otherwise the claim comes to nothing.

**The built world.**
- **More villages, bigger and closer.** A built-in data pack, *Villagers: livelier villages* (on by default; turn it off in the world's data packs), sets villages about 20 chunks apart instead of 34 (at least 6 between them), and lets each grow a step bigger. It only changes the vanilla villages' spacing and size settings; it adds no game files.
- **New worlds start lived-in.** A village found in new land is given a 60-year past (families, past leaders, its faith and guilds, its neighbours) a little after it's first found, as `/villagers state generate` would, once. Villages players built make their own history.
- **Walls.** A village that's grown into a town, or been raided lately, with stone (or wood) in store, rings itself with a wall: stone in the open, a log palisade in the woods. It goes up a stretch at a time round everything the village has built, with lit towers at the corners and along it, gates left open where the roads go out, and around water and anything built. Martial villages build sooner.
- **Nicer houses.** New houses come in two plans: the cottage, and a taller house with a sleeping loft, a ladder up and a second bed.
- **Doing up.** A village with money and food to spare does its buildings up, its halls first: flowers in pots along the front, then a canopy over the door and more flowers round the back.
- **A realm to test.** A new test state, `realm`: Highwold with two vassals, proclaimed a realm at the turn of the season, and Redmarsh, hostile, next door.

## Controls & commands

| Input | What it does |
|---|---|
| **I** key (rebindable) | Looking at a villager: open their screen. Otherwise: open the screen of the village you're in. |
| **Sneak + right-click** a villager | Talk (empty hand; you may be told what the village needs or given its letter), hand over what they or the village asked for, deliver a letter, or give a gift. |
| **Sneak + right-click** a notice board | With goods in hand: hand them in for the village's requests. Empty-handed: take its letter, if there's one to carry. |
| `/villagers standing` | Your standing in every village that knows you. |
| `/villagers citizenship [apply\|leave\|stand\|withdraw]` | Where you belong and what the village you're in asks of newcomers; become a citizen of the village you're in, give it up, or stand (or not) at your village's next election. |
| `/villagers justice [pay]` | What you owe each village and where you're an outlaw; pay in the village you're in. |
| `/villagers vote [<candidate>]` | See your village's coming election, or vote in it. |
| `/villagers office [policy <policy> <0-100>\|law enact\|repeal <law>\|resign]` | If you lead a village: how it's run, and running it. |
| `/villagers inspect [villager]` | Open a villager's screen (the one you're looking at, or a target selector). |
| `/villagers village [id]` | Open a village's screen (the one you're in, or by id). |
| `/villagers list` | List recorded villages. |
| `/villagers world` | Open the world screen: regions, routes, relations, news and the world's chronicle. |
| `/villagers date` | Today's date and season. |
| `/villagers state generate\|export\|load\|list` | (op) Pre-seed history; see above. |
| `/villagers village build <kind> [again]` | (op) Build one now in the village you're in (any village, including your own settlements): `notice_board`, `storehouse`, `town_hall`, `house`, `watchtower`, `market_stall` or `dock` (on a shore within 64 blocks). A village gets only one of each civic building unless you add `again`; houses and stalls can always repeat. |
| `/villagers village banner` | (op) Get a banner with the arms of the village you're in. |
| `/villagers village survey` | (op) Survey the land around the village you're in again. |
| `/villagers edit here\|<id> stock [<good>\|all set\|add\|take <n>]` | (op) Show the stores, or change one good (`grain`, `fish`, `wood`, `tools`, ...) or all of them. `here` is the village you're in; an id works from anywhere, including command blocks. |
| `/villagers edit here\|<id> food <days>` | (op) Set the food in store to last that many days, keeping its mix (once the village has eaten a day). `food 0` makes a famine. |
| `/villagers edit here\|<id> treasury [set\|add\|take <n>]` | (op) Show or change the emeralds in the treasury. |
| `/villagers edit here\|<id> policy <policy> <0-100>` | (op) Set a policy: `taxes`, `trade`, `defence`, `festivals`, `building`, `outsiders`. |
| `/villagers edit here\|<id> value <value> <0-100>` | (op) How much the village cares about a value (`martial`, `honour`, `wealth`, ...), which drives its quarrels, trade and leaders. |
| `/villagers edit here\|<id> project start <kind>\|finish\|cancel` | (op) Start a building project, finish it (it goes up on the village's next day), or give it up (materials go back into the stores). |
| `/villagers edit here\|<id> relation <other> [opinion <-100..100>\|trust <0..100>\|status <status>]` | (op) Show how two villages stand, or set opinion, trust or status (`peace`, `tension`, `embargo`, `skirmishes`; use `debug war`/`debug peace` for wars). |
| `/villagers edit here\|<id> relation <other> treaty add\|remove <treaty>` | (op) Agree or break off `trade`, `alliance`, `non_aggression` or `marriage`. Also `truce end`, and `know` to tell both villages the way between them. |
| `/villagers edit here\|<id> standing <player> [<-100..100>]` | (op) Show or set a player's standing in a village. |
| `/villagers edit here\|<id> requests [post\|clear]` | (op) Show the village's requests, post this week's now, or take them all down. |
| `/villagers edit here\|<id> citizen <player> add\|remove` | (op) Make a player a citizen (leaving any other village), or strike them off. |
| `/villagers edit here\|<id> election open\|hold` | (op) Name the candidates for the coming election now, or count the votes now. Elected mayors only. |
| `/villagers edit here\|<id> government <type>` | (op) Change how the village is led: `elder_council`, `elected_mayor`, `hereditary_chief`, `guild_oligarchy`, `theocracy`, `strongman`. |
| `/villagers edit here\|<id> justice [<player> charge <offence>\|pardon]` | (op) Show fines, outlaws and recent cases; charge a player as if seen (`felling`, `vandalism`, `theft`, `brawl`, `assault`, `murder`), or pardon them. |
| `/villagers edit here\|<id> disaster [strike <kind> [<5-100>]\|end]` | (op) Show the disasters under way, make one strike now (`fire`, `flood`, `drought`, `harsh_winter`, `storm`, `rockfall`, `sickness`; how bad, default 60), or end them all. |
| `/villagers edit here\|<id> rename <name>` | (op) Rename the village (noted in its chronicle). |
| `/villagers edit villager <profile id> show\|need\|skill\|personality\|name ...` | (op) Show a villager's needs, skills and personality, or set a need or skill (0–100), a personality trait (-100 to 100, e.g. cautious to bold) or their name. Profile ids are easiest picked in the debug screen. |
| `/villagers debug ui` | (op) Open the debug screen: every command above as a button, with dropdowns for which village or villager and how, and boxes for amounts. Its output shows in the screen. You can also bind a key to it (Controls → Villagers → Debug screen; unbound by default). |
| **Right-click** a notice board | Read it. The town hall's lectern opens the village screen. |
| `/villagers debug scan` | (op) Update all loaded villagers now. |
| `/villagers debug advance <days>` | (op) Move the calendar forward. Disabled while Serene Seasons controls the date. |
| `/villagers debug events [count]` | (op) Show the most recent world events. |
| `/villagers debug raid\|caravan\|war\|peace <id>` | (op) Village `<id>` raids the village you're in (raiders come in the flesh), sends it a caravan, makes war on it, or makes peace with it. |

On a screen, click blue links to jump to villagers or villages. Use **Back** to return.

## Config: `config/villagers.json`

| Option | Default | Meaning |
|---|---|---|
| `seasonLengthDays` | 30 | Days per season (ignored while Serene Seasons is installed) |
| `startingYear` | 10 | Year number when tracking starts. Villagers that already exist get birth years before it. |
| `scanIntervalTicks` | 100 | How often loaded villagers are checked |
| `villagersPerTick` | 40 | Max villagers updated per tick (spreads the work) |
| `villageRadius` | 64 | Blocks from a village centre that still count as that village |
| `extraVillageStructures` | `[]` | Structure ids of modded villages that aren't in the `#minecraft:village` tag |
| `showNameplates` | true | Show villager names on nameplates |
| `nameplatesAlwaysVisible` | false | Show nameplates at all times, not only when looking at them |
| `maxWorldEvents` | 5000 | Size of the world event log |
| `simulateVillagers` | true | Run needs, moods, relationships and decisions |
| `decisionsSteerMovement` | true | Let decisions set where villagers walk. If off, the mind is simulated but vanilla AI moves them. |
| `naturalDeath` | true | Villagers die of old age at the end of the Elder stage |
| `lethalNeeds` | false | Allow villagers to die of starvation |
| `moodAffectsPrices` | true | Mood, feelings and traits change trade prices |
| `moodParticles` | true | Show particles for very happy or unhappy villagers |
| `maxRelationships` | 30 | Relationships kept per villager. Family and other permanent ties are always kept. |
| `villagerRequests` | true | Villagers ask players for items; sneak + right-click to talk, give and gift. If off, sneak + right-click trades as in vanilla. |
| `villagerGossip` | true | Villagers pass on rumours, places and techniques in conversation |
| `seekJustice` | true | Villagers whose loved ones are killed seek justice |
| `villageEconomy` | true | Villages keep stores; work fills them, they feed and warm the village, prices follow supply |
| `migration` | true | Newcomers move to thriving villages with free beds; long-unhappy villagers move away |
| `livedIn` | true | Villages found in new land are given a past of `livedInYears` (60) years, once |
| `walls` | true | Towns, and villages raided lately, build walls; villages doing well do their buildings up |
| `households` | true | Villages keep going whether loaded or not: couples form, children are born, settlers come to small and empty villages (their villagers appear when the land loads) |
| `placeCivicBuildings` | true | Generated villages get a notice board, storehouse and town hall (player-built settlements never do on their own) |
| `conflict` | `conquest` | How far quarrels between villages go: `peaceful` (insults and embargoes only), `skirmishes` (raids, no wars), `conquest` (wars; the beaten may become vassals), `total` (raids and battles kill; the beaten may be sacked) |
| `liveRaids` | true | When a village near you is raided, a raiding party comes for it in the flesh |
| `conflictBlockDamage` | false | Live raids in total war bring a ravager, which tramples crops and leaves |
| `conflictInvolvesPlayerBuilds` | false | Settlements you built can be raided in the flesh too (their stores are raided either way) |
| `caravans` | true | Caravans you can see walk into villages near you when a trade route brings goods |
| `reputation` | true | Villages remember what each player has done there; standing moves prices and can stop trade |
| `villageRequests` | true | Villages post requests (supplies, building materials, hunts, letters) and pay for them from their treasury |
| `justice` | true | Players' offences in villages are judged (fines, outlawry, golems), and villagers steal and brawl and are punished |
| `disasters` | true | Villages suffer fires, floods, droughts, harsh winters, storms, rockfalls and sickness from their land and the season |
| `disasterRate` | 1.0 | How often disasters strike (0.5 half as often, 2 twice) |
| `routines` | true | Villagers keep routines by who they are (school, office hours, the watch, market, the tavern, the road) |
| `roads` | true | Villages lay paths to their buildings and trails with lamps and signposts toward villages they know by land |
| `traffic` | true | Peddlers, caravans and boats come and go on the ways between villages while players are about |
| `citizenship` | true | Players can become citizens of a village, vote in its elections, stand, and lead it (needs `reputation`) |
| `villageSocieties` | true | Record a society for villages that have none, and run societies day by day (elections, holidays, guilds, militia, legitimacy) |

## Data packs

Cultures live in `data/<namespace>/villagers/cultures/*.json`. A data pack can add new cultures or override the built-in ones (`villagers:plains`, `desert`, `savanna`, `taiga`, `snow`, `jungle`, `swamp`). Each culture lists the villager types it applies to, given and family names, and settlement name parts. Modded villager types with no matching culture use `villagers:plains`. A culture can make traits more or less common with `"trait_bias": { "green_thumb": 1.5 }`.

Professions map to skills in `data/<namespace>/villagers/professions/*.json` (`{ "minecraft:farmer": "farming" }`). Modded professions without a mapping use `crafting`. The block tag `villagers:comfort` lists the blocks that make a home comfortable.

Specialisations live in `data/<namespace>/villagers/specialisations/*.json`, e.g. `{ "minecraft:farmer": ["Orchardist", { "name": "Herbalist", "traits": ["green_thumb"] }] }`. Listed traits make that specialisation likelier.


A culture's optional `society` section sets how its villages organise themselves: `values`, `attitudes`, government weights (`governments`) and `leader_titles`, `customs`, invented `faiths`, `festivals` (a festival's `faith` names one of its faiths), the `hazards` its villages face, traditional `laws` and `tavern_words`. Anything left out comes from a built-in default. See `data/villagers/villagers/cultures/plains.json`.
## Code layout

```
src/main/java/akru/villagers
├── core/           config, world save data, seeded randomness
│   ├── calendar/   seasons, YearSeasonDay dates, life stages (pure logic, unit-tested)
│   ├── season/     SeasonService + optional Serene Seasons bridge
│   └── event/      event bus, history recorder
├── content/        cultures (data pack loader), name generation
├── villager/       profiles, tracker, simulation, vanilla hooks, growth
│   ├── personality/ axes, traits
│   ├── needs/       needs, mood
│   ├── skills/      skills, ranks, apprenticeship, profession data
│   ├── social/      relationships, memories
│   ├── goals/       life goals, goal actions, requests, justice
│   ├── knowledge/   places, rumours, techniques, gossip
│   └── ai/          decisions, price logic
├── village/        villages, detection, naming, stats, daily life (SocietyLife, VillageLife), migration, arms, disasters (village/disaster), crime and justice (village/justice)
│   ├── society/     customs, faiths, government, groups, places, holidays, events (plain data)
│   ├── environment/ climate, land survey, resources, hazards
│   ├── economy/     goods, trades, stores, the day's economy (pure logic)
│   └── build/       civic building plans, site finding, styles, the builder
├── player/         players' standing in villages, word of deeds, requests and letters, citizenship, elections and office
├── world/          the world map, travel costs from terrain, regions, relations, trade routes, news, culture drift
│                   (WorldSim and friends are pure logic; TerrainProbe and WorldLife connect them to the game)
├── net/            screen data (built on the server) and networking
├── command/        /villagers
└── mixin/          births, breeding, prices, trades
src/client/java/akru/villagers/client   keybind, tabbed screen
src/test/java                            unit tests + headless simulation harness
src/gametest/java                        in-game tests (Fabric GameTest)
```
