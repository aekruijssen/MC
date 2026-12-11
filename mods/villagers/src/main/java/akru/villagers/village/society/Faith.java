package akru.villagers.village.society;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A belief held in a village. Invented, never a real-world religion. */
public final class Faith {
	public enum Focus {
		ANCESTORS("the ancestors"), NATURE("the living land"), SKY("the sky and its weather"), SEA("the waters"),
		FORGE("the fire beneath the earth"), HARVEST("the turning of the harvest"), HEARTH("hearth and home"),
		STARS("the stars"), BALANCE("balance in all things");

		private final String text;

		Focus(String text) {
			this.text = text;
		}

		public String text() {
			return text;
		}
	}

	public String key;
	public String name;
	public Focus focus = Focus.ANCESTORS;
	public String description;
	public List<String> tenets = new ArrayList<>();
	public List<String> taboos = new ArrayList<>();
	public String clergyTitle = "Keeper";
	public String symbol;
	public String worship;
	/** Share of villagers who follow it, 0..1. */
	public float share = 1f;
	/** How devout its followers are, 0..100. */
	public float devotion = 50f;
	public String founded;
	@Nullable
	public Ref founder;
	/** Current head of the faith in the village. */
	@Nullable
	public Ref head;
	/** Key of the faith it split from, if it did. */
	@Nullable
	public String splitFrom;
}
