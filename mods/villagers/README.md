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

- **Generate.** `/villagers state generate <years>` gives every recorded village a past of 1–200 years. It works back from today's villagers: parents, grandparents and further ancestors (mostly dead now), siblings, cousins, partners, people who moved away, raids, good and bad years, and how the population changed. The living get memories, relationships, knowledge, skills, ranks and specialisations that fit that past, and their family names follow their parents. `village <id>` limits it to one village. Villages that already have a past are skipped unless you add `replace`. Generated people who were already there are replaced, never doubled up. Generating is reproducible: the same world seed gives the same history.
- **Export.** `/villagers state export <name> [village <id>]` saves everything (villages, chronicles, people living and dead, families, relationships, memories, knowledge) to `config/villagers/states/<name>.json`.
- **Load.** `/villagers state load <name> [spawn]` applies a saved or hand-written state. Villages bind by id, or else to the nearest village. Living people bind to existing villagers of a similar age; with `spawn`, missing ones are spawned. The dead and moved away are recorded as history. The bundled example `millbrook` (three generations of the Miller, Reed and Cooper families) works in any world with a village.
- **List.** `/villagers state list` shows saved states and bundled examples.

All of these need op (level 2). `generate` and `load` first save a backup of the current state as `backup-<date>-<time>` in the same folder, so you can always go back. Note that `generate` rewrites the living villagers' personalities, traits, family names and pasts.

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

Leave any field out to keep what's there. `world` is reserved for regional state (kingdoms, wars, trade routes, culture) in Phase 3. See `src/main/resources/villagers/example_states/millbrook.json` for every field in use.

**Family trees.** The villager screen has a **Family Tree** tab: ancestors up to great-grandparents, partner, siblings and half-siblings, and descendants, each with their lifespan and a link. The village screen has a **Families** tab listing each family, how many generations it spans, and who's alive. Life History shows "Before we knew them", the Chronicle shows "Earlier history", and Population charts the population over the years.

## Controls & commands

| Input | What it does |
|---|---|
| **I** key (rebindable) | Looking at a villager: open their screen. Otherwise: open the screen of the village you're in. |
| **Sneak + right-click** a villager | Talk (empty hand), hand over what they asked for, or give a gift. |
| `/villagers inspect [villager]` | Open a villager's screen (the one you're looking at, or a target selector). |
| `/villagers village [id]` | Open a village's screen (the one you're in, or by id). |
| `/villagers list` | List recorded villages. |
| `/villagers date` | Today's date and season. |
| `/villagers state generate\|export\|load\|list` | (op) Pre-seed history; see above. |
| `/villagers debug scan` | (op) Update all loaded villagers now. |
| `/villagers debug advance <days>` | (op) Move the calendar forward. Disabled while Serene Seasons controls the date. |
| `/villagers debug events [count]` | (op) Show the most recent world events. |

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

## Data packs

Cultures live in `data/<namespace>/villagers/cultures/*.json`. A data pack can add new cultures or override the built-in ones (`villagers:plains`, `desert`, `savanna`, `taiga`, `snow`, `jungle`, `swamp`). Each culture lists the villager types it applies to, given and family names, and settlement name parts. Modded villager types with no matching culture use `villagers:plains`. A culture can make traits more or less common with `"trait_bias": { "green_thumb": 1.5 }`.

Professions map to skills in `data/<namespace>/villagers/professions/*.json` (`{ "minecraft:farmer": "farming" }`). Modded professions without a mapping use `crafting`. The block tag `villagers:comfort` lists the blocks that make a home comfortable.

Specialisations live in `data/<namespace>/villagers/specialisations/*.json`, e.g. `{ "minecraft:farmer": ["Orchardist", { "name": "Herbalist", "traits": ["green_thumb"] }] }`. Listed traits make that specialisation likelier.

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
├── village/        villages, detection, naming
├── net/            screen data (built on the server) and networking
├── command/        /villagers
└── mixin/          births, breeding, prices, trades
src/client/java/akru/villagers/client   keybind, tabbed screen
src/test/java                            unit tests + headless simulation harness
src/gametest/java                        in-game tests (Fabric GameTest)
```
