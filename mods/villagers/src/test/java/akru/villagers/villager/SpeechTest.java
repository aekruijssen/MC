package akru.villagers.villager;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpeechTest {
	@Test
	void itemsGetTheRightArticle() {
		assertEquals("a villager spawn egg", Speech.withArticle("villager spawn egg"));
		assertEquals("an apple", Speech.withArticle("apple"));
		assertEquals("carrots", Speech.withArticle("carrots"));
		assertEquals("", Speech.withArticle(""));
	}

	@Test
	void villagersTalkAboutThemselvesInTheFirstPerson() {
		assertEquals("I achieved a life goal: live a quiet, comfortable life",
				Speech.spoken("Tumo Redearth achieved a life goal: live a quiet, comfortable life", "Tumo Redearth"));
		assertEquals("I was cured of zombification", Speech.spoken("Della Dunmore was cured of zombification", "Della Dunmore"));
		assertEquals("I live in Kora Acacias", Speech.spoken("Home: Kora Acacias", "Dayo Acaciason"));
		assertEquals("Tumo Redearth married Bess", Speech.spoken("Tumo Redearth married Bess", "Dayo Acaciason"), "news of others is unchanged");
		assertEquals("Tumo Redearthson left", Speech.spoken("Tumo Redearthson left", "Tumo Redearth"), "a longer name isn't the speaker");
	}
}
