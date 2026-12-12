package akru.villagers.village;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.village.society.Succession;
import akru.villagers.villager.VillagerProfile;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.skills.ProfessionSkills;
import akru.villagers.villager.skills.Skill;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Keeps a village's society true to the living world: when someone with a role dies, their offices
 * pass on by the village's own rules (an heir, a vote, the eldest...), groups get new leaders and the
 * places they kept pass to family or to someone of the same trade. Phase 2 adds the rest of daily
 * political life.
 */
public final class SocietyUpkeep {
	private SocietyUpkeep() {
	}

	public static void onDeath(WorldData data, VillagerProfile dead, String how) {
		onDeath(data, dead, how, false);
	}

	/** {@code byMonster}: killed by a monster, which the village remembers as an attack. */
	public static void onDeath(WorldData data, VillagerProfile dead, String how, boolean byMonster) {
		Village v = data.village(dead.villageId);
		if (v == null || v.society == null) {
			return;
		}
		Society s = v.society;
		CalendarInstant now = data.calendar.now();
		String date = now.toDate(VillagersConfig.get().startingYear).format();
		String id = dead.profileId.toString();
		boolean wasLeader = s.governance.leader != null && s.governance.leader.is(id);
		if (byMonster) {
			attacked(s, dead, date);
		}

		List<Establishment> kept = new ArrayList<>();
		for (Establishment e : s.establishments) {
			if (e.keeper != null && e.keeper.is(id) && e.open()) {
				kept.add(e);
			}
		}
		List<String> lines = new ArrayList<>(s.vacate(id, date, how));
		List<VillagerProfile> adults = adults(data, v, now);
		Random random = new Random(dead.profileId.getLeastSignificantBits() ^ now.seasonIndex());

		if (wasLeader) {
			VillagerProfile next = successor(data, s, adults, dead, now, random);
			if (next != null) {
				Governance g = s.governance;
				Governance.Term t = new Governance.Term();
				t.person = ref(next);
				t.title = g.title();
				t.type = g.type;
				t.from = date;
				g.terms.add(t);
				g.leader = ref(next);
				g.since = date;
				if (g.type == GovernmentType.ELECTED_MAYOR && g.termYears > 0) {
					g.nextElection = now.plusSeasons(g.termYears * 4.0).toDate(VillagersConfig.get().startingYear).format();
				}
				if (!g.council.contains(g.leader)) {
					g.council.add(0, ref(next));
				}
				String line = next.displayName() + " became " + g.title() + (g.type == GovernmentType.ELECTED_MAYOR ? " in an early election." : ".");
				lines.add(line);
				next.addHistory(date + "  " + line);
			}
		}
		for (Faith f : s.faiths) {
			if (f.head == null) {
				VillagerProfile head = best(adults, p -> (f.key.equals(p.faith) ? 2 : 0) + ("minecraft:cleric".equals(p.profession) ? 2 : 0)
						+ (p.traits.contains(Trait.PIOUS) ? 1 : 0) + age(p, now) / 28.0);
				if (head != null && f.key.equals(head.faith)) {
					f.head = ref(head);
					lines.add(head.displayName() + " became " + f.clergyTitle + " of " + f.name + ".");
				}
			}
		}
		for (Establishment e : kept) {
			// a child, or one of the same trade, who holds no other post takes it on; else it waits for a keeper
			VillagerProfile heir = best(adults, p -> (p.parents.contains(dead.profileId) ? 3 : dead.profession != null && dead.profession.equals(p.profession) ? 2 : -1)
					- akru.villagers.village.society.Posts.PENALTY * akru.villagers.village.society.Posts.load(s, p.profileId.toString()));
			if (heir != null && akru.villagers.village.society.Posts.load(s, heir.profileId.toString()) == 0
					&& (heir.parents.contains(dead.profileId) || (dead.profession != null && dead.profession.equals(heir.profession)))) {
				e.keeper = ref(heir);
				lines.add(heir.displayName() + " took over " + e.name + ".");
			} else if (e.kind == Establishment.Kind.WORKSHOP) {
				e.status = Establishment.Status.CLOSED;
				e.closed = date;
				lines.add(e.name + " closed its doors.");
			}
		}
		for (String line : lines) {
			v.addChronicle(date + "  " + line);
		}
		data.markDirty();
	}

	/** Monsters killed someone: remembered as a raid (one per day), and it shakes faith in the leaders. */
	static void attacked(Society s, VillagerProfile dead, String date) {
		s.lastAttack = date;
		s.governance.legitimacy = Math.max(0f, s.governance.legitimacy - 4f);
		akru.villagers.village.society.HistoricalEvent last = s.events.isEmpty() ? null : s.events.get(s.events.size() - 1);
		if (last == null || last.kind != akru.villagers.village.society.HistoricalEvent.Kind.RAID || !date.equals(last.date)) {
			last = new akru.villagers.village.society.HistoricalEvent(date, akru.villagers.village.society.HistoricalEvent.Kind.RAID, "");
			s.events.add(last);
		}
		last.deaths++;
		last.people.add(ref(dead));
		last.title = "Monsters attacked; " + last.deaths + " " + (last.deaths == 1 ? "villager was" : "villagers were") + " killed.";
	}

	@Nullable
	public static VillagerProfile successor(WorldData data, Society s, List<VillagerProfile> adults, VillagerProfile previous, CalendarInstant now, Random random) {
		if (adults.isEmpty()) {
			return null;
		}
		List<Succession.Candidate> cands = new ArrayList<>();
		for (VillagerProfile p : adults) {
			cands.add(candidate(s, p, now));
		}
		Succession.Outcome o = s.governance.type == GovernmentType.ELECTED_MAYOR
				? Succession.elect(cands, null, s.governance.legitimacy, random)
				: Succession.choose(s.governance.type, cands, previous.profileId.toString(), key -> {
					try {
						VillagerProfile p = data.profile(UUID.fromString(key));
						return p == null ? List.of() : p.parents.stream().map(UUID::toString).toList();
					} catch (IllegalArgumentException e) {
						return List.of();
					}
				}, random);
		if (o.leader() == null) {
			return null;
		}
		return data.profile(UUID.fromString(o.leader().id()));
	}

	public static Succession.Candidate candidate(Society s, VillagerProfile p, CalendarInstant now) {
		String id = p.profileId.toString();
		Skill primary = ProfessionSkills.forProfession(p.profession);
		float skill = primary != null ? p.skills.get(primary) : 0f;
		boolean clergy = "minecraft:cleric".equals(p.profession) || s.faiths.stream().anyMatch(f -> f.head != null && f.head.is(id));
		boolean guildLeader = s.organizations.stream().anyMatch(o -> o.kind == Organization.Kind.GUILD && o.leader != null && o.leader.is(id));
		return new Succession.Candidate(id, p.displayName(), age(p, now), skill, p.personality.get(Axis.BOLDNESS), p.personality.get(Axis.WARMTH),
				p.personality.get(Axis.TEMPER), p.personality.get(Axis.DILIGENCE), p.personality.get(Axis.CURIOSITY), p.traits.contains(Trait.PIOUS),
				clergy, guildLeader);
	}

	public static List<VillagerProfile> adults(WorldData data, Village v, CalendarInstant now) {
		List<VillagerProfile> out = new ArrayList<>();
		for (UUID id : v.members) {
			VillagerProfile p = data.profile(id);
			if (p != null && p.isAlive() && p.hasMind() && age(p, now) >= LifeStage.YOUNG_ADULT.startSeasons()) {
				out.add(p);
			}
		}
		return out;
	}

	private static double age(VillagerProfile p, CalendarInstant now) {
		return now.asSeasons() - p.birth.asSeasons();
	}

	static Ref ref(VillagerProfile p) {
		return new Ref(p.profileId.toString(), p.displayName());
	}

	@Nullable
	private static VillagerProfile best(List<VillagerProfile> list, java.util.function.ToDoubleFunction<VillagerProfile> score) {
		VillagerProfile best = null;
		double bestScore = -Double.MAX_VALUE;
		for (VillagerProfile p : list) {
			double v = score.applyAsDouble(p);
			if (v > bestScore) {
				best = p;
				bestScore = v;
			}
		}
		return best;
	}
}
