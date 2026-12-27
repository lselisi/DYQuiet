package io.lselisi.dyquiet.rules;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The single place that defines what DYQuiet hides.
 *
 * <p>Only explicitly listed notification types are removed. Unknown types are kept:
 * a Douyin update may add a harmless new notification, but it must never silently turn
 * into a reason to hide comments, replies, mentions or private messages.</p>
 */
public final class DyQuietRules {
    private DyQuietRules() {}

    /*
     * Verified against Douyin 41.6.0 on the target device:
     *   31  = comment / reply / reply-to-comment / comment mention. MUST stay visible.
     *   33  = new follower.
     *   41  = like on a work, comment or danmaku (including fan and merged likes).
     *   458 = favourite / collect of a work (including merged favourites).
     * Other social notifications such as @ and visitors are intentionally not listed.
     */
    private static final List<NoticeRule> NOTICE_RULES = Collections.unmodifiableList(Arrays.asList(
            new NoticeRule(33, "follow"),
            new NoticeRule(41, "like"),
            new NoticeRule(458, "favourite")
    ));

    private static final Set<Integer> SUPPRESSED_TYPES;

    static {
        Set<Integer> types = new HashSet<>();
        for (NoticeRule rule : NOTICE_RULES) {
            types.add(rule.type);
        }
        SUPPRESSED_TYPES = Collections.unmodifiableSet(types);
    }

    /** Rules for social-notice rows and unread-count contributions. */
    public static List<NoticeRule> noticeRules() {
        return NOTICE_RULES;
    }

    public static boolean suppressesNotice(int type) {
        return SUPPRESSED_TYPES.contains(type);
    }
}
