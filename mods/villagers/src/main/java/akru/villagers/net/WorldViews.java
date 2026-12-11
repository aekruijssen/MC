package akru.villagers.net;

import akru.villagers.core.WorldData;
import akru.villagers.village.Village;
import akru.villagers.world.Edge;
import akru.villagers.world.Region;
import akru.villagers.world.Relation;
import akru.villagers.world.WorldLife;
import akru.villagers.world.WorldState;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The village Relations tab and the World screen. */
public final class WorldViews {
	private WorldViews() {
	}

	public static String opinion(float o) {
		if (o >= 60) return "Devoted friends";
		if (o >= 30) return "Friendly";
		if (o >= 5) return "Cordial";
		if (o > -10) return "Indifferent";
		if (o > -30) return "Wary";
		if (o > -60) return "Hostile";
		return "Bitter enemies";
	}

	static String name(WorldData data, int id) {
		Village v = data.village(id);
		return v == null ? "a lost village" : v.name;
	}

	static String way(Edge e) {
		return Math.round(e.distance) + " blocks " + e.route + (e.passable ? ", " + e.travelDays() + " day" + (e.travelDays() == 1 ? "" : "s") + "' travel" : "");
	}

	public static void relationsTab(ViewModel vm, Village v, WorldData data) {
		vm.tab("Relations");
		WorldState w = data.world;
		if (!w.nodes.containsKey(v.id)) {
			vm.text("This village hasn't been put on the world map yet (it happens a few seconds after it's found).");
			return;
		}
		Region region = w.regionOf(v.id);
		if (region != null) {
			vm.kv("Region", region.name + "  (" + region.description + ")");
		}
		List<Edge> known = WorldLife.known(w, v.id);
		if (known.isEmpty()) {
			vm.text("No other villages are known here yet. Traders, travellers (and you) spread word of the world.");
		}
		for (Edge e : known) {
			int o = e.other(v.id);
			Relation r = w.relation(v.id, o);
			vm.header(name(data, o));
			vm.kvLink("Village", name(data, o), ViewKind.VILLAGE, String.valueOf(o));
			vm.kv("Way", way(e));
			vm.kv("Known since", (e.discovered == null ? "always" : e.discovered) + (e.how == null ? "" : " (" + e.how + ")"));
			if (r == null) {
				vm.kv("Standing", "No dealings yet");
				continue;
			}
			vm.kv("Standing", r.status.displayName() + " · " + opinion(r.opinion) + " (" + Math.round(r.opinion) + ")");
			vm.kv("Trust", Views.bar(r.trust));
			if (!r.treaties.isEmpty()) {
				vm.kv("Agreements", String.join(", ", r.treaties.stream().map(Relation.Treaty::displayName).toList()));
			}
			if (r.traded > 0) {
				vm.kv("Trade", Math.round(r.tradedThisSeason) + " emeralds' worth this season, " + Math.round(r.traded) + " in all");
			}
			int shown = 0;
			for (int i = r.memories.size() - 1; i >= 0 && shown < 3; i--, shown++) {
				Relation.Memory m = r.memories.get(i);
				vm.kv(m.date, m.text);
			}
		}
	}

	public static ViewModel world(MinecraftServer server) {
		WorldData data = WorldData.get(server);
		WorldState w = data.world;
		long known = w.edges.stream().filter(e -> e.known).count();
		ViewModel vm = new ViewModel("The World", w.nodes.size() + " villages · " + w.regions.size() + " regions · " + known + " known ways");

		vm.tab("Regions");
		if (w.regions.isEmpty()) {
			vm.text("No regions yet: they're drawn once villages are on the map.");
		}
		for (Region r : w.regions) {
			vm.header(r.name);
			vm.text(r.description + (r.recorded == null ? "" : "  ·  first recorded " + r.recorded));
			for (int id : r.villages) {
				vm.link(name(data, id), ViewKind.VILLAGE, String.valueOf(id));
			}
		}

		vm.tab("Routes");
		List<Edge> ways = new ArrayList<>(w.edges.stream().filter(e -> e.known).toList());
		ways.sort(Comparator.comparingDouble(e -> e.cost));
		if (ways.isEmpty()) {
			vm.text("No villages know of each other yet.");
		}
		for (Edge e : ways) {
			Relation r = w.relation(e.a, e.b);
			String trade = r != null && r.has(Relation.Treaty.TRADE) ? "  ·  trade route" : "";
			vm.kv(name(data, e.a) + " – " + name(data, e.b), way(e) + trade);
		}

		vm.tab("Relations");
		List<Relation> rels = new ArrayList<>(w.relations);
		rels.sort(Comparator.comparingDouble((Relation r) -> -Math.abs(r.opinion)));
		if (rels.isEmpty()) {
			vm.text("No dealings between villages yet.");
		}
		for (Relation r : rels) {
			String t = r.treaties.isEmpty() ? "" : "  ·  " + String.join(", ", r.treaties.stream().map(Relation.Treaty::displayName).toList());
			vm.kv(name(data, r.a) + " – " + name(data, r.b), r.status.displayName() + " · " + opinion(r.opinion) + t);
		}

		vm.tab("News");
		if (w.news.isEmpty()) {
			vm.text("No news on the roads.");
		}
		for (int i = w.news.size() - 1; i >= 0; i--) {
			WorldState.News n = w.news.get(i);
			vm.kv(n.date, name(data, n.from) + ": " + n.text + "  (heard in " + (n.heard.size() - 1) + " other village" + (n.heard.size() == 2 ? "" : "s") + ")");
		}

		vm.tab("Chronicle");
		if (w.chronicle.isEmpty()) {
			vm.text("Nothing recorded yet.");
		}
		for (int i = w.chronicle.size() - 1; i >= 0; i--) {
			vm.text(w.chronicle.get(i));
		}
		return vm;
	}
}
