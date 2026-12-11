package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Something that happened to a village as a whole. */
public final class HistoricalEvent {
	public enum Kind {
		FOUNDING("Founding"), RAID("Raid"), FIRE("Fire"), FLOOD("Flood"), FAMINE("Famine"), SICKNESS("Sickness"),
		HARSH_WINTER("Harsh winter"), DROUGHT("Drought"), STORM("Storm"), GOOD_HARVEST("Good harvest"), PROSPERITY("Good times"),
		VISITORS("Visitors"), DISCOVERY("Discovery"), ELECTION("Election"), SUCCESSION("Succession"), COUP("Overthrow"),
		REFORM("Reform"), LAW("New law"), SCHISM("Schism"), FESTIVAL("New festival"), CONSTRUCTION("Building"),
		ORGANIZATION("New group"), FEUD("Feud"), RECONCILIATION("Reconciliation"), OTHER("Event");

		private final String displayName;

		Kind(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	public String date;
	public Kind kind = Kind.OTHER;
	public String title;
	@Nullable
	public String text;
	public List<Ref> people = new ArrayList<>();
	public int deaths;

	public HistoricalEvent() {
	}

	public HistoricalEvent(String date, Kind kind, String title) {
		this.date = date;
		this.kind = kind;
		this.title = title;
	}

	/** One line for a chronicle: {@code "22Sp17  Fire: The mill burned down."}. */
	public String line() {
		return date + "  " + kind.displayName() + ": " + title + (text != null && !text.isBlank() ? " " + text : "");
	}
}
