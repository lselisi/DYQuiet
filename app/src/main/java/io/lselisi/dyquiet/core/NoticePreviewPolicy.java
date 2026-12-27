package io.lselisi.dyquiet.core;

import io.lselisi.dyquiet.rules.DyQuietRules;

/**
 * Chooses the subtitle of the aggregated interaction row without copying text
 * from a hidden notice. Keeps only the latest preview that was safe to display.
 */
public final class NoticePreviewPolicy {
    public static final String FALLBACK = "查看评论与回复";

    private NoticePreviewPolicy() {}

    public static boolean canDisplay(int noticeType, boolean hasNotice) {
        return hasNotice && noticeType != Integer.MIN_VALUE
                && !DyQuietRules.suppressesNotice(noticeType);
    }

    /** Returns the text to show and updates {@code lastVisible} when appropriate. */
    public static String choose(boolean hasNotice, int noticeType, String rendered,
                                String lastVisible) {
        if (canDisplay(noticeType, hasNotice)) {
            if (rendered != null && !rendered.trim().isEmpty()) return rendered;
        }
        if (lastVisible != null && !lastVisible.trim().isEmpty()) return lastVisible;
        return FALLBACK;
    }
}
