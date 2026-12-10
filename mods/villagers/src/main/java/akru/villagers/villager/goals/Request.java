package akru.villagers.villager.goals;

import akru.villagers.core.calendar.CalendarInstant;
import akru.villagers.villager.VillagerProfile;
import net.minecraft.nbt.NbtCompound;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Something a villager asks players for, to help with a life goal ("I need 10 iron to finish my forge"). */
public final class Request {
	public final LifeGoal goal;
	public final String itemId;
	public final int count;
	public final String reason;
	public final int rewardEmeralds;
	public final CalendarInstant created;
	/** Only this player can fulfil it (e.g. an apology), or null for anyone. */
	@Nullable
	public final UUID onlyFrom;
	public int delivered;

	/** Requests nobody fulfils lapse after this long. */
	public static final double EXPIRES_AFTER_SEASONS = 1.0;

	public Request(LifeGoal goal, String itemId, int count, String reason, int rewardEmeralds, CalendarInstant created, @Nullable UUID onlyFrom) {
		this.goal = goal;
		this.itemId = itemId;
		this.count = count;
		this.reason = reason;
		this.rewardEmeralds = rewardEmeralds;
		this.created = created;
		this.onlyFrom = onlyFrom;
	}

	public int remaining() {
		return Math.max(0, count - delivered);
	}

	public boolean isComplete() {
		return delivered >= count;
	}

	public boolean isExpired(CalendarInstant now) {
		return now.seasonsSince(created) >= EXPIRES_AFTER_SEASONS;
	}

	/** Accept up to {@code offered} items; returns how many were taken. */
	public int deliver(int offered) {
		int taken = Math.min(offered, remaining());
		delivered += taken;
		return taken;
	}

	public NbtCompound toNbt() {
		NbtCompound t = new NbtCompound();
		t.putString("goal", goal.name());
		t.putString("item", itemId);
		t.putInt("count", count);
		t.putString("reason", reason);
		t.putInt("reward", rewardEmeralds);
		t.put("created", VillagerProfile.instantToNbt(created));
		if (onlyFrom != null) {
			t.putUuid("onlyFrom", onlyFrom);
		}
		t.putInt("delivered", delivered);
		return t;
	}

	@Nullable
	public static Request fromNbt(NbtCompound t) {
		try {
			Request r = new Request(LifeGoal.valueOf(t.getString("goal")), t.getString("item"), t.getInt("count"), t.getString("reason"),
					t.getInt("reward"), VillagerProfile.instantFromNbt(t.getCompound("created")), t.containsUuid("onlyFrom") ? t.getUuid("onlyFrom") : null);
			r.delivered = t.getInt("delivered");
			return r;
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
