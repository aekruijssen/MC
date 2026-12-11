package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * A reference to a person. In the world {@code id} is their profile id; in a state file it is the
 * person's key. {@code name} is kept so the reference still reads well if the person is unknown.
 */
public final class Ref {
	@Nullable
	public String id;
	public String name = "";

	public Ref() {
	}

	public Ref(@Nullable String id, String name) {
		this.id = id;
		this.name = name == null ? "" : name;
	}

	public boolean is(@Nullable String other) {
		return id != null && id.equals(other);
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Ref r && Objects.equals(id, r.id) && Objects.equals(name, r.name);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, name);
	}

	@Override
	public String toString() {
		return name;
	}
}
