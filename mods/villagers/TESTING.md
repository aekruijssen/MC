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
   (e.g. "there is exactly one village"); assert on the things your test created. Each
   `runGametest` starts from a fresh world, but batches run one after another **on the same
   plots**, so a village an earlier batch recorded may still be where your test runs. A test that
   needs its plot to itself clears leftover villages first (`WorldData.removeVillage`), and tests
   that place villages away from their plot put them far off (the world tests use 6000 blocks
   north) so they never land on another test's plot.
8. **Check Yarn names against the bytecode when a mixin targets vanilla.** Names can mislead: in
   1.20.1 `VillagerEntity.canBreed()` means "has too little food"; the real breeding check is
   `isReadyToBreed()`. An in-game test caught this in Phase 1.
9. In-game tests start on a fresh server whose clock is near tick 0, so `world.getTime() - N` can be
   negative. Code must accept that: `lastSimTick == -1` alone means "never simulated".
10. Random outcomes in the simulation are seeded by world tick, so retrying in the same tick gives the
    same result. For chance-based behaviour, retry across ticks with `ctx.addInstantFinalTask`
    (Yarn's name for "succeed when"). Despite the names, `ctx.addFinalTask` insists on passing on
    the very first tick and fails with "Succeeded in invalid tick" if it passes later.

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

### Phase 2: the village as a working place

Unit:
- `EnvironmentProfileTest`: climates come from temperature and rain; plains by a river are fertile, flood-prone farmland with coal; deserts are dry and bare; snowy coasts fish, freeze and storm; hills are rugged and stony; yields never go negative and follow the seasons; no samples gives defaults.
- `EconomyDayTest`: farmers feed a village; with no food and no trade people go hungry and food gets dear; traders sell food if there's money; surplus is sold only when trade is open; plenty is cheap and scarcity dear; smiths need ore; cold winters burn wood; feasts eat into the stores and granaries slow spoilage. **The Phase 2 exit check**: villages with the same people on plains, desert and snowy coast grow measurably different economies over three years (grain, fish, firewood, prices, wealth, food). A randomised run of 400 days with any mix of jobs, lands and policies never gives negative, infinite or out-of-range stocks, prices or treasury, and survives a save and load.
- `GoodsAndPricesTest`: items count as goods (modded items with familiar names too); every profession has a trade; scarce goods cost more and the village pays more for what it lacks.
- `HeraldryAndMigrationTest`: arms are reproducible, show what the village values, never hide a layer against the field, and add waves by water; style comes from the village or culture; thriving villages draw newcomers but only with free beds; unhappiness drives people away unless family, friends or office hold them, and never children alone.
- `BuildingPlansTest`: plans stay in their footprint; houses have a front door and the right furniture; turning a plan keeps it in its turned footprint with the front facing the right way; sites are free, flat and face the centre; none on steep or crowded land.
- `VillageStatsTest`: prosperity reflects the stores when there are some.
- `PolicyReviewTest`: lean stores mean keeping more and buying food; attacks raise defence, more under a bold leader; a full village builds and a restless one feasts; policies move at most ten a season and stay in range; steady times change little.
- `ProjectTest`: villages build what they need (a watchtower after an attack, a house when beds are full but not while hungry or against the leaders' will, stalls for a trading village, nothing when content); projects gather materials (never more than half the stores at once) then work, finishing in a sensible time; no work without materials, and abandoning refunds; more hands and will build faster.
- `BuildingPlansTest` also: a house bed's halves touch, the watchtower ladder reaches the lookout without gaps, and stalls have a full awning.

In-game (`VillagersVillageGameTests`, +10, 42 total), and the state round trip now also restores stores and arms:
- a new house has a whole bed; a watchtower has a ladder up and counts as the village's watchtower;
- a leader facing an empty larder raises the stores levy, and the chronicle says why;
- the stores feed a village: new villages get stores and arms, farmers work, a day counts once, villagers get meals and eat from the stores but no more than their share;
- trades with players fill the stores and treasury, and prices follow supply both ways;
- a notice board goes up on free land with six waxed notices, is found by its blocks, is noted in the chronicle and shows notices, market, laws and ledger;
- a storehouse goes up with barrels, counts as the granary and is never built over itself;
- a newcomer arrives in the flesh and remembers coming; a leader who moves away is gone from the world, their office passes on and the chronicle notes it;
- the land can be surveyed and the arms carried on a real banner;
- a friend wins someone over to a faction, but only with a friend inside and not every day.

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

### Phase 3, part 1: the world

Unit (`world` package):
- `TravelCostTest`: flat land costs its length; mountains cost several times more and are named as the route; travelling along a river is cheap but crossing one isn't; the open sea cuts off land routes, but villages on the coast go by boat; a narrow strait can be crossed; forests and swamps are slower, steep ground costs more; terrain is classified from biome tags and height (high ground is mountain whatever the biome).
- `RegionsTest`: mountains and the sea divide regions; regions are named for their biggest village and their land ("the Brookhollow Valley", "the Kestrel Coast"); they keep their id and name as villages join; two regions never share a name.
- `NewsTest`: news travels along known ways a day's journey at a time, is dated where it happened and where it was heard, never goes back to where it started, fades after three hops, and doesn't cross ways nobody knows.
- `DiplomacyAndTradeTest`: alike villages think better of each other; memories colour opinion and fade (but are kept); friendly neighbours with goods to swap make a trade agreement; hostile neighbours with a hot-tempered leader grow tense; goods flow from plenty to need with money flowing back (none made or lost, and nothing without money); word spreads through neighbours and travellers (only once); trading partners' cultures grow alike and strangers' drift apart; the world saves and loads, unknown values fall back, and a lost village is forgotten.
- `WorldHarnessTest` (**the Phase 3 exit check**, part 1): a hundred years of a made-up world (a river valley of farmers, a desert of smiths beyond a mountain ridge, an island of raiders across the sea) with each village's real daily economy. Three regions form along the mountains and the sea; trade runs along the river; villages find each other over time (explorers cross the mountains, a sailor reaches the island); the valley and the desert, which share an ancestor culture, drift apart; friends ally and the raiders feud; news gets around; and every number stays in range. Takes about a second.

### Phase 3, part 2: conflict, caravans, state files

Unit:
- `ConflictTest`: peaceful villages never fight (and a war stops when the setting changes); bitter neighbours raid but skirmishes never become war; at conquest, raiding turns to war and wars end, with nobody killed; no fighting during a truce; a pact of peace holds back an honourable village better than a faithless one; the stronger side usually wins and plunder only moves goods and emeralds; total war kills; allies strengthen a side and resent the attacker; vassals pay tribute and rebel when strong; the setting is read from config text; wars save and load.
- `DockTest`: the dock's plan (a deck everywhere, piles only over the water, a light at the far end, barrels on the shore); finding shore for it on any side of the village, with its shore end facing the village; no dock without water, above a cliff or too far away; when coastal villages decide to build one, and what it costs.
- `HarbourTest`: each dock makes a voyage cheaper; building one cheapens a village's sea routes once; it opens the sea to a village that had no boats; harbours are surveyed as such and saved.
- `VillageEditsTest`: the ops' edit commands set, raise and lower stores (never below nothing) and the treasury; set food in days keeping its mix; set policies and values within range; start, finish and cancel projects (cancelling refunds); set opinion, trust, status and treaties (no war by status, no treaties while raiding); end truces; tell villages the way; read names in any case.
- `VillagerEditsTest`: a villager's needs, skills and personality are set within range; names take a given and optional family name; `show` lists them.
- `DebugActionsTest`: every debug-screen action has a parameter for each slot in its command and no others, only runs /villagers commands, has sensible numbers and choices, and fills its command from the chosen values (or defaults); war isn't offered as a status.
- `LongStringsTest`: long JSON (a big world map, an old society) survives saving through real NBT; short strings stay plain so older saves read as before. Minecraft quietly saves an empty string in place of one over 65535 bytes.
- `WorldSectionTest`: relations, wars, vassals, truces, memories, region names and the world chronicle go through a state file into a world where the villages have other ids; unknown villages and odd values are skipped safely.
- `WorldHarnessTest` now also checks for at least one conflict (raids, a war, and the war ending), with the allied valley never fighting itself. `./gradlew test -PharnessSeed=N` runs it with another seed; seeds 1–8 all pass.

In-game, debug screen (+1, 60 total):
- `VillagersVillageGameTests`: every debug-screen action, with its defaults and with each choice of each dropdown (over 100 commands), parses in full through the real command dispatcher; running through the panel returns the output with errors marked and changes a village's treasury and a villager's need; only /villagers commands run; a player who isn't an op is refused but can still be sent the catalog of actions and villages.

In-game, edit commands (+1, 59 total):
- `VillagersVillageGameTests`: `/villagers edit <id> ...` run through the real command dispatcher changes stores, treasury, policy, value, project, relation, status and name, and refuses a village's relation with itself and unknown ids.

In-game, docks (+2, 58 total):
- `VillagersVillageGameTests`: a dock goes out over a pond from the bank facing the village, level with the bank, with a pile at its far corner driven down through the water, water under its deck and land under its shore end; the village counts it as its jetty.
- `VillagersWorldGameTests`: the `harbour` state, loaded beside a pond with its people, finishes Saltmere's dock on the bank with its far end over the water, the map marks the harbour, and Saltmere trades with Gullwick.

In-game (`VillagersWorldGameTests`, +7, 54 total):
- a raiding party (three pillagers and a beast) turns up at the edge of the village, named for where it comes from;
- a caravan walks in with two pack llamas on leads;
- total war kills only villagers who are away (those nearby fight in the flesh), and the dead leave the village;
- the export carries the world section;
- generating history invents the world's past, not twice without `replace`, and leaves today's world day alone;
- a villager who died while their land was unloaded is removed when it loads;
- the conflict setting is read.

In-game (`VillagersWorldGameTests`, part 1, +5, 47 total):
- villages go on the map with ways between them, near neighbours know each other at once, and the Relations tab and world screen show them;
- the land is read from the world generator without loading chunks;
- a village's fire is news (a dull law isn't), and its neighbour hears it;
- a player who walks from one village to another within ten days carries word between them, but not after a longer journey;
- the world map is saved with the world.

### Phase 4, part 1: standing and requests

Unit:
- `ReputationTest`: deeds add up and fade with a half-life; repeated everyday deeds are capped; scores stay within ±100 and map to tiers (only the hated can't trade); people's feelings count more the more of them know you; notable deeds travel at half weight per village over known, passable ways and no further than two villages, and arrive as heard deeds.
- `QuestBoardTest`: a village short of grain asks for it, a well-stocked content one asks nothing; a building project's missing materials are asked for; hunts after attacks; a letter of peace to the tense neighbour, not the one at war; never more than four open or more than half the treasury promised; a poor village still asks but can't pay; deliveries are paid as they come and shared between helpers; requests come down when done, stale or no longer needed; held items find their request.
- `VillageTest.standingAndRequestsSurviveSaving`.

In-game (`VillagersPlayerGameTests`, +5, 65 total):
- a hungry village posts a request for grain; a player hands in wheat by sneak + right-click, only what was wanted is taken, it goes into the stores, is paid from the treasury, raises their standing and names them in the chronicle;
- killing two villagers makes a player hated, and villagers then refuse to trade;
- a tense village asks for a letter of peace; an empty-handed chat hands it over; the sending village won't take it back, the other village does, its opinion rises, the carrier is paid and both villages think well of them;
- word of a killing reaches a neighbour along a known way in a few days, at half weight;
- killing monsters in a village counts towards its hunt, which pays when done; kills far from any village don't count.
- Found by these tests: a letter's payment lands in the hand the letter was in (that's fine, but the test assumed an empty hand), and `getSlotWithStack` doesn't find items with NBT.

### Phase 4, part 2: citizenship, elections and office

Unit:
- `CitizenshipTest`: open villages ask fewer days of newcomers, elders more, the Warden fewer, and chiefs and theocracies ask for friends; who may become a citizen (standing, days lived, one village at a time, not from an enemy in wartime); belonging adds at home, and war, raiding, embargo and alliance between your home and another village colour how it sees you; players' refs are never taken for villagers'.
- `BallotTest`: every villager votes once and the respected usually win; candidates vote for themselves; voters' feelings tip them; citizens' votes count (others' don't) and can decide a close race; an unpopular government hurts the incumbent and a popular one helps; a well-liked citizen can win; nobody standing, nobody wins; candidates are found by id or name.
- `OfficeTest`: a policy moves at most 25 a season, each policy once a season, within 0–100; a higher levy costs legitimacy and a lower one gains less, festival spending pleases; one law a season.
- `VillageTest.citizensBallotsAndOfficeSurviveSaving`. The existing society tests pass with elections now counted vote by vote.

In-game (`VillagersPlayerGameTests`, +2, 67 total):
- through the real commands: a village turned to an elected mayor; days lived count once a day; a player who's lived there long enough and is welcome becomes a citizen; once a friend they stand, are on the ballot with villagers, vote, and win when the village loves them; the count is in the chronicle and the village's history; as mayor they raise the levy one step (legitimacy falls), can't change it again that season, and make a law; the village's own day leaves them in office; giving up citizenship gives up office;
- a citizen of a village at war is distrusted by the enemy and can't change sides, but is one of their own at home.

Manual check: load `millbrook` with `spawn`, `/villagers edit <id> citizen <you> add`, `/villagers edit <id> standing <you> 60`, `/villagers citizenship stand`, `/villagers edit <id> election open`, `/villagers vote <you>`, `/villagers edit <id> election hold`; then the village screen's Standing tab and `/villagers office`.

### Phase 4, part 3: disasters

Unit:
- `DisastersTest`: the land decides what can happen (no flood without a river or coast, fire and sickness anywhere, no harsh winter in summer, dry woods burn twice as often); crowding and hunger breed sickness, and a rate of 0 turns them off; a river village floods about as often as designed over 200 years; at most one of each kind and two in all, with lengths and severities in range; what a fire, a flood and a drought take at once; how droughts, floods, harsh winters, storms and sickness weigh on the days, compounding; friends send what they can spare of the right goods (more the fonder they are, keeping enough for themselves), others nothing.
- `EconomyDayTest.hardTimesCutWhatTheLandGivesAndWhoCanWork`: a drought means less grain, sickness fewer at work and more herbs wanted, a harsh winter more wood burned.
- `QuestBoardTest.afterADisasterTheVillageAsksForReliefAndPaysMore`: relief for the good that helps most, paid more and earning more standing, one at a time.
- `VillageTest.disastersSurviveSaving`.

In-game (`VillagersPlayerGameTests`, +1, 68 total):
- a fire struck through the command burns wood, a friendly neighbour sends wood and is remembered for it, the chronicle and the village's history record it, people are shaken, and it's over the same day; a drought lasts, cuts the land's yield and brings a relief request; the village's own day rolls for disasters; ops can end them.

Manual check: stand in a village and `/villagers edit here disaster strike fire 100` (smoke and flames over a house), `storm` (lightning), `rockfall`, `harsh_winter` (snow); then the overview's Troubles line and the Requests tab.

### Phase 4, part 4: crime and justice, laws that matter

Unit:
- `JusticeTest`: laws are known by name with or without "the", repealed ones do nothing, and every culture has laws that do something; a first tree, and a guest's first small offence under guest right, are let off (not the village's own, never attacks); elders fine less than a Warden, guilds hard on theft, repeat offenders more, fines capped, priests set penance; a killing makes an outlaw unless there's a blood price (which a Warden ignores); watchful villages catch more; who does wrong (the miserable, hungry, greedy, scheming, volatile; rarely the honest; less where watched; a few cases a year in a village of twenty); each government punishes its own way, with exile for the incorrigible; the book keeps accounts (fines fall due, unpaid makes an outlaw, paying all lifts it, warnings count next time, cases capped).
- `DisastersTest.lawsHelp`: the lantern law means fewer fires, healers ease sickness.
- `VillageTest.justiceSurvivesSaving`.

In-game (`VillagersPlayerGameTests`, +2, 70 total):
- breaking a bed in a generated village in sight of its people is fined once a day; handing emeralds to a villager pays it into the treasury; a killing makes an outlaw, proclaimed in the chronicle, whom villagers won't deal with and whose iron golem goes for them; paying the price in full pardons them;
- felling a tree is no offence without a forest law, and a warning with one.
- Found by these tests: the emerald hand-in was never wired in (an edit that didn't match its indentation).

Manual check: in a generated village with someone watching, break a bed (fine, Standing tab shows it), `/villagers justice`, hand emeralds to a villager; `/villagers edit here justice <you> charge murder` and watch the golem; `/villagers edit here justice <you> pardon`.

### Phase 4, part 5: places, routines, roads and traffic

Unit:
- `PlacesTest`: every establishment but a burial ground has a building, and every building founds a place that lives in it; establishments without a building come in order (well and tavern first), closed ones never, a dock only on the shore, and an old building counts for the first of its kind; new places are named for the village; signs wrap names into four lines of fifteen letters; each establishment's building has its workstations and its name over the door (on solid wall, outside); the way in from the door is left clear; establishment projects cost something.
- `DutiesTest`: children at school in the morning only, and only if there's a school; keepers keep their places in working hours, the innkeeper until late, and keeping comes first; the leader's morning office hours; the militia on watch by day (with days off) and all at dusk, never at night; builders on the road, traders at the afternoon market, the sociable at the tavern; wares by profession; a villager's roll is fixed for the day.
- `RoadsTest`: paths can be walked side to side (no corner-cutting) and keep to the straight line; door paths run to the centre once and stop short of it, the rest dropped when they meet a road, none for buildings out in the fields; trails have a signpost beside the start pointing the way, a lamp every sixteen blocks, run out to their reach (or halfway to a near neighbour), and none to a village next door; planning stops when there's too much to do, and remembers to plan later.
- `TrafficTest`: busier with trade, quieter in tension and embargo, none at war, never overboard; boats by sea, peddlers and caravans by land; boats steer for their mark, round an island by turning off, give up when boxed in, and turn gradually the short way round.

In-game (`VillagersVillageGameTests`, +5, 75 total):
- the tavern gets a house built for the village's own tavern (not a second one), with a smoker and barrels and its name on the sign;
- a workshop founds itself with its tools, which are job sites a villager can take;
- a builder at the door lays the path, clearing the grass, until it meets the old road; a lamp post and a signpost pointing to Saltmere;
- a boat sails down a channel and lands its trader on the bank;
- a farmer carries bread to the market stall and comes back with an emerald, and puts it away off duty; the teacher heads into the school they keep.

Manual check: in a generated village, `/villagers edit here roads plan` then watch the builders (or `/villagers edit here roads lay 50`); `/villagers village build tavern` and read the sign; `/villagers edit here traffic boat in <other id>` on the coast and `traffic caravan out <other id>`; watch the market stall in the afternoon and the school in the morning.

### Phase 4, part 6: village layout, squares and roads that follow the land

Unit:
- `LayoutTest`: neighbours fit the same both ways; a school isn't next to a tavern but is near the houses and the library; the town hall is central with the notice board beside it; the storehouse goes by the village's own farms; ten houses keep a lane between them, never block a door, and cluster rather than scatter; a house opens onto the street; the square goes as near the middle as it can with its fountain off the bell, and none where there's no open land; the same village grows the same way.
- `PathFinderTest`: a walkable way across open ground; round a wall through its gap; round a hill rather than over it; a lane stops at the road it meets; a river crossed the short way, a pond gone round; a cliff can't be climbed; a long trail winds even on flat land but comes the same way each time; a trail keeps to a valley; a 900-block trail over rolling hills is found quickly.
- `RoadsTest`: lanes are planned once and only meet a road after leaving the door; main streets are two wide with lamps beside them; trails are for the road crews and start with a signpost beside them pointing the way; old straight-line plans are dropped for new ones, keeping the count laid.
- `BuildingPlansTest`: every square is paved edge to edge with benches, lamps and a way in on each side (a fountain, a tree, flower beds); houses have eaves, a plinth, porch lamps and a chimney that tops the roof (not the library).

In-game (`VillagersVillageGameTests`, +3, 78 total):
- builders lay a lane from the door round a well to the old road, never through the well;
- the square is paved round the bell, with benches, lamps and something in the middle;
- a new house walls no one in (a field of pigs is moved out of the way), and has its chimney and lanterns;
- a road crew lays a trail two wide with its signpost.

### Phase 4, part 7: villages that never run out of room

Unit (`LayoutTest`, +2):
- a village whose land is full out to 50 blocks grows out past it rather than giving up, and the next house goes beside the first in the new quarter;
- a wooded hillside is terraced (the floor cut in halfway up the slope), but an open level field nearby is preferred.

In-game (`VillagersVillageGameTests`, +1, 79 total):
- a house goes up in woods on a bank: the trees on the site are felled whole, leaves and all.
- Found by these tests: the step outside every door was skipped (the building's margin counted as inside it), and the site search missed the centre column.

Manual check: `/villagers village build plaza` in a village and look at the square; `/villagers village build house` a few times and see the houses cluster facing the streets; `/villagers edit here roads plan`, wait a second or two, then `/villagers edit here roads` shows the trail steps and `roads lay 400` lays them (only where loaded); follow the signpost out of the village.

### Test states and debug commands

- `ExampleStatesTest` also checks every bundled state: its world section refers to its own villages, wars and overlords are one of the pair, and the test states give every village a place, at least 200 blocks from the others.
- `SpeechTest`: items get the right article, and villagers talk about themselves in the first person ("I live in Kora Acacias").
- In-game (+2, 56 total): loading `border-war` makes both villages where it says, with a bell, at war with their history, and loading it again doesn't make more; ops can force a raid (the village counts it as an attack), a caravan, a war and a peace.
- Found by these tests: raiders and caravans could be put in land that's loaded but where mobs don't move (they'd stand frozen), and villages placed by a state in unloaded land got their centre at the bottom of the world.

Manual checks with the test states (load each with `spawn` in open land, conflict at `conquest` or `total`):
- `border-war`: `/villagers debug advance 14` fights battles; `/villagers world` shows the war; `/villagers debug raid <Grimhold>` in Ashmoor brings pillagers.
- `raiders`: raids at the weekly check while you stand in Fernby.
- `trade-league`: caravans walk in after a few days in any of the three.
- `vassal`: tribute each season (Underby's chronicle); in time a rebellion.
- `harbour`: load it beside water with `spawn`; Saltmere's dock is finished within a day or two (`/villagers debug advance 2`), a pier on piles out over the water, and its route to Gullwick (World screen, Routes) gets cheaper if it goes by sea. Without water nearby, the dock is given up after three tries.

Not yet covered: the Serene Seasons bridge (needs Serene Seasons in the test environment), the
client screens (manual check: press **I** in game, right-click a notice board, `/villagers world`), and building in a
real generated village (manual check: visit a village for a few days, or `/villagers village build`).

### Phase 4, part 8: villagers speak their minds

Unit (`ChatterTest`, 7):
- a hungry villager mostly talks about food, a fed one never complains of it;
- they talk about what happened to them (a raid, a death in the family, by name);
- views on other villages: news of a new one and which way it lies; what they made of a leader they saw for themselves; envy of a port; hearsay about other faiths is vague;
- children don't talk politics; a grown-up who can't stand the mayor says so;
- a listener agrees, disagrees calmly, rows if hot-tempered, or makes small talk;
- greetings are said and done the village's way (gesture and words parsed from the culture);
- they say where they're off to (the tavern, bed, market), but not for pottering about.

In-game (`VillagersVillageGameTests`, +1, 80 total):
- one villager says something in a bubble over their head, the other answers, they're better acquainted for it, and the bubbles go once said, leaving nothing behind.

### Phase 4, part 9: quarrels, making up and festivals in the world

Unit:
- `DutiesTest`: on a festival day everyone (children too) gathers in the square from midday, but the tavern keeper keeps the tavern and some of the watch keep watch; the morning's work comes first; not on ordinary days.
- `SocialTest`: the forgiving make up more readily than most, grudge-holders hardly ever, never the same day, and time heals; making up warms a rivalry without making them friends at once.

In-game (`VillagersVillageGameTests`, +1, 81 total):
- on a festival, villagers are sent to stand in a ring round the middle of the square, each in their own place.

### Phase 4, part 10: work you can see

Unit:
- `StoreDisplayTest`: the stores are set out item for unit (grain as wheat and bread, tools one to a slot); when the barrels are full every good still gets a slot; what's taken or left is noticed; everything set out counts back as the same good.
- `KitchenTest`: the cook makes what the pantry allows and varies the menu, bowls are simply to hand, five beetroot don't make a soup; supper is served from what's cooked (or a drink), never raw beetroot; the cook fetches only what the village can spare, and nothing while the pantry's full.
- `DutiesTest`: producers take their harvest to the stores after the day's work; someone fetches water first thing; children go to school, not the well; the harvest waits on a festival day.

In-game (`VillagersVillageGameTests`, +3, 84 total):
- the stores are in the storehouse's barrels, and when a player takes the wheat the stores notice and are the poorer;
- a farmer carries the harvest to the storehouse, out of their own pockets, keeping back seed potatoes, and a delivery isn't counted twice;
- the tavern keeper fetches from the stores, carries it back, cooks, and a guest is served supper from the pantry;
- (extended) the teacher stands at the front by the lectern, and a child sits at a desk and gets up after lessons, leaving no seat behind.

### Phase 4, part 11: farms

Unit:
- `FarmsTest`: a village builds the farm it's short of (wheat for bread, cane for the library's paper but only with a library, a cow farm for meat, bees for the tavern's honey, a fish pond only by water); farms in proportion to the village, and a different crop from the field it has; each farm's trade, where honey, milk and cane go, every farm out with the farms and yielding something; farms fenced with one gate, farmland in reach of water, cane right by it, the pond two deep, three hives.
- `DeliveryRoundsTest`: the stores first, then the tavern's honey and milk; with no tavern the honey goes to the stores; the library takes its cane.
- `BuildingPlansTest`: (adjusted) only the fish pond is dug below the ground.

In-game (`VillagersVillageGameTests`, +2, 86 total):
- a wheat field is tilled, sown, watered and fenced with a gate; the farmer goes to the ripe wheat, harvests it into their pockets with a hoe in hand, and sows it again;
- a cow farm is stocked with its herd (and not overstocked), and the butcher milks the cows.

### Phase 5, part 6: the built world

Unit:
- `WallsTest`: the wall rings everything built with room to spare, never further than it can hold; it goes all the way round once, stretch by stretch, with towers at the corners and along; towns and villages raided lately want a wall if they have the stone, martial ones sooner.
- `UpgradesTest`: the taller house has a loft with a second bed and a ladder up, and the plans take turns; doing a building up only adds to it (never over its sign); the least done-up building is next, halls before homes, only if the village can spare the money and the food.
- `ExampleStatesTest`: (covers) the new `realm` state.

In-game (+5, 102 total):
- `VillagersVillageGameTests`: a wall goes up round a village in a few days, lit towers and three-high stretches, with a gate where the road crosses each side, paid for from the stores; a village doing well does a house up with flowers in pots along the front.
- `VillagersPopulationGameTests`: villages are closer together and bigger (the built-in data pack is on).
- `VillagersStateGameTests`: a generated village found in new land is given its past once, quietly; a village players built isn't.
- `VillagersWorldGameTests`: the `realm` state makes four villages, Highwold's two vassals become a realm at the turn of the season, and Redmarsh stays outside it, hostile.
- (fixed) the boat test's channel is walled in, so nothing from the test plots around it can push the boat out.

Try it: make a new world and walk into a village: after a few seconds its screen shows its history. `/villagers state load realm spawn`, then let a season turn. Give a village stone and people (or raid it) and watch the wall go up.

### Phase 5, part 5: politics and drama

Unit:
- `IntrigueTest`: no one plots against a leader they trust; a plot that succeeds puts the boldest in the leader's place, out of the council with the old leader; a plot found out strengthens the leader, costs the plotter their seat and makes the families rivals; rivalries deepen, harden into feuds that flare, and a marriage ends them.
- `KingdomsTest`: at a succession, a bold member's leader may claim the crown and, being the stronger, split the realm; a claim that fails leaves the realm whole; most successions pass quietly.

In-game (`VillagersPopulationGameTests`, +1, 97 total):
- a marriage between two villages: the villager from the smaller village is partnered with one from the larger, leaves their village, moves in the record, and arrives in their new home; both villages' chronicles tell of it.

Try it: `/villagers state generate`, then let seasons pass and watch the chronicles and the world screen's news for plots, feuds, marriages and pretenders.

### Phase 5, part 4: realms and their screens

Unit:
- `KingdomsTest`: the capital's leader is crowned (by name, not "Mayor Ada Fenn") and succeeded by the next, with past reigns remembered and every member told; members pay the crown its taxes but the capital doesn't; the crown relieves a hungry member.

In-game (`VillagersWorldGameTests`, +1, 96 total):
- a realm's screen shows its ruler and members; the world screen lists it in its Realms tab, linked; a culture's screen lists its villages; there's no screen for a realm that isn't.

Try it: `/villagers world`, then the Realms, Cultures, Faiths and Guilds tabs; from a village's screen, follow the Realm, Culture, faith, guild and establishment links.

### Phase 5, part 3: together

Unit:
- `ChatterTest`: villagers pass on the news, names as they are; children tell home news but not world news; the news is the chronicle's latest lines without their dates; anyone would rather see their partner than a stranger, a parent goes to their child, but grown strangers leave children be.

In-game (`VillagersVillageGameTests`, +1, 95 total):
- two friends twelve blocks apart, with time on their hands: one sets off to see the other, both walk, they meet and know each other better for it.

Try it: stand in a village square on a quiet afternoon and watch people go to each other and talk for a few turns; at the tavern of an evening, listen for the village news.

### Phase 5, part 2: one person, one post

Unit:
- `PostsTest`: places kept, the leadership, a faith's headship and a group's lead each count against their holder (a council seat half), closed places don't; one who keeps six places hands them, one at a time, to those with none until no one's idle; places that go with another post (a temple with its faith's head) stay.
- `DutiesTest`: everyone with a place of their trade works at it in working hours (and not after); teenagers have lessons in the morning and learn a trade after (or have the afternoon off); children play after school; the old teach, sit out in the square and tell tales at the tavern; trades have their places (clerics the healer's, fishermen the port, nitwits none).

In-game (`VillagersVillageGameTests`, +1, 94 total):
- a cleric works at the healer's house without keeping it, walking inside; led off by vanilla's wanderings, they're set back on the way, and left be while on it.

Try it: in a village with a few buildings, watch a morning: the keepers at their places, clerics at the healer's, teenagers at school and then at a parent's work, children in the square after lessons, the old sitting out.

### Phase 5, part 1: villages that last

Unit:
- `HouseholdsTest`: a couple in good times has between two and three and a half children, enough to replace themselves; hunger, a crowded village and a full house each mean fewer; beds not yet counted don't hold births back; settlers come to small and empty villages (even ruins: one left empty a year is all but sure to be found) and never to big ones; parties of settlers are couples (perhaps with children) or friends.
- `InitialAgeTest`: (adjusted) villagers first seen lean young: 45% young adults, 42% adults, 13% elders.

In-game (`VillagersPopulationGameTests`, 93 total):
- settlers come to an empty village in the record, waiting for their villagers, and are given them when the land is loaded, each living in the village;
- a couple has a child, with their family name, a mind of their own and ties to both parents, who is born a baby when the land is loaded.
- (adjusted) `theStoresFeedTheVillage`: a day's four meals from the stores. The caravan and raider tests keep their land loaded and ticking, wherever their plots land.

Try it: find a village and leave; `/villagers debug advance 60` and come back to new babies and, in a village that's emptied, settlers.

### Phase 4, part 16: mending, and the healer's herbs

Unit:
- `DeliveryRoundsTest`: the healer takes herbs and wax (the stores, with no healer).

In-game (`VillagersRuinGameTests`, +1, 91 total):
- a house is whole when built; a gap knocked in its front is noticed, mended in a day (paid for in wood) while a player's own block in the gap is left alone; with no wood, nothing's mended.

### Phase 4, part 15: printing (Printing Press support)

Unit:
- `PressTest`: the news sheet has the paper's name and date, news from abroad, home lines without their dates, the realm and prices, or says it's a quiet week; it keeps to the first five items of news and the last six at home; the chronicle and the treaty record are paged books (signed agreements, lordship, memories); banknotes are named in the realm's coin.

In-game (`VillagersPlayerGameTests`, +1, 90 total):
- at the notice board, paper gets the village's news sheet with its home news (one sheet used), a book its chronicle, a book and quill its treaties, a stick nothing; emeralds get no notes outside a realm; in a realm they're changed for notes (into the treasury) and notes are paid out again; another village outside the realm won't take them, and a fallen realm's notes are worthless.
- (changed) `aFarmerTakesBreadToMarketAndATeacherGoesToSchool` brings the teacher in after the school is built, so building it can't move them off the plot.

### Phase 4, part 14: ruins

Unit:
- `RuinsTest`: nothing falls in a building left whole, roofs go before the ground floor, old ruins have less standing but never nothing; glass, doors, beds, lights, workstations and signs go, stone weathers mossy or cracked, paths to coarse dirt; a lost village's fate may name a real neighbour as its raiders or its heirs, never "null", and it lies 90 to 180 blocks off; the diary is paged to fit, losing nothing; graves say who lies there.

In-game (`VillagersRuinGameTests`, 89 total):
- an emptied village isn't given up at once, then is, is remembered by the world as a ruin, and falls into ruin when its land is loaded: no doors or beds, the roof falling in, a diary of its last days in a chest, and a grave for its dead; it's lived in again when people come back;
- a lost village's ruins are raised: a well, houses and (fallen to raiders) a watchtower, with no doors or beds left, a diary telling of its end, and graves.
(Both put the land back afterwards. `aNewHouseWallsNoOneIn` can fail now and then when its pig wanders back; it passes on a rerun.)

### Phase 4, part 13: kingdoms

Unit:
- `KingdomsTest`: a conqueror with two vassals proclaims a realm (one isn't enough), a vassal's vassal is in it too and doesn't found its own; warm, trusting allies swear fealty to the biggest of them, but not without trust or to a smaller village; members take up the capital's laws one a season and never twice; members are allies; a realm loses a village that breaks away and falls when none are left; realms are saved with the world.
- `ChatterTest`: the capital's people are proud of the realm, a vassal's people talk of their place under the capital.

### Phase 4, part 12: ports

Unit:
- `PortTest`: the port has a wharf the full width, a pier out to the end, a ship beside the pier with masts, sails, a hull down in the water and chests in its hold, and the berths are open water with no rail in the way; a port fits a shore that wiggles, faces the village, and isn't put on dry land or at a cliff; a village builds one only with a dock, enough people, sea routes and a taste for trade, and only one; boats bring the two goods their village has most of (no weapons), the hold has a limit, boats setting out take the most plentiful; the plan turns with the port.
- `BuildingPlansTest`: (adjusted) the port's ship sits below the deck.

In-game (`VillagersVillageGameTests`, +1, 87 total):
- a port goes up on a bay facing the village, with the ship's hull down by the water, a mast with a sail, chests in the hold and both boats tied up (and no more while they're there); a boat in from a fishing village unloads cod into the hold, and one setting out takes it away. (The test rims its bay and puts the ground back afterwards, so it doesn't flood the next plots.)

