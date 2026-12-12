package akru.villagers.village.justice;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A village's record of wrongdoing: what each player owes it and whether they're an outlaw, how often
 * each of its own people has been caught, and its recent cases. Pure; saved with the village.
 */
public final class JusticeBook {
	public static final int MAX_CASES = 40;

	/** A player the village has sentenced. */
	public static final class Wanted {
		public String name = "";
		/** Emeralds still owed. */
		public int owed;
		/** Day index by which it must be paid. */
		public long due;
		public boolean outlaw;
		/** Sentences passed (warnings included), for harsher ones next time. */
		public int priors;
		public List<String> record = new ArrayList<>();

		public Wanted() {
		}

		public Wanted(String name) {
			this.name = name;
		}

		public boolean clear() {
			return owed <= 0 && !outlaw;
		}
	}

	/** By player id. */
	public Map<String, Wanted> wanted = new LinkedHashMap<>();
	/** Profile id -> times caught. */
	public Map<String, Integer> convictions = new LinkedHashMap<>();
	/** Recent cases, newest last: "3Sp4  Edda Fenn was caught stealing grain and fined." */
	public List<String> cases = new ArrayList<>();

	public boolean empty() {
		return wanted.isEmpty() && convictions.isEmpty() && cases.isEmpty();
	}

	public void addCase(String line) {
		cases.add(line);
		while (cases.size() > MAX_CASES) {
			cases.remove(0);
		}
	}

	@Nullable
	public Wanted of(String player) {
		return wanted.get(player);
	}

	public boolean outlaw(String player) {
		Wanted w = wanted.get(player);
		return w != null && w.outlaw;
	}

	/**
	 * Records a sentence on a player. Returns their record.
	 *
	 * @param today day index
	 */
	public Wanted sentence(String player, String name, Justice.Sentence s, String date, long today, String offence) {
		Wanted w = wanted.computeIfAbsent(player, k -> new Wanted(name));
		w.name = name;
		w.priors++;
		if (!s.warning()) {
			w.owed = Math.min(Justice.MAX_FINE * 2, w.owed + s.fine());
			w.due = today + Justice.PAY_DAYS;
		}
		if (s.outlaw()) {
			w.outlaw = true;
		}
		w.record.add(date + "  " + offence + ": " + (s.warning() ? "a warning" : s.outlaw() ? "outlawed" : s.fine() + " emeralds"));
		return w;
	}

	/** Pays up to {@code emeralds} towards what the player owes; returns how many were taken. Paying all lifts outlawry. */
	public int pay(String player, int emeralds) {
		Wanted w = wanted.get(player);
		if (w == null || w.owed <= 0) {
			return 0;
		}
		int paid = Math.min(w.owed, Math.max(0, emeralds));
		w.owed -= paid;
		if (w.owed <= 0) {
			w.outlaw = false;
		}
		return paid;
	}

	/** Those whose time to pay ran out today become outlaws; returns their ids. */
	public List<String> overdue(long today) {
		List<String> out = new ArrayList<>();
		for (Map.Entry<String, Wanted> e : wanted.entrySet()) {
			Wanted w = e.getValue();
			if (!w.outlaw && w.owed > 0 && today > w.due) {
				w.outlaw = true;
				out.add(e.getKey());
			}
		}
		return out;
	}
}
