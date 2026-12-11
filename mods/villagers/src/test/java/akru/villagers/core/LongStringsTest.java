package akru.villagers.core;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/** Long JSON (a big world map, an old society) must survive being saved: NBT strings stop at 65535 bytes. */
class LongStringsTest {
	static NbtCompound roundTrip(NbtCompound nbt) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		NbtIo.write(nbt, new DataOutputStream(out));
		return NbtIo.read(new DataInputStream(new ByteArrayInputStream(out.toByteArray())));
	}

	@Test
	void shortStringsStayPlainSoOldSavesStillRead() throws IOException {
		NbtCompound nbt = new NbtCompound();
		LongStrings.put(nbt, "world", "{\"nodes\":{}}");
		assertTrue(nbt.contains("world", NbtElement.STRING_TYPE));
		assertEquals("{\"nodes\":{}}", LongStrings.get(roundTrip(nbt), "world"));
		NbtCompound old = new NbtCompound();
		old.putString("society", "{}");
		assertEquals("{}", LongStrings.get(old, "society"));
		assertEquals("", LongStrings.get(old, "missing"));
	}

	@Test
	void longStringsSurviveSaving() throws IOException {
		StringBuilder b = new StringBuilder();
		for (int i = 0; b.length() < 250_000; i++) {
			b.append("{\"village\":").append(i).append(",\"name\":\"Ærøskøbing – ✶ ").append(i).append("\"},");
		}
		b.append("🌊"); // a character made of two halves, right at the end
		String big = b.toString();
		NbtCompound nbt = new NbtCompound();
		LongStrings.put(nbt, "world", big);
		assertTrue(nbt.contains("world", NbtElement.LIST_TYPE));
		assertEquals(big, LongStrings.get(roundTrip(nbt), "world"));
		// the plain way loses it: Minecraft logs the error and quietly saves an empty string instead
		NbtCompound plain = new NbtCompound();
		plain.putString("world", big);
		assertNotEquals(big, roundTrip(plain).getString("world"));
	}
}
