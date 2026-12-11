package akru.villagers.village.society;

import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;

/**
 * Reads enums forgivingly so hand-written files work: any case, spaces or dashes for underscores, and
 * unknown values become null instead of failing the whole file. Writes lower case.
 */
public final class LenientEnums implements TypeAdapterFactory {
	public static final LenientEnums INSTANCE = new LenientEnums();

	@Override
	@SuppressWarnings({"unchecked", "rawtypes"})
	public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
		Class<? super T> raw = type.getRawType();
		if (!Enum.class.isAssignableFrom(raw) || raw == Enum.class) {
			return null;
		}
		if (!raw.isEnum()) {
			raw = raw.getSuperclass(); // enum constants with bodies
		}
		Class<? extends Enum> enumClass = (Class<? extends Enum>) raw;
		return (TypeAdapter<T>) new TypeAdapter<Enum>() {
			@Override
			public void write(JsonWriter out, Enum value) throws IOException {
				if (value == null) {
					out.nullValue();
				} else {
					out.value(value.name().toLowerCase());
				}
			}

			@Override
			public Enum read(JsonReader in) throws IOException {
				if (in.peek() == JsonToken.NULL) {
					in.nextNull();
					return null;
				}
				return parse(enumClass, in.nextString());
			}
		};
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static <E extends Enum<E>> E parse(Class<? extends Enum> type, String text) {
		if (text == null) {
			return null;
		}
		String norm = text.trim().replace(' ', '_').replace('-', '_');
		for (Enum e : type.getEnumConstants()) {
			if (e.name().equalsIgnoreCase(norm)) {
				return (E) e;
			}
		}
		return null;
	}
}
