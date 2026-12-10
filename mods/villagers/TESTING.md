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
9. In-game tests start on a fresh server whose clock is near tick 0, so don't fake elapsed time
   with something like `world.getTime() - N`. Use values the code accepts (see `neighboursGetToKnowEachOther`).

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

Not yet covered: the Serene Seasons bridge (needs Serene Seasons in the test environment) and the
client screens (manual check: press **I** in game).
