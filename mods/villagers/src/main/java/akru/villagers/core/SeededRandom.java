package akru.villagers.core;

import java.util.Random;
import java.util.UUID;

/**
 * Deterministic randomness: the same world seed + subject + purpose always gives the same results,
 * so generated names, traits etc. are reproducible (useful for tests and bug reports).
 */
public final class SeededRandom {
	private SeededRandom() {
	}

	public static Random of(long worldSeed, UUID subject, String purpose) {
		long h = worldSeed;
		h = mix(h ^ subject.getMostSignificantBits());
		h = mix(h ^ subject.getLeastSignificantBits());
		h = mix(h ^ purpose.hashCode());
		return new Random(h);
	}

	public static Random of(long worldSeed, long subject, String purpose) {
		return new Random(mix(mix(worldSeed ^ subject) ^ purpose.hashCode()));
	}

	/** SplitMix64 finaliser. */
	private static long mix(long z) {
		z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
		z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
		return z ^ (z >>> 31);
	}
}
