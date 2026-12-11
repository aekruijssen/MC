# Testing — Villagers

Every feature ships with tests. Write them **first** where practical (test-driven): describe the
behaviour in a test, watch it fail, then implement until it passes.

## Two kinds of tests

| Kind | Where | Run with | Use for |
|---|---|---|---|
| **Unit tests** (JUnit 5) | `src/test/java` | `./gradlew test` (seconds) | Logic: calendar, life stages, naming, needs maths, economy, diplomacy rules, save/load (NBT round trips), view building. |
| **In-game tests** (Fabric GameTest) | `src/gametest/java` | `./gradlew runGametest` (~10 s, headless server) | Behaviour in a real world: spawning, births, deaths, conversion, village detection, AI decisions, structure placement. |

`./gradlew check` runs both. **A phase branch is only merged when `./gradlew check` passes.**
CI (`.github/workflows/villagers.yml`) runs the same on every push and pull request.

## Rules of thumb

1. **Keep logic out of Minecraft classes where you can.** Put decisions in small pure classes
   (like `CalendarState`, `LifeStage`, `NameplateLogic`, `InitialAge`) and unit-test them. The
   Minecraft-facing code then just applies the decision.
2. **Every saved field gets a round-trip test** (write NBT, read it back, compare). Save bugs lose
   players' worlds' history.
3. **Every event or behaviour a player can see gets an in-game test** (it spawned, it was recorded,
   it shows on the nameplate…).
4. **Data files are tested too**: built-in cultures etc. are loaded and checked in unit tests.
5. **Balance goes through the simulation harness** (`SimulationHarnessTest`): run many in-game years
   headlessly and assert the world stays plausible (villages don't all die out, etc.).
6. **Bugs get a test first**: reproduce it in a failing test, then fix.
7. In-game tests share one test world and run in parallel, so don't assert on global counts
   (e.g. "there is exactly one village"); assert on the things your test created.
8. **Check Yarn names against the bytecode when a mixin targets vanilla.** Names can mislead: in
   1.20.1 `VillagerEntity.canBreed()` means "has too little food"; the real breeding check is
   `isReadyToBreed()`. An in-game test caught this in Phase 1.
9. In-game tests start on a fresh server whose clock is near tick 0, so `world.getTime() - N` can be
   negative. Code must accept that: `lastSimTick == -1` alone means "never simulated".
10. Random outcomes in the simulation are seeded by world tick, so retrying in the same tick gives the
    same result. For chance-based behaviour, retry across ticks with `ctx.addFinalTask` (Yarn's name
    for "succeed when").

## Current coverage

### Phase 0

Unit (46): calendar dates/seasons/time sync/Serene Seasons alignment, life stages, starting ages,
nameplate rules, profile/village/event/world-data save round trips, village lookup by position and
bell, cultures data files, seeded randomness, name generation, view building, 7-year simulation run.

In-game (6): new villager gets a profile and nameplate; births record parents and family name;
deaths are recorded; name tags become nicknames; a bell creates a village with members; zombie
conversion and curing keep the same identity.

### Phase 1

Unit (+57, 103 total): personality inheritance and traits (opposites never together, culture bias,
inheritance), needs moving toward targets, mood thresholds and the desperation penalty, skills
(diminishing returns, decay floor, mentors, ranks), profession → skill data, relationships (decay,
grudges, family floors, trimming), memories (fading, merging, grief, mood effect), life goals,
decisions (every option has reasons, hysteresis, brave vs. coward), price adjustment limits,
growth and breeding rules, mind save round trips (including Phase 0 saves without a mind).

In-game (+9, 15 total): every villager gets a mind and explains its decisions; Children stay
small until they're Teenagers; Elders die of old age; only Young adults and Adults who aren't
miserable can breed; hungry villagers eat from their inventory; neighbours get to know each
other; family members grieve; attacks by players are remembered; mood changes trade prices.

### Phase 1, part 2 (goals in action)

Unit (+33, 136 total): goal focus (unfinished goals first, grievances before anything else unless
forgiving), goal actions, bonus progress, justice against players and monsters, requests for every
goal (apologies only from the wrongdoer), delivering and expiry, goals/knowledge/request save round
trips, knowledge limits, telling only what the listener doesn't know, techniques, rumours changing
minds (grudge-holders more, the forgiving less), working together, hardship, quarrels, courtship and
partners, gifts, specialisations (parsing, trait bias, every vanilla profession covered),
stage-progress work rules, the "work toward a goal" decision.

In-game (+8, 23 total): villagers act on their goals and walk to their target; players fulfil requests
(item taken, emeralds paid, gratitude, good news spreads); gifts (less for repeats, refused items,
normal trading without sneaking); killing a villager makes family seek justice, witnesses spread it,
and an apology is accepted only from the killer; monsters slain nearby count toward justice;
sweethearts become partners; rumours spread second-hand and sour opinions; journeymen specialise and
learn techniques.

### Pre-seeded state (`/villagers state`)

Unit: generated histories checked over 100 seeds (every parent born before their child and of
breeding age, no child after a parent's death, partners never close kin, deaths before today, every
living villager kept and still alive), depth in generations, determinism, bounded size, empty villages,
JSON round trips, hand-written files; family trees (ancestors, descendants, siblings and half-siblings,
partners, families, generations, kinship names); the bundled example states stay valid (unique keys,
known parents, partners and relations, dates that parse).

In-game (+3, 26 total): generating gives villages families and a past (and refuses to overwrite one
unless told to replace it, without doubling up); exporting then loading restores the state; hand-written
states bind to real villagers.

### Village societies

Unit: generated societies checked over 70 seeds across all seven cultures (and 3,000 when tuning):
- every person referred to exists;
- leaders, founders, lawgivers and councillors were alive and grown at the time;
- terms follow one another and end by the holder's death;
- members, keepers and heads of faith are alive now;
- faith shares add up and every villager's faith exists;
- holidays have valid dates that fit the season;
- events are in order, in the past, and start with the founding;
- a society saves and loads unchanged.

Also covered:
- deadly raids lead to a militia and a day of remembrance;
- long histories are rich;
- the same seed gives the same society;
- cultures shape their villages.

Succession rules:
- eldest child, then grandchildren, then a sibling's line, then a new line;
- councils choose an elder, theocracies their clergy, guild councils a guildmaster, strongmen the boldest;
- popular mayors are usually re-elected.

Holidays: the next date, festivals running into the new year, and short seasons. Hand-written society files are read leniently. A death vacates every role; roles are listed; person keys are remapped. Every bundled culture has a complete society section, and the example states' societies refer only to real people, places and groups.

Live societies (`VillageStatsTest`, `SocietyGeneratorTest`): an average can hide a miserable few (the spread shows them); a militia and an iron golem make a village safer and violent deaths less so; feuds weaken cohesion; stats stay in 0–100; legitimacy follows the village's mood; a society recorded for a village seen for the first time has no invented founding, nothing dated in the future, a leader and a faith for everyone.

In-game (`VillagersSocietyGameTests`, +4, 32 total):
- a new village gets a recorded society with a leader from among its people and a faith for everyone, and `generate` then replaces it without needing `replace`;
- elections are held when their date comes round, and the next is scheduled;
- holidays are celebrated on the day: the chronicle notes it, villagers remember it, and celebrating raises belonging;
- three villagers in a trade form a guild, which breaks up when they leave the trade; a monster's kill is recorded as a raid and the next day a militia forms without the dead.

In-game (+2, 28 total):
- generated villages have a society whose people all exist, and that is saved with the world;
- the village screen shows its tabs;
- when a leader dies, the office passes on and the chronicle records it;
- export then load restores a society exactly;
- hand-written societies bind their keys to real villagers.

Not yet covered: the Serene Seasons bridge (needs Serene Seasons in the test environment) and the
client screens (manual check: press **I** in game).
