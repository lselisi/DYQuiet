package io.lselisi.dyquiet.core;

import io.lselisi.dyquiet.rules.DyQuietRules;
import io.lselisi.dyquiet.rules.PushRules;
import io.lselisi.dyquiet.rules.UnreadRules;

import java.util.Map;
import java.util.Arrays;
import java.util.Collections;

/** Dependency-free JVM regression tests for the pure rules and presentation policies. */
public final class DyQuietCoreTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static void rulesAreExplicit() {
        check(DyQuietRules.noticeRules().size() == 3, "three built-in row rules");
        check(!DyQuietRules.suppressesNotice(31), "comments, replies and @ notices are never hidden");
        check(!DyQuietRules.suppressesNotice(999), "unknown notices fail open");
        for (int suppressed : new int[]{33, 41, 458}) {
            check(DyQuietRules.suppressesNotice(suppressed), "expected rule for " + suppressed);
        }
    }

    private static void previewShowsAllowedNotice() {
        String nativeText = "小明 评论了你的图文";
        check(NoticePreviewPolicy.choose(true, 31, nativeText, null).equals(nativeText),
                "comment preview stays native");
        String unknownText = "小明 访问了你的主页";
        check(NoticePreviewPolicy.choose(true, 999, unknownText, null).equals(unknownText),
                "unknown visible preview fails open");
        check(NoticePreviewPolicy.choose(true, 31, "   ", null).equals(NoticePreviewPolicy.FALLBACK),
                "blank native preview gets a visible fallback");
    }

    private static void previewNeverLeaksHiddenNotice() {
        String oldComment = "小明 评论了你的图文";
        for (int hidden : new int[]{33, 41, 458}) {
            check(NoticePreviewPolicy.choose(true, hidden, "小红 赞了你的图文", null)
                            .equals(NoticePreviewPolicy.FALLBACK),
                    "new hidden notice must not supply preview text: " + hidden);
            check(NoticePreviewPolicy.choose(true, hidden, "小红 赞了你的图文", oldComment)
                            .equals(oldComment),
                    "last allowed preview survives hidden notice: " + hidden);
        }
        check(NoticePreviewPolicy.choose(false, Integer.MIN_VALUE, "cached hidden text", null)
                        .equals(NoticePreviewPolicy.FALLBACK),
                "native cache without a visible notice is not trusted");
        check(NoticePreviewPolicy.choose(false, Integer.MIN_VALUE, "cached hidden text", oldComment)
                        .equals(oldComment),
                "only our last allowed preview is retained");
        check(!NoticePreviewPolicy.canDisplay(Integer.MIN_VALUE, true),
                "missing model type fails closed for preview");
    }

    private static void resetCounters() {
        UnreadRules.clear();
    }

    private static void followCountersAreAlwaysHidden() {
        resetCounters();
        UnreadRules.recordRaw(401, 80);
        check(UnreadRules.adjust(401, 80) == 0, "follow aggregation goes to zero");
        check(UnreadRules.adjust(401, 1) == 0, "single follow also goes to zero");
        check(UnreadRules.adjust(999, 7) == 7, "unrelated and unknown counters stay raw");
        check(UnreadRules.adjust(999, 0) == 0 && UnreadRules.adjust(999, -1) == -1,
                "non-positive raw values pass through");
    }

    private static void interactionCountersFollowCommentFloor() {
        resetCounters();
        UnreadRules.recordRaw(44, 1);
        for (int group : new int[]{434, 436, 456, 457, 487, 567, 660, 1200, 1206}) {
            check(UnreadRules.adjust(group, 60) == 1, "interaction alias keeps comment count: " + group);
            check(UnreadRules.adjust(group, 1) == 1, "never lower than available comments: " + group);
        }
        check(UnreadRules.adjust(44, 1) == 1, "comment counter itself is untouched");
        UnreadRules.recordRaw(44, 3);
        check(UnreadRules.adjust(456, 100) == 3, "all three unread comments survive an arbitrary like backlog");
        check(UnreadRules.adjust(456, 2) == 2, "raw total below comment count is respected");
        UnreadRules.recordRaw(44, 0);
        check(UnreadRules.adjust(456, 9) == 0, "only hidden interactions -> zero");
        check(UnreadRules.adjust(456, 0) == 0, "zero stays zero");
        UnreadRules.clear();
        check(UnreadRules.adjust(456, 60) == 60, "unknown comment counter fails open");
        UnreadRules.recordRaw(44, -1);
        check(UnreadRules.adjust(456, 60) == 60, "negative comment counter fails open");
    }

    private static void counterCacheIsDefensive() {
        resetCounters();
        UnreadRules.recordRaw(456, 17);
        check(UnreadRules.raw(456) == 17, "last raw value is observable");
        Map<Integer, Integer> copy = UnreadRules.snapshot();
        copy.put(456, 999);
        check(UnreadRules.raw(456) == 17, "caller cannot mutate internal cache");
        check(UnreadRules.raw(999) == 0, "unknown cached group defaults to zero");
        UnreadRules.clear();
        check(UnreadRules.snapshot().isEmpty(), "store replacement clears cached counts");
        check(UnreadRules.adjust(456, 60) == 60, "cleared comment counter fails open");
    }

    private static void pushCategoriesUseStructuredRules() {
        for (String hidden : new String[]{"digg", "digg_mention", "digg_recommend", "follow",
                "followback", "follow_back", "favourite", "favorite", "collect"}) {
            check(PushRules.suppressesAggregate(hidden), "hidden push type: " + hidden);
        }
        for (String kept : new String[]{"comment", "comment_reply", "comment_at", "mention",
                "at", "friend", "chat", "private_message", "publish", "normal_notice_type", "", null}) {
            check(!PushRules.suppressesAggregate(kept), "kept push type: " + kept);
        }
    }

    private static void pushTextFallbackIsConservative() {
        String[][] hidden = {
                {"张三关注了你", ""}, {"张三 等 2 人 关注了你", "关注了你"},
                {"张三", "赞了你的图文"}, {"等 3 人", "赞了你的评论"},
                {"张三赞了你的弹幕", ""}, {"张三", "收藏了你的图文"}
        };
        for (String[] sample : hidden) {
            check(PushRules.suppressesRendered(sample[0], sample[1]), "hidden rendered push: " + sample[0]);
        }
        String[][] kept = {
                {"张三 评论了你", "我赞了你的视频"}, {"张三", "我关注了你"},
                {"张三", "我收藏了你的图文"}, {"张三", "回复: 赞了你的视频"},
                {"张三 评论了你", "赞了你的视频真好看"}, {"张三", "回复了你的评论"},
                {"张三", "赞了你的视频" + "很" + "好看"}, {"", ""}
        };
        for (String[] sample : kept) {
            check(!PushRules.suppressesRendered(sample[0], sample[1]), "kept rendered push: " + sample[0]);
        }
    }

    private static void pushMixedCategoriesKeepAllowedEvents() {
        check(!PushRules.shouldSuppress(Arrays.asList("digg", "comment"), "", ""),
                "mixed like+comment push is kept");
        check(!PushRules.shouldSuppress(Arrays.asList("digg", "follow", "comment_reply"), "", ""),
                "any allowed category keeps the whole push");
        check(PushRules.shouldSuppress(Arrays.asList("digg", "follow", "favourite"), "", ""),
                "all-hidden category set is suppressed");
        check(PushRules.shouldSuppress(Collections.singletonList("digg"), "张三 评论了你", "评论"),
                "structured category is authoritative over rendered text");
        check(!PushRules.shouldSuppress(Arrays.asList("digg", "unknown_new_type"), "", ""),
                "unknown category fails open");
        check(PushRules.shouldSuppress(Collections.emptyList(), "张三关注了你", ""),
                "absent category uses conservative rendered fallback");
        check(!PushRules.shouldSuppress(Arrays.asList("comment", null, ""), "", ""),
                "blank or unknown categories fail open");
    }

    public static void main(String[] args) {
        rulesAreExplicit();
        previewShowsAllowedNotice();
        previewNeverLeaksHiddenNotice();
        followCountersAreAlwaysHidden();
        interactionCountersFollowCommentFloor();
        counterCacheIsDefensive();
        pushCategoriesUseStructuredRules();
        pushTextFallbackIsConservative();
        pushMixedCategoriesKeepAllowedEvents();
        System.out.println("DyQuietCoreTest: " + checks + " checks passed");
    }
}
