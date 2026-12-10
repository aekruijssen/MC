# Villagers (Fabric 1.20.1)

Villagers become people, villages become communities, and the world becomes a web of villages with history.
See [PROJECT_PLAN.md](PROJECT_PLAN.md) for the full design and roadmap.

**Current state: Phase 0 (foundations).**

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

## Controls & commands

| Input | What it does |
|---|---|
| **I** key (rebindable) | Looking at a villager: open their screen. Otherwise: open the screen of the village you're in. |
| `/villagers inspect [villager]` | Open a villager's screen (the one you're looking at, or a target selector). |
| `/villagers village [id]` | Open a village's screen (the one you're in, or by id). |
| `/villagers list` | List recorded villages. |
| `/villagers date` | Today's date and season. |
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

## Data packs

Cultures live in `data/<namespace>/villagers/cultures/*.json`. A data pack can add new cultures or override the built-in ones (`villagers:plains`, `desert`, `savanna`, `taiga`, `snow`, `jungle`, `swamp`). Each culture lists the villager types it applies to, given and family names, and settlement name parts. Modded villager types with no matching culture use `villagers:plains`.

## Code layout

```
src/main/java/akru/villagers
├── core/           config, world save data, seeded randomness
│   ├── calendar/   seasons, YearSeasonDay dates, life stages (pure logic, unit-tested)
│   ├── season/     SeasonService + optional Serene Seasons bridge
│   └── event/      event bus, history recorder
├── content/        cultures (data pack loader), name generation
├── villager/       profiles, tracker (registration, births, deaths, conversion, nameplates)
├── village/        villages, detection, naming
├── net/            screen data (built on the server) and networking
├── command/        /villagers
└── mixin/          births
src/client/java/akru/villagers/client   keybind, tabbed screen
src/test/java                            unit tests + headless simulation harness
src/gametest/java                        in-game tests (Fabric GameTest)
```
