package akru.villagers.core.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Global event bus. Systems post events; subscribers turn them into history, chronicles and (later)
 * memories, rumours and diplomatic memory.
 */
public final class VillagersEventBus {
	private static final List<Consumer<VillagersEvent>> LISTENERS = new CopyOnWriteArrayList<>();

	private VillagersEventBus() {
	}

	public static void subscribe(Consumer<VillagersEvent> listener) {
		LISTENERS.add(listener);
	}

	public static void post(VillagersEvent event) {
		for (Consumer<VillagersEvent> l : LISTENERS) {
			l.accept(event);
		}
	}
}
