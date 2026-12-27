package io.lselisi.dyquiet.rules;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure policy for pushes. Structured server categories are authoritative; the
 * rendered-text check is only a conservative fallback for an older-push path
 * which carries no category. Unknown input is always allowed through.
 */
public final class PushRules {
    private static final Set<String> HIDDEN_AGGREGATES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "follow", "followback", "follow_back", "follow_approve",
                    "favorite", "favourite", "favorites", "favourites",
                    "collect", "collection"
            )));

    private static final String HIDDEN_EVENT =
            "(?:关注了你|回关了你|(?:赞了|收藏了)你的"
                    + "(?:作品|视频|图文|评论|弹幕|日常|照片|合集|动态|笔记|内容|直播|主页))";
    // A complete title may naturally begin with a display name or a merged count.
    private static final Pattern TITLE = Pattern.compile(
            "^(?:抖音\\s*)?[^:：\\n]{0,48}?(?:等\\s*\\d+\\s*人\\s*)?" + HIDDEN_EVENT + "$");
    // A body line is accepted only if the event itself starts the line. In particular,
    // "我赞了你的视频" / "回复: ..." in a private chat or comment is not an event suffix.
    private static final Pattern BODY = Pattern.compile(
            "^(?:等\\s*\\d+\\s*人\\s*)?" + HIDDEN_EVENT + "$");

    private PushRules() {}

    /** Checks a server-provided aggregate category such as {@code digg} or {@code follow}. */
    public static boolean suppressesAggregate(String value) {
        if (value == null) return false;
        String type = value.trim().toLowerCase(Locale.ROOT);
        if (type.isEmpty()) return false;
        // Server uses digg and a few digg_* variants for likes on works/comments/danmaku.
        if (type.equals("digg") || type.startsWith("digg_")) return true;
        return HIDDEN_AGGREGATES.contains(type);
    }

    /** True only when the structured category is missing and the rendered text is unambiguous. */
    public static boolean suppressesRendered(String title, String text) {
        return TITLE.matcher(normalize(title)).matches() || BODY.matcher(normalize(text)).matches();
    }

    /**
     * Decides a push from its structured categories first. Any allowed or unknown
     * category keeps the whole push: a merged like+comment payload must never hide
     * the comment. Only a non-empty set made solely of hidden categories suppresses.
     * Rendered-text matching is the fallback only when no category was found.
     */
    public static boolean shouldSuppress(Collection<String> categories, String title, String text) {
        if (categories != null && !categories.isEmpty()) {
            for (String category : categories) {
                if (!suppressesAggregate(category)) return false;
            }
            return true;
        }
        return suppressesRendered(title, text);
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return value.replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }
}
