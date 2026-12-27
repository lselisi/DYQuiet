package io.lselisi.dyquiet.rules;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Policy for the server-provided unread counters. Kept separate from hooks so the
 * arithmetic can be tested without Android. Values are never persisted.
 */
public final class UnreadRules {
    /** Original unread comments in the merged interaction centre. */
    public static final int COMMENTS = 44;
    /** People who followed me. */
    private static final Set<Integer> FOLLOW = set(401);
    /** Interaction totals which include likes/favourites as well as comments. */
    private static final Set<Integer> INTERACTION = set(
            434, 436, 456, 457, 487, 567, 660, 1200, 1206);
    private static final Map<Integer, Integer> RAW = new ConcurrentHashMap<>();

    private UnreadRules() {}

    private static Set<Integer> set(Integer... values) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));
    }

    public static boolean isInteraction(int group) {
        return INTERACTION.contains(group);
    }

    /** Cache a raw number supplied by Douyin. Called for both pushes and reads. */
    public static void recordRaw(int group, int value) {
        RAW.put(group, value);
    }

    public static int raw(int group) {
        Integer value = RAW.get(group);
        return value == null ? 0 : value;
    }

    /** Forget one cached raw value, used when a read fails and policy must fail open. */
    public static void forget(int group) {
        RAW.remove(group);
    }

    /** Clear all cached raw values when Douyin replaces its counter store. */
    public static void clear() {
        RAW.clear();
    }

    /**
     * Returns the number Douyin should expose for {@code group}. A like/favourite
     * never creates a counter of its own here; allowed comment unread stays intact.
     */
    public static int adjust(int group, int raw) {
        if (raw <= 0) return raw;
        if (FOLLOW.contains(group)) return 0;
        if (INTERACTION.contains(group)) {
            Integer comments = RAW.get(COMMENTS);
            if (comments == null || comments < 0) return raw;
            return Math.min(raw, comments);
        }
        return raw;
    }

    /** Defensive copy for tests/diagnostics only. */
    public static Map<Integer, Integer> snapshot() {
        return new HashMap<>(RAW);
    }
}
