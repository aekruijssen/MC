package akru.villagers.villager;

import org.jetbrains.annotations.Nullable;

/**
 * Decides what to do with a villager's nameplate. Pure logic so it can be unit-tested.
 * <p>
 * Rules:
 * <ul>
 *   <li>A custom name we didn't put there (a name tag) becomes the villager's nickname.</li>
 *   <li>With nameplates on, the nameplate shows the villager's display name.</li>
 *   <li>With nameplates off, names we added are removed; player-given names stay.</li>
 * </ul>
 */
public final class NameplateLogic {
	private NameplateLogic() {
	}

	public enum Action {
		/** Nothing to change on the entity. */
		KEEP,
		/** Set the entity's custom name to {@link Decision#name()}. */
		SET,
		/** Remove the entity's custom name. */
		CLEAR
	}

	/**
	 * @param newNickname    non-null if a player renamed the villager; store it as the nickname
	 * @param name           name to set for {@link Action#SET}
	 * @param lastNameplate  what to remember as the last nameplate we're responsible for
	 */
	public record Decision(Action action, @Nullable String name, @Nullable String newNickname, @Nullable String lastNameplate) {
	}

	/**
	 * @param current       the entity's current custom name, or null
	 * @param lastNameplate what we last put on (or accepted on) the nameplate, or null
	 * @param nickname      the profile's current nickname, or null
	 * @param displayName   the profile's display name (nickname if set, else full name)
	 */
	public static Decision decide(@Nullable String current, @Nullable String lastNameplate, @Nullable String nickname,
			String displayName, boolean showNameplates) {
		if (current != null && !current.equals(lastNameplate) && !current.equals(nickname)) {
			// renamed with a name tag
			return new Decision(Action.KEEP, null, current, current);
		}
		if (showNameplates) {
			Action action = displayName.equals(current) ? Action.KEEP : Action.SET;
			return new Decision(action, displayName, null, displayName);
		}
		if (current != null && current.equals(lastNameplate) && nickname == null) {
			return new Decision(Action.CLEAR, null, null, null);
		}
		return new Decision(Action.KEEP, null, null, lastNameplate);
	}
}
