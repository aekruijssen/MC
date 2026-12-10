package akru.villagers.net;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ViewsTest {
	@Test
	void prettyIds() {
		assertEquals("Armorer", Views.prettyId("minecraft:armorer"));
		assertEquals("Tea maker (somemod)", Views.prettyId("somemod:tea_maker"));
		assertEquals("Overworld", Views.prettyId("minecraft:overworld"));
	}

	@Test
	void viewModelBuildsTabsAndLinks() {
		NbtCompound view = new ViewModel("Oakbury", "Hearthland village")
				.tab("Overview").header("Village").kv("Name", "Oakbury")
				.tab("Population").link("Vera Cobble", ViewKind.VILLAGER_PROFILE, "abc")
				.build();
		assertEquals("Oakbury", view.getString("title"));
		NbtList tabs = view.getList("tabs", NbtElement.COMPOUND_TYPE);
		assertEquals(2, tabs.size());
		NbtList overview = tabs.getCompound(0).getList("lines", NbtElement.COMPOUND_TYPE);
		assertEquals("h", overview.getCompound(0).getString("s"));
		assertEquals("Name", overview.getCompound(1).getString("k"));
		NbtCompound link = tabs.getCompound(1).getList("lines", NbtElement.COMPOUND_TYPE).getCompound(0);
		assertEquals("VILLAGER_PROFILE", link.getString("lk"));
		assertEquals("abc", link.getString("lt"));
	}

	@Test
	void linesBeforeAnyTabGoIntoOverview() {
		NbtCompound view = new ViewModel("t", "s").text("hello").build();
		assertEquals("Overview", view.getList("tabs", NbtElement.COMPOUND_TYPE).getCompound(0).getString("name"));
	}
}
