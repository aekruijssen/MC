package akru.villagers.villager;

import akru.villagers.core.VillagersConfig;
import akru.villagers.core.WorldData;
import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.core.calendar.LifeStage;
import akru.villagers.village.SocietyLife;
import akru.villagers.village.Village;
import akru.villagers.village.build.BuildingKind;
import akru.villagers.village.society.Establishment;
import akru.villagers.village.society.Faith;
import akru.villagers.village.society.Festival;
import akru.villagers.village.society.Governance;
import akru.villagers.village.society.GovernmentType;
import akru.villagers.village.society.Issue;
import akru.villagers.village.society.Organization;
import akru.villagers.village.society.Ref;
import akru.villagers.village.society.Society;
import akru.villagers.villager.knowledge.Fact;
import akru.villagers.villager.needs.Need;
import akru.villagers.villager.personality.Axis;
import akru.villagers.villager.personality.Trait;
import akru.villagers.villager.social.Memories;
import akru.villagers.villager.social.Memory;
import akru.villagers.villager.social.MemoryType;
import akru.villagers.villager.social.Relationship;
import akru.villagers.world.Relation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Puts {@link Chatter} into the world: a bubble of words over a villager's head (a text display
 * riding on them), only where a player is near enough to see it. Villagers greet a player who comes
 * up to them in their village's own way, say what they're off to do, now and then say what's on
 * their mind, and when two stand together, talk: one says something, the other answers, and if they
 * disagree hotly it turns into a row that both remember.
 */
public final class ChatterLife {
	/** Marks our bubbles, so any left behind by a save are cleared on load. */
	public static final String TAG = "villagers.bubble";
	/** How near a player must be for villagers to bother speaking. */
	static final double HEAR = 20;
	/** How near a player comes before they're greeted. */
	static final double GREET = 4.5;
	/** How long a bubble shows, in ticks, by length of the words. */
	static int showFor(String text) {
		return Math.min(140, 50 + text.length() * 2);
	}

	private record Bubble(ServerWorld world, UUID display, long until) {
	}

	/**
	 * A line to come: the listener answering the speaker's line; or, if {@code opens}, the speaker
	 * starting the next turn of a conversation. {@code turns} is how many more turns it may run.
	 */
	private record Pending(ServerWorld world, UUID speaker, UUID listener, Chatter.Line line, long at, int turns, boolean opens) {
		Pending(ServerWorld world, UUID speaker, UUID listener, Chatter.Line line, long at) {
			this(world, speaker, listener, line, at, 0, false);
		}
	}

	private static final Map<UUID, Bubble> BUBBLES = new HashMap<>();
	private static final Map<UUID, Long> QUIET_UNTIL = new HashMap<>();
	private static final Map<String, Long> GREETED = new HashMap<>();
	private static final List<Pending> PENDING = new ArrayList<>();
	private static final Random RANDOM = new Random();

	private ChatterLife() {
	}

	/** Shows words over a villager's head for a while, replacing what they were saying. */
	public static void say(ServerWorld world, VillagerEntity v, String text) {
		if (!VillagersConfig.get().chatter || text == null || text.isBlank()) {
			return;
		}
		clear(v);
		DisplayEntity.TextDisplayEntity d = EntityType.TEXT_DISPLAY.create(world);
		if (d == null) {
			return;
		}
		NbtCompound n = new NbtCompound();
		n.putString("text", Text.Serializer.toJson(Text.literal(text)));
		n.putString("billboard", "center");
		n.putString("alignment", "center"); // (read even when absent, with an error in the log)
		n.putInt("line_width", 140);
		n.putInt("background", 0x90000000);
		n.putFloat("view_range", 0.5f);
		NbtCompound t = new NbtCompound();
		t.put("left_rotation", floats(0, 0, 0, 1));
		t.put("right_rotation", floats(0, 0, 0, 1));
		t.put("translation", floats(0, v.isBaby() ? 0.55f : 1.15f, 0));
		t.put("scale", floats(0.7f, 0.7f, 0.7f));
		n.put("transformation", t);
		d.readNbt(n);
		d.addCommandTag(TAG);
		d.refreshPositionAndAngles(v.getX(), v.getY() + v.getHeight(), v.getZ(), 0, 0);
		BUBBLES.put(v.getUuid(), new Bubble(world, d.getUuid(), world.getTime() + showFor(text))); // before it loads, so it isn't taken for a stray
		world.spawnEntity(d);
		d.startRiding(v, true);
		QUIET_UNTIL.put(v.getUuid(), world.getTime() + showFor(text) + 20);
	}

	private static NbtList floats(float... f) {
		NbtList l = new NbtList();
		for (float x : f) {
			l.add(NbtFloat.of(x));
		}
		return l;
	}

	/** Takes down what a villager was saying. */
	public static void clear(VillagerEntity v) {
		Bubble b = BUBBLES.remove(v.getUuid());
		if (b != null) {
			Entity e = b.world().getEntity(b.display());
			if (e != null) {
				e.discard();
			}
		}
	}

	/** Clears a bubble left over from before a save (they never last past one). */
	public static void onEntityLoad(Entity e, ServerWorld world) {
		if (e instanceof net.minecraft.entity.decoration.ArmorStandEntity && e.getCommandTags().contains(DutyLife.SEAT) && !e.hasPassengers() && !DutyLife.seating) {
			e.discard(); // an empty school seat
			return;
		}
		if (e instanceof DisplayEntity.TextDisplayEntity && e.getCommandTags().contains(TAG)) {
			boolean ours = BUBBLES.values().stream().anyMatch(b -> b.display().equals(e.getUuid()));
			if (!ours) {
				e.discard();
			}
		}
	}

	/** True if the villager is saying something, or just has. */
	static boolean busy(ServerWorld world, VillagerEntity v) {
		Long q = QUIET_UNTIL.get(v.getUuid());
		return q != null && q > world.getTime();
	}

	public static void tick(MinecraftServer server) {
		long now = server.getTicks();
		if (now % 5 == 0) {
			for (Iterator<Map.Entry<UUID, Bubble>> it = BUBBLES.entrySet().iterator(); it.hasNext(); ) {
				Bubble b = it.next().getValue();
				Entity e = b.world().getEntity(b.display());
				if (e == null || b.world().getTime() >= b.until() || e.getVehicle() == null) {
					if (e != null) {
						e.discard();
					}
					it.remove();
				}
			}
		}
		if (!VillagersConfig.get().chatter) {
			return;
		}
		WorldData data = WorldData.get(server);
		// take out the lines that are due first: answering one may queue the next
		List<Pending> due = new ArrayList<>();
		for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
			Pending p = it.next();
			if (p.world().getTime() >= p.at()) {
				it.remove();
				due.add(p);
			}
		}
		for (Pending p : due) {
			if (p.world().getEntity(p.listener()) instanceof VillagerEntity listener && p.world().getEntity(p.speaker()) instanceof VillagerEntity speaker
					&& listener.isAlive() && speaker.isAlive() && listener.squaredDistanceTo(speaker) < 64) {
				if (p.opens()) {
					converse(p.world(), speaker, listener, p.line(), p.turns());
				} else if (SCRIPTED.equals(p.line().subject())) {
					face(listener, speaker);
					say(p.world(), listener, p.line().text());
				} else {
					answer(p.world(), data, speaker, listener, p.line(), p.turns());
				}
			}
		}
		if (now % 10 == 0) {
			meetings(data);
		}
		if (now % 20 != 0) {
			return;
		}
		for (ServerWorld world : server.getWorlds()) {
			java.util.Set<UUID> seen = new java.util.HashSet<>();
			for (ServerPlayerEntity player : world.getPlayers()) {
				if (player.isSpectator()) {
					continue;
				}
				Box box = player.getBoundingBox().expand(HEAR);
				for (VillagerEntity v : world.getEntitiesByClass(VillagerEntity.class, box, VillagerEntity::isAlive)) {
					try {
						greet(world, data, v, player);
						if (seen.add(v.getUuid())) {
							ambient(world, data, v);
							seek(world, data, v, SEEK_CHANCE);
						}
					} catch (Exception ex) {
						akru.villagers.Villagers.LOGGER.error("Chatter failed for {}", v.getUuid(), ex);
					}
				}
			}
		}
	}

	/** A player comes up to a villager: they're greeted, once in a while, in the village's own way. */
	static void greet(ServerWorld world, WorldData data, VillagerEntity v, ServerPlayerEntity player) {
		if (v.squaredDistanceTo(player) > GREET * GREET || v.isSleeping() || v.hasCustomer() || busy(world, v)) {
			return;
		}
		String key = v.getUuid() + "/" + player.getUuid();
		Long last = GREETED.get(key);
		if (last != null && world.getTime() - last < 6000) {
			return;
		}
		GREETED.put(key, world.getTime());
		VillagerProfile p = data.profileByEntity(v.getUuid());
		Village home = p == null ? null : data.village(p.villageId);
		if (p == null || home == null) {
			return;
		}
		v.getLookControl().lookAt(player, 30, 30);
		Relationship r = p.relationships.get(player.getUuid());
		String name = player.getName().getString();
		String text;
		if (v.isBaby()) {
			text = RANDOM.nextBoolean() ? "*waves*" : "Hello!";
		} else if (r != null && r.affinity >= 40) {
			text = "Good to see you again, " + name + "!";
		} else if (r != null && r.affinity <= -40) {
			text = "*glares* What do you want?";
		} else {
			text = Chatter.greeting(home.society != null ? home.society.customs.greeting : null, home.name);
		}
		say(world, v, text);
	}

	/** Now and then, something on their mind, or a word with someone standing by. */
	static void ambient(ServerWorld world, WorldData data, VillagerEntity v) {
		if (v.isSleeping() || v.hasCustomer() || busy(world, v)) {
			return;
		}
		VillagerProfile p = data.profileByEntity(v.getUuid());
		if (p == null || !p.isAlive() || p.personality == null) {
			return;
		}
		double chance = 0.025 * (0.5 + (p.personality.get(Axis.WARMTH) + 1) / 2) * (p.traits.contains(Trait.GOSSIP) ? 2 : 1);
		if (SocietyLife.festivalToday(data, p) != null) {
			chance *= 2.5;
		}
		if (gathered(p.duty)) {
			chance *= 3; // at the tavern, the square, the festival: there's talk
		}
		if (RANDOM.nextDouble() > chance) {
			return;
		}
		Chatter.Scene scene = scene(world, data, v, p);
		if (scene == null) {
			return;
		}
		Chatter.Line line = Chatter.pick(scene, RANDOM);
		if (line == null) {
			return;
		}
		// someone to tell?
		VillagerEntity other = null;
		for (VillagerEntity o : world.getEntitiesByClass(VillagerEntity.class, v.getBoundingBox().expand(5), o -> o != v && o.isAlive() && !o.isSleeping())) {
			if (!busy(world, o) && !o.hasCustomer()) {
				other = o;
				break;
			}
		}
		if (other != null && !v.isBaby() && RANDOM.nextDouble() < 0.7) {
			converse(world, v, other, line, RANDOM.nextInt(3));
		} else {
			say(world, v, line.text());
		}
	}

	/** Whether a duty leaves them among others with time to talk. */
	static boolean gathered(@Nullable Duties.Duty d) {
		return d == Duties.Duty.TAVERN || d == Duties.Duty.FESTIVAL || d == Duties.Duty.PLAY || d == Duties.Duty.REST;
	}

	/** Whether a duty leaves them free to go and see someone. */
	static boolean free(@Nullable Duties.Duty d) {
		return d == null || d == Duties.Duty.NONE || gathered(d);
	}

	// ------------------------------------------------------------------ meeting up

	/** Two villagers on their way to meet and talk. */
	record Meeting(ServerWorld world, UUID a, UUID b, long until) {
	}

	/** Meetings under way, by each of the two. */
	private static final Map<UUID, Meeting> MEETINGS = new HashMap<>();
	/** A free villager's chance, each look round, of going to see someone. */
	static final double SEEK_CHANCE = 0.04;
	/** How far they'll go to see someone. */
	static final int SEEK_RANGE = 24;
	/** How near counts as met. */
	static final double MET = 2.5;

	/** Who a villager would go and see: someone they're fond of, family, their partner; a child, another child. */
	static double fondness(VillagerProfile p, VillagerProfile o, boolean pChild, boolean oChild) {
		if (pChild != oChild) {
			Relationship rel = p.relationships.get(o.profileId);
			return rel != null && rel.isFamily() ? 30 + rel.affinity : -1; // children go to their own family, or to other children
		}
		Relationship rel = p.relationships.get(o.profileId);
		if (rel == null) {
			return 5;
		}
		return rel.affinity + (rel.tags.contains(akru.villagers.villager.social.RelationTag.PARTNER) ? 40 : rel.isFamily() ? 25 : 0);
	}

	/** A free villager may go and find someone to talk to. Returns the one they set off to see, or null. */
	@Nullable
	public static VillagerEntity seek(ServerWorld world, WorldData data, VillagerEntity v, double chance) {
		if (MEETINGS.containsKey(v.getUuid()) || v.isSleeping() || v.hasCustomer() || busy(world, v) || RANDOM.nextDouble() >= chance) {
			return null;
		}
		VillagerProfile p = data.profileByEntity(v.getUuid());
		if (p == null || !p.isAlive() || !p.hasMind() || !free(p.duty)) {
			return null;
		}
		boolean child = v.isBaby() || p.lifeStage(data.calendar.now()).stage().ordinal() < akru.villagers.core.calendar.LifeStage.TEENAGER.ordinal();
		VillagerEntity best = null;
		VillagerProfile bestP = null;
		double bestScore = 0;
		for (VillagerEntity o : world.getEntitiesByClass(VillagerEntity.class, v.getBoundingBox().expand(SEEK_RANGE),
				o -> o != v && o.isAlive() && !o.isSleeping() && !o.hasCustomer() && !MEETINGS.containsKey(o.getUuid()))) {
			VillagerProfile op = data.profileByEntity(o.getUuid());
			if (op == null || !op.isAlive() || !free(op.duty) || busy(world, o)) {
				continue;
			}
			boolean oChild = o.isBaby() || op.lifeStage(data.calendar.now()).stage().ordinal() < akru.villagers.core.calendar.LifeStage.TEENAGER.ordinal();
			double score = fondness(p, op, child, oChild);
			if (score < 0) {
				continue;
			}
			score += RANDOM.nextDouble() * 20 - v.squaredDistanceTo(o) / 64.0;
			if (score > bestScore) {
				bestScore = score;
				best = o;
				bestP = op;
			}
		}
		if (best == null) {
			return null;
		}
		Meeting m = new Meeting(world, v.getUuid(), best.getUuid(), world.getTime() + 600);
		MEETINGS.put(v.getUuid(), m);
		MEETINGS.put(best.getUuid(), m);
		if (world.getClosestPlayer(v, HEAR) != null && v.squaredDistanceTo(best) > 36) {
			say(world, v, child ? any("Wait for me, " + bestP.givenName + "!", "Hey, " + bestP.givenName + "! Over here!")
					: any("Ah, " + bestP.givenName + "! Just who I wanted to see.", bestP.givenName + "! Have you a moment?", "There you are, " + bestP.givenName + "."));
		}
		walkTo(v, best);
		walkTo(best, v);
		return best;
	}

	private static String any(String... options) {
		return options[RANDOM.nextInt(options.length)];
	}

	private static void walkTo(VillagerEntity v, VillagerEntity other) {
		v.getBrain().remember(MemoryModuleType.WALK_TARGET, new net.minecraft.entity.ai.brain.WalkTarget(other, 0.5f, 1));
	}

	/** Every few ticks: those on their way to meet keep going; those who've met talk. */
	static void meetings(WorldData data) {
		if (MEETINGS.isEmpty()) {
			return;
		}
		for (Meeting m : new java.util.HashSet<>(MEETINGS.values())) {
			ServerWorld world = m.world();
			Entity ea = world.getEntity(m.a());
			Entity eb = world.getEntity(m.b());
			VillagerProfile pa = ea == null ? null : data.profileByEntity(ea.getUuid());
			VillagerProfile pb = eb == null ? null : data.profileByEntity(eb.getUuid());
			if (!(ea instanceof VillagerEntity a) || !(eb instanceof VillagerEntity b) || !a.isAlive() || !b.isAlive() || a.isSleeping() || b.isSleeping()
					|| world.getTime() > m.until() || pa == null || pb == null || !free(pa.duty) || !free(pb.duty)) {
				end(m);
				continue;
			}
			if (a.squaredDistanceTo(b) <= MET * MET) {
				end(m);
				Chatter.Scene sa = scene(world, data, a, pa);
				Chatter.Line line = sa == null ? null : Chatter.pick(sa, RANDOM);
				if (line != null && world.getClosestPlayer(a, HEAR) != null) {
					converse(world, a, b, line, 1 + RANDOM.nextInt(3));
				} else {
					face(a, b);
					face(b, a);
				}
				Relationship ab = pa.relationships.getOrCreate(pb.profileId, pb.displayName());
				Relationship ba = pb.relationships.getOrCreate(pa.profileId, pa.displayName());
				ab.addFamiliarity(2);
				ba.addFamiliarity(2);
				ab.addAffinity(1);
				ba.addAffinity(1);
				continue;
			}
			walkTo(a, b);
			walkTo(b, a);
		}
	}

	static void end(Meeting m) {
		MEETINGS.remove(m.a());
		MEETINGS.remove(m.b());
	}

	/** Whether the villager is on their way to meet someone. */
	public static boolean meeting(VillagerEntity v) {
		return MEETINGS.containsKey(v.getUuid());
	}

	/** A scripted exchange: one says the first line, the other answers with the second, if a player is near enough to hear. */
	public static void exchange(ServerWorld world, VillagerEntity a, VillagerEntity b, String first, String second) {
		if (!VillagersConfig.get().chatter || world.getClosestPlayer(a, HEAR) == null) {
			return;
		}
		say(world, a, first);
		face(a, b);
		face(b, a);
		QUIET_UNTIL.put(b.getUuid(), world.getTime() + 60);
		PENDING.add(new Pending(world, a.getUuid(), b.getUuid(), new Chatter.Line(Chatter.Topic.PERSON, second, 0, SCRIPTED, 0), world.getTime() + 40));
	}

	/** Marks a pending line as already written, to be said as it is rather than answered. */
	static final String SCRIPTED = "\u0000scripted";

	/** One villager says something to another, who answers in a couple of seconds. */
	public static void converse(ServerWorld world, VillagerEntity speaker, VillagerEntity listener, Chatter.Line line) {
		converse(world, speaker, listener, line, 0);
	}

	/** As above, and the talk may go on for {@code turns} more turns, each taking it in turn to bring something up. */
	public static void converse(ServerWorld world, VillagerEntity speaker, VillagerEntity listener, Chatter.Line line, int turns) {
		say(world, speaker, line.text());
		face(speaker, listener);
		face(listener, speaker);
		QUIET_UNTIL.put(listener.getUuid(), world.getTime() + 60);
		QUIET_UNTIL.put(speaker.getUuid(), world.getTime() + 60);
		PENDING.add(new Pending(world, speaker.getUuid(), listener.getUuid(), line, world.getTime() + 45 + RANDOM.nextInt(20), turns, false));
	}

	private static void face(VillagerEntity v, VillagerEntity other) {
		v.getBrain().forget(MemoryModuleType.WALK_TARGET);
		v.getLookControl().lookAt(other, 30, 30);
	}

	/** The other answers; agreeing or arguing changes how they feel about each other. */
	static void answer(ServerWorld world, WorldData data, VillagerEntity speaker, VillagerEntity listener, Chatter.Line line, int turns) {
		VillagerProfile a = data.profileByEntity(speaker.getUuid());
		VillagerProfile b = data.profileByEntity(listener.getUuid());
		if (a == null || b == null) {
			return;
		}
		Chatter.Scene sb = scene(world, data, listener, b);
		if (sb == null) {
			return;
		}
		float stance = stance(sb, b, data, line);
		Chatter.Reply reply = Chatter.reply(line, sb, stance, RANDOM);
		face(listener, speaker);
		say(world, listener, reply.text());
		Relationship ab = a.relationships.getOrCreate(b.profileId, b.displayName());
		Relationship ba = b.relationships.getOrCreate(a.profileId, a.displayName());
		ab.addFamiliarity(1);
		ba.addFamiliarity(1);
		switch (reply.how()) {
			case 1 -> {
				ab.addAffinity(2);
				ba.addAffinity(2);
			}
			case -1 -> {
				ab.addAffinity(-1);
				ba.addAffinity(-1);
			}
			case -2 -> {
				ab.addAffinity(-6);
				ba.addAffinity(-6);
				CalendarInstant now = data.calendar.now();
				String about = line.subject() == null ? "something" : line.subject();
				a.memories.add(Memories.of(MemoryType.QUARREL, b.profileId, b.displayName(), now, "Argued with " + b.displayName() + " about " + about + "."));
				b.memories.add(Memories.of(MemoryType.QUARREL, a.profileId, a.displayName(), now, "Argued with " + a.displayName() + " about " + about + "."));
				world.spawnParticles(ParticleTypes.ANGRY_VILLAGER, listener.getX(), listener.getY() + listener.getHeight() + 0.3, listener.getZ(), 3, 0.3, 0.2, 0.3, 0.02);
				world.spawnParticles(ParticleTypes.ANGRY_VILLAGER, speaker.getX(), speaker.getY() + speaker.getHeight() + 0.3, speaker.getZ(), 3, 0.3, 0.2, 0.3, 0.02);
				world.playSound(null, listener.getBlockPos(), SoundEvents.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 1f, 0.9f);
				// the first gets the last word
				PENDING.add(new Pending(world, listener.getUuid(), speaker.getUuid(),
						new Chatter.Line(Chatter.Topic.MOOD, RANDOM.nextBoolean() ? "Hmph! Have it your way." : "I won't stand here and be insulted!", 0, SCRIPTED, 0),
						world.getTime() + 50));
				data.markDirty();
			}
			default -> {
			}
		}
		if (reply.how() > 0) {
			world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, listener.getX(), listener.getY() + listener.getHeight() + 0.3, listener.getZ(), 2, 0.3, 0.2, 0.3, 0.02);
		}
		if (turns > 0 && reply.how() > -2 && RANDOM.nextDouble() < 0.7) {
			// the talk goes on: one or the other brings up something else
			boolean swap = RANDOM.nextBoolean();
			VillagerEntity next = swap ? listener : speaker;
			VillagerEntity other = swap ? speaker : listener;
			VillagerProfile np = data.profileByEntity(next.getUuid());
			Chatter.Scene ns = np == null ? null : scene(world, data, next, np);
			Chatter.Line more = ns == null ? null : Chatter.pick(ns, RANDOM);
			if (more != null && !more.text().equals(line.text())) {
				QUIET_UNTIL.put(next.getUuid(), world.getTime() + 120);
				QUIET_UNTIL.put(other.getUuid(), world.getTime() + 120);
				PENDING.add(new Pending(world, next.getUuid(), other.getUuid(), more, world.getTime() + 50 + RANDOM.nextInt(20), turns - 1, true));
			}
		}
	}

	/** How the listener feels about what the line is about: the same subject among their own thoughts, or the person or leader named. */
	static float stance(Chatter.Scene listener, VillagerProfile p, WorldData data, Chatter.Line line) {
		if (line.subject() == null) {
			return 0;
		}
		if (line.subject().equals("leader") && listener.leaderOpinion() != null) {
			return listener.isLeader() ? 1 : Math.abs(listener.leaderOpinion()) < 15 ? 0 : Math.signum(listener.leaderOpinion());
		}
		for (Chatter.Line l : Chatter.lines(listener, new Random(0))) {
			if (line.subject().equals(l.subject()) && l.stance() != 0) {
				return l.stance();
			}
		}
		for (Relationship r : p.relationships.all().values()) {
			if (r.name.equals(line.subject())) {
				return Math.abs(r.affinity) < 20 ? 0 : Math.signum(r.affinity);
			}
		}
		return 0;
	}

	/** Says why they're off somewhere, when their duty changes and someone's there to hear. */
	public static void onDuty(ServerWorld world, VillagerEntity v, VillagerProfile p, Duties.Duty from, Duties.Duty to, @Nullable String wares) {
		if (from == to || !VillagersConfig.get().chatter || busy(world, v) || world.getClosestPlayer(v, HEAR) == null || RANDOM.nextDouble() > 0.6) {
			return;
		}
		WorldData data = WorldData.get(world.getServer());
		Chatter.Scene s = scene(world, data, v, p);
		if (s == null) {
			return;
		}
		String w = wares == null ? null : Speech.plural(VillagerHooks.itemName(wares));
		String text = Chatter.onDuty(to, s, w, world.getTimeOfDay(), RANDOM);
		if (text != null) {
			say(world, v, text);
		}
	}

	// ------------------------------------------------------------------ describing a villager

	/** The villager as {@link Chatter} sees them: their state, their village and what they know of others. */
	@Nullable
	public static Chatter.Scene scene(ServerWorld world, WorldData data, VillagerEntity v, VillagerProfile p) {
		Village home = data.village(p.villageId);
		if (home == null || p.personality == null) {
			return null;
		}
		CalendarInstant now = data.calendar.now();
		LifeStage stage = p.lifeStage(now).stage();
		boolean child = stage == LifeStage.CHILD || stage == LifeStage.TEENAGER || v.isBaby();
		Map<Need, Float> needs = new EnumMap<>(Need.class);
		for (Need n : Need.values()) {
			needs.put(n, p.needs.get(n));
		}
		List<Chatter.Recent> recent = new ArrayList<>();
		for (Memory m : p.memories.all()) {
			double days = now.seasonsSince(m.when) * now.seasonLength();
			if (days <= 10) {
				recent.add(new Chatter.Recent(m.type, m.subjectName, (int) days));
			}
		}
		List<Chatter.Person> people = new ArrayList<>();
		p.relationships.all().values().stream().filter(r -> !r.isPlayer()).sorted((x, y) -> Float.compare(Math.abs(y.affinity), Math.abs(x.affinity))).limit(4)
				.forEach(r -> people.add(new Chatter.Person(r.name, r.affinity, r.label(), false)));
		Society s = home.society;
		String id = p.profileId.toString();
		String leader = null;
		String title = "Leader";
		boolean isLeader = false;
		Float opinion = null;
		float legitimacy = 60;
		Map<String, Float> policies = new LinkedHashMap<>();
		List<Chatter.Matter> matters = new ArrayList<>();
		List<Chatter.Group> groups = new ArrayList<>();
		String homeFaith = p.faith;
		List<String> sayings = List.of();
		String greeting = null;
		String festival = null;
		if (s != null) {
			Governance g = s.governance;
			title = g.title();
			legitimacy = g.legitimacy;
			if (g.leader != null) {
				leader = g.leader.name;
				isLeader = g.leader.is(id);
				Relationship r = relationship(p, g.leader);
				opinion = r != null ? r.affinity : (legitimacy - 50) + (p.traits.contains(Trait.SCHEMER) ? -20 : 0);
			}
			for (Governance.Policy pol : Governance.Policy.values()) {
				policies.put(pol.displayName(), g.policy(pol));
			}
			for (Organization o : s.organizations) {
				if (o.active() && o.members.stream().anyMatch(r -> r.is(id))) {
					groups.add(new Chatter.Group(o.name, o.kind.displayName(), o.purpose, o.motto, o.leader != null && o.leader.is(id)));
				}
			}
			akru.villagers.world.Kingdom realm = home == null ? null : akru.villagers.world.Kingdoms.of(data.world, home.id);
			if (realm != null) {
				Village capital = data.village(realm.capital);
				// (the purpose is the capital; "leads" means this is the capital)
				groups.add(new Chatter.Group(realm.name, "Kingdom", capital == null ? "the capital" : capital.name, null, realm.capital == home.id));
			}
			for (Issue i : s.issues) {
				int side = 0;
				for (Chatter.Group gr : groups) {
					String key = s.organizations.stream().filter(o -> o.name.equals(gr.name())).map(o -> o.key).findFirst().orElse("");
					side += i.supporters.contains(key) ? 1 : i.opponents.contains(key) ? -1 : 0;
				}
				side += i.supporters.contains("family:" + p.familyName) ? 1 : i.opponents.contains("family:" + p.familyName) ? -1 : 0;
				if (side != 0) {
					matters.add(new Chatter.Matter(i.title, Integer.signum(side)));
				}
			}
			sayings = s.customs.sayings == null ? List.of() : s.customs.sayings;
			greeting = s.customs.greeting;
			Faith f = s.mainFaith();
			if (homeFaith == null && f != null) {
				homeFaith = f.name;
			}
			Festival fest = SocietyLife.festivalToday(data, p);
			festival = fest == null ? null : fest.name;
		}
		List<Chatter.Place> places = places(data, home, p, now);
		return new Chatter.Scene(p.displayName(), home.name, child, p.mood, p.moodReasons, needs, p.traits, (p.personality.get(Axis.WARMTH) + 1) / 2,
				(1 - p.personality.get(Axis.TEMPER)) / 2, (p.personality.get(Axis.CURIOSITY) + 1) / 2, profession(p.profession), recent, people, leader, title,
				isLeader, opinion, legitimacy, policies, matters, groups, places, home.building(BuildingKind.DOCK) != null, homeFaith, sayings, greeting,
				now.season().displayName(), world.isRaining(), festival, news(home.chronicle, 4), news(data.world.chronicle, 3));
	}

	/** The latest lines of a chronicle, without their dates: what people are talking about. */
	static List<String> news(List<String> chronicle, int n) {
		List<String> out = new ArrayList<>();
		for (int i = chronicle.size() - 1; i >= 0 && out.size() < n; i--) {
			String line = chronicle.get(i);
			int gap = line.indexOf("  ");
			String what = gap >= 0 && gap < 12 ? line.substring(gap + 2).trim() : line.trim();
			if (!what.isEmpty() && what.length() < 160) {
				out.add(what);
			}
		}
		return out;
	}

	@Nullable
	private static Relationship relationship(VillagerProfile p, Ref who) {
		if (who.id == null) {
			return null;
		}
		try {
			return p.relationships.get(UUID.fromString(who.id));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public static String profession(String id) {
		String s = id == null ? "" : id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		return s.equals("none") || s.equals("nitwit") ? "" : s;
	}

	/** The other villages they know of, and what they make of them. */
	static List<Chatter.Place> places(WorldData data, Village home, VillagerProfile p, CalendarInstant now) {
		List<Chatter.Place> out = new ArrayList<>();
		for (Village o : data.villages()) {
			if (o.id == home.id || !o.dimension.equals(home.dimension)) {
				continue;
			}
			Fact f = p.knowledge.get("place:village:" + o.id);
			akru.villagers.world.Edge e = data.world.edges.stream().filter(x -> (x.a == home.id && x.b == o.id || x.b == home.id && x.a == o.id) && x.known)
					.findFirst().orElse(null);
			if (f == null && e == null) {
				continue;
			}
			boolean visited = f != null && f.firsthand();
			int newsDays = f != null ? (int) (now.seasonsSince(f.learned()) * now.seasonLength()) : 99;
			double dx = o.center.getX() - home.center.getX();
			double dz = o.center.getZ() - home.center.getZ();
			String side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
			Society os = o.society;
			String faith = null;
			String leader = null;
			String leaderTitle = null;
			boolean oneFamily = false;
			String clash = null;
			if (os != null) {
				Faith of = os.mainFaith();
				faith = of == null ? null : of.name;
				if (os.governance.leader != null) {
					leader = os.governance.leader.name;
					leaderTitle = os.governance.title();
				}
				oneFamily = oneFamily(os);
				clash = clash(os, p);
			}
			boolean hungry = o.economy != null && o.economy.foodDays() < 3;
			int unhappy = 0;
			int counted = 0;
			for (UUID m : o.members) {
				VillagerProfile op = data.profile(m);
				if (op != null && op.isAlive()) {
					counted++;
					unhappy += op.unhappyDays > 2 ? 1 : 0;
				}
			}
			Relation rel = data.world.relation(home.id, o.id);
			String relation = rel == null || rel.status == Relation.Status.PEACE ? null : rel.status.displayName();
			out.add(new Chatter.Place(o.name, visited, newsDays, side, faith, o.building(BuildingKind.DOCK) != null, leader, leaderTitle, hungry,
					counted > 0 && unhappy * 2 > counted, oneFamily, clash, o.members.size() > home.members.size() + 3, relation));
		}
		// ruins of villages that are gone, near enough to be talked of
		for (akru.villagers.world.WorldState.Ruin r : data.world.ruins) {
			double dx = r.x - home.center.getX();
			double dz = r.z - home.center.getZ();
			if (!r.dimension.equals(home.dimension) || r.name.equals(home.name) || Math.hypot(dx, dz) > 400) {
				continue;
			}
			String side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
			out.add(new Chatter.Place(r.name, false, 99, side, null, false, null, null, false, false, false, null, false, "ruin:" + r.fate));
		}
		return out;
	}

	/** One family holds most of the village's offices and businesses. */
	static boolean oneFamily(Society s) {
		Map<String, Integer> families = new HashMap<>();
		int posts = 0;
		List<Ref> holders = new ArrayList<>();
		if (s.governance.leader != null) {
			holders.add(s.governance.leader);
		}
		holders.addAll(s.governance.council);
		for (Establishment e : s.establishments) {
			if (e.open() && e.keeper != null) {
				holders.add(e.keeper);
			}
		}
		for (Ref r : holders) {
			if (r.name == null || !r.name.contains(" ")) {
				continue;
			}
			posts++;
			families.merge(r.name.substring(r.name.lastIndexOf(' ') + 1), 1, Integer::sum);
		}
		return posts >= 4 && families.values().stream().mapToInt(Integer::intValue).max().orElse(0) * 10 >= posts * 6;
	}

	/** What about another village's rule goes against this villager's nature, or null. */
	@Nullable
	static String clash(Society s, VillagerProfile p) {
		Governance g = s.governance;
		if (g.type == GovernmentType.STRONGMAN && (p.traits.contains(Trait.HONEST) || p.personality.get(Axis.BOLDNESS) < 0)) {
			return "they rule by fear there";
		}
		if (g.policy(Governance.Policy.TAXES) > 65 && p.traits.contains(Trait.GREEDY)) {
			return "they tax their people into the ground";
		}
		if (g.policy(Governance.Policy.OUTSIDERS) < 30 && (p.traits.contains(Trait.WANDERER) || p.personality.get(Axis.WARMTH) > 0.4)) {
			return "they turn travellers away at the gate";
		}
		if (g.policy(Governance.Policy.FESTIVALS) < 25 && p.traits.contains(Trait.PIOUS)) {
			return "they've done away with the holy days";
		}
		if (g.policy(Governance.Policy.DEFENCE) < 25 && p.traits.contains(Trait.COWARD)) {
			return "they've no one on the walls at all";
		}
		if (g.type == GovernmentType.THEOCRACY && p.personality.get(Axis.CURIOSITY) > 0.5) {
			return "the priests decide everything there";
		}
		if (g.legitimacy < 30) {
			return "half the village wants them gone";
		}
		return null;
	}
}
