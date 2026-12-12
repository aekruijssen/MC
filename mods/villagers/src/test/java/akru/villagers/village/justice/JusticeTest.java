package akru.villagers.village.justice;

import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Laws;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JusticeTest {

	private static Laws laws(String... names) {
		List<Governance.Law> out = new ArrayList<>();
		for (String n : names) {
			Governance.Law l = new Governance.Law();
			l.name = n;
			out.add(l);
		}
		return Laws.of(out);
	}

	@Test
	void lawsAreKnownByName() {
		assertTrue(laws("The Lantern Law").has(Laws.Effect.FIRE_CARE));
		assertTrue(laws("Lantern Law").has(Laws.Effect.FIRE_CARE), "with or without 'the'");
		assertTrue(laws("The Night Watch").has(Laws.Effect.WATCH));
		assertTrue(laws("No Felling").has(Laws.Effect.FOREST) && laws("Forest Law").has(Laws.Effect.FOREST));
		assertTrue(laws("Healer's Due").has(Laws.Effect.HEALERS));
		assertFalse(laws("Fair Weights").has(Laws.Effect.WATCH), "most laws are custom only");
		Governance.Law repealed = new Governance.Law();
		repealed.name = "Blood Price";
		repealed.repealed = "3Sp1";
		assertFalse(Laws.of(List.of(repealed)).has(Laws.Effect.BLOOD_PRICE), "a repealed law does nothing");
	}

	@Test
	void everyCultureHasLawsThatDoSomething() throws Exception {
		int found = 0;
		try (var files = Files.list(Path.of("src/main/resources/data/villagers/villagers/cultures"))) {
			for (Path f : files.toList()) {
				var json = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
				if (!json.has("society") || !json.getAsJsonObject("society").has("laws")) {
					continue;
				}
				for (var l : json.getAsJsonObject("society").getAsJsonArray("laws")) {
					if (Laws.effect(l.getAsJsonObject().get("name").getAsString()) != null) {
						found++;
					}
				}
			}
		}
		assertTrue(found >= 7, "the cultures' laws include ones with effects: " + found);
	}

	@Test
	void aFirstSmallOffenceMayBeForgiven() {
		var felling = Justice.sentence(Justice.Offence.FELLING, 0, GovernmentType.ELDER_COUNCIL, laws("Forest Law"), false);
		assertTrue(felling.warning() && felling.fine() == 0, "a first tree is a warning");
		assertFalse(Justice.sentence(Justice.Offence.FELLING, 1, GovernmentType.ELDER_COUNCIL, laws("Forest Law"), false).warning(), "not the second");
		assertTrue(Justice.sentence(Justice.Offence.VANDALISM, 0, GovernmentType.ELECTED_MAYOR, laws("Guest Right"), false).warning(), "guest right");
		assertFalse(Justice.sentence(Justice.Offence.VANDALISM, 0, GovernmentType.ELECTED_MAYOR, laws("Guest Right"), true).warning(),
				"but not for the village's own");
		assertFalse(Justice.sentence(Justice.Offence.VANDALISM, 0, GovernmentType.ELECTED_MAYOR, Laws.NONE, false).warning());
		assertFalse(Justice.sentence(Justice.Offence.ASSAULT, 0, GovernmentType.ELECTED_MAYOR, laws("Guest Right"), false).warning(), "never for attacks");
	}

	@Test
	void governmentsAndRepeatsDecideTheFine() {
		int elders = Justice.sentence(Justice.Offence.THEFT, 0, GovernmentType.ELDER_COUNCIL, Laws.NONE, false).fine();
		int warden = Justice.sentence(Justice.Offence.THEFT, 0, GovernmentType.STRONGMAN, Laws.NONE, false).fine();
		int guilds = Justice.sentence(Justice.Offence.THEFT, 0, GovernmentType.GUILD_OLIGARCHY, Laws.NONE, false).fine();
		assertTrue(elders < warden, "elders are merciful, the Warden isn't");
		assertTrue(guilds > Justice.sentence(Justice.Offence.ASSAULT, 0, GovernmentType.GUILD_OLIGARCHY, Laws.NONE, false).fine() / 2.0,
				"guilds look after property");
		assertTrue(Justice.sentence(Justice.Offence.THEFT, 2, GovernmentType.ELDER_COUNCIL, Laws.NONE, false).fine() > elders, "repeat offenders pay more");
		assertTrue(Justice.sentence(Justice.Offence.MURDER, 9, GovernmentType.STRONGMAN, Laws.NONE, false).fine() <= Justice.MAX_FINE);
		assertTrue(Justice.sentence(Justice.Offence.THEFT, 0, GovernmentType.THEOCRACY, Laws.NONE, false).text().contains("penance"));
	}

	@Test
	void aKillingMakesAnOutlawUnlessThereIsABloodPrice() {
		var outlaw = Justice.sentence(Justice.Offence.MURDER, 0, GovernmentType.ELECTED_MAYOR, Laws.NONE, false);
		assertTrue(outlaw.outlaw() && outlaw.fine() > 0, "outlawed, with a price for pardon");
		var price = Justice.sentence(Justice.Offence.MURDER, 0, GovernmentType.ELECTED_MAYOR, laws("Blood Price"), false);
		assertFalse(price.outlaw());
		assertTrue(price.text().contains("blood price"));
		assertTrue(Justice.sentence(Justice.Offence.MURDER, 0, GovernmentType.STRONGMAN, laws("Blood Price"), false).outlaw(), "the Warden takes no blood price");
	}

	@Test
	void watchfulVillagesCatchMore() {
		double lax = Justice.watch(0, 0, 10, false, Laws.NONE);
		double watchful = Justice.watch(100, 3, 10, true, laws("The Night Watch"));
		assertTrue(watchful > lax + 0.5, lax + " vs " + watchful);
		assertTrue(watchful <= 0.9, "nobody catches everyone");
		Random r = new Random(1);
		int caughtLax = 0;
		int caughtWatchful = 0;
		for (int i = 0; i < 1000; i++) {
			caughtLax += Justice.caught(lax, r) ? 1 : 0;
			caughtWatchful += Justice.caught(watchful, r) ? 1 : 0;
		}
		assertTrue(caughtWatchful > caughtLax * 1.5, caughtLax + " vs " + caughtWatchful);
	}

	@Test
	void whoDoesWrong() {
		double content = Justice.villagerChance(60, false, false, false, false, 0, 0.3);
		assertTrue(Justice.villagerChance(10, false, false, false, false, 0, 0.3) > content, "the miserable");
		assertTrue(Justice.villagerChance(60, true, false, false, false, 0, 0.3) > content, "the hungry");
		assertTrue(Justice.villagerChance(60, false, true, true, false, 0, 0.3) > 3 * content, "the greedy schemer");
		assertTrue(Justice.villagerChance(60, false, false, false, true, 0, 0.3) < content / 4, "rarely the honest");
		assertTrue(Justice.villagerChance(60, false, false, false, false, -1, 0.3) > content, "the volatile");
		assertTrue(Justice.villagerChance(60, false, false, false, false, 0, 0.9) < content, "less where it's watched");
		// a village of 20 content grown-ups: a few cases a year
		double perYear = 20 * content * 120;
		assertTrue(perYear > 1 && perYear < 8, "cases a year: " + perYear);
		Random r = new Random(2);
		int brawls = 0;
		for (int i = 0; i < 500; i++) {
			brawls += Justice.villagerOffence(false, false, false, -1, r) == Justice.Offence.BRAWL ? 1 : 0;
		}
		assertTrue(brawls > 300, "the volatile brawl: " + brawls);
	}

	@Test
	void eachGovernmentPunishesInItsOwnWay() {
		assertEquals(Justice.Punishment.RESTITUTION, Justice.punish(GovernmentType.ELDER_COUNCIL, 0));
		assertEquals(Justice.Punishment.PENANCE, Justice.punish(GovernmentType.THEOCRACY, 0));
		assertEquals(Justice.Punishment.STOCKS, Justice.punish(GovernmentType.STRONGMAN, 0));
		assertEquals(Justice.Punishment.FINE, Justice.punish(GovernmentType.ELECTED_MAYOR, 0));
		assertEquals(Justice.Punishment.EXILE, Justice.punish(GovernmentType.HEREDITARY_CHIEF, 2), "chiefs exile repeat offenders");
		assertEquals(Justice.Punishment.FINE, Justice.punish(GovernmentType.ELECTED_MAYOR, 2));
		assertEquals(Justice.Punishment.EXILE, Justice.punish(GovernmentType.ELECTED_MAYOR, 3), "everyone exiles the incorrigible");
	}

	@Test
	void theBookKeepsAccounts() {
		JusticeBook b = new JusticeBook();
		var fine = Justice.sentence(Justice.Offence.THEFT, 0, GovernmentType.ELECTED_MAYOR, Laws.NONE, false);
		JusticeBook.Wanted w = b.sentence("p", "Alex", fine, "1Sp1", 10, "Theft");
		assertEquals(fine.fine(), w.owed);
		assertEquals(10 + Justice.PAY_DAYS, w.due);
		assertTrue(b.overdue(10 + Justice.PAY_DAYS).isEmpty(), "on the last day, still time");
		assertEquals(1, b.pay("p", 1));
		assertEquals(List.of("p"), b.overdue(11 + Justice.PAY_DAYS), "then an outlaw");
		assertTrue(b.outlaw("p"));
		assertEquals(w.owed, b.pay("p", 999), "paying everything");
		assertFalse(b.outlaw("p"), "lifts outlawry");
		assertTrue(w.clear());
		assertEquals(0, b.pay("p", 5), "nothing more taken");
		var warn = Justice.sentence(Justice.Offence.FELLING, 0, GovernmentType.ELECTED_MAYOR, Laws.NONE, false);
		JusticeBook.Wanted v = b.sentence("q", "Bo", warn, "1Sp1", 10, "Felling");
		assertEquals(0, v.owed);
		assertEquals(1, v.priors, "a warning counts next time");
		assertTrue(v.record.get(0).contains("a warning"));
		assertNull(b.of("nobody"));
		for (int i = 0; i < 50; i++) {
			b.addCase("case " + i);
		}
		assertEquals(JusticeBook.MAX_CASES, b.cases.size());
		assertNotNull(b.cases.get(JusticeBook.MAX_CASES - 1));
	}
}
