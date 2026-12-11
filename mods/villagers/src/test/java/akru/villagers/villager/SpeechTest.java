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

	@org.junit.jupiter.api.Test
	void countsReadNaturally() {
		org.junit.jupiter.api.Assertions.assertEquals("1 gold ingot", Speech.count(1, "gold ingot"));
		org.junit.jupiter.api.Assertions.assertEquals("4 gold ingots", Speech.count(4, "gold ingot"));
		org.junit.jupiter.api.Assertions.assertEquals("8 leather", Speech.count(8, "leather"));
		org.junit.jupiter.api.Assertions.assertEquals("12 wheat", Speech.count(12, "wheat"));
		org.junit.jupiter.api.Assertions.assertEquals("3 sweet berries", Speech.count(3, "sweet berries"));
		org.junit.jupiter.api.Assertions.assertEquals("2 torches", Speech.count(2, "torch"));
		org.junit.jupiter.api.Assertions.assertEquals("2 cooked beef", Speech.count(2, "cooked beef"));
		org.junit.jupiter.api.Assertions.assertEquals("6 boxes", Speech.count(6, "box"));
		org.junit.jupiter.api.Assertions.assertEquals("2 keys", Speech.count(2, "key"));
	}
}
