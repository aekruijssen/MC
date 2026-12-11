package akru.villagers.village.society;

import java.util.ArrayList;
import java.util.List;

/** A question the village is arguing about, and who stands where. */
public final class Issue {
	public String title;
	public String text;
	public String since;
	/** Organization keys (or "family:Name") for and against. */
	public List<String> supporters = new ArrayList<>();
	public List<String> opponents = new ArrayList<>();
	/** 0..100: how heated it is. */
	public float heat = 40f;
}
