package io.lselisi.dyquiet.core;

import io.lselisi.dyquiet.rules.DyQuietRules;
import io.lselisi.dyquiet.rules.PushRules;
import io.lselisi.dyquiet.rules.UnreadRules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Dependency-free JVM regression tests for the two pure rule engines. */
public final class DyQuietCoreTest {
    public static final class FakeNotice {
        public int type;
        public boolean hasRead;
        public int[] groups;

        FakeNotice(int type, boolean hasRead, int... groups) {
            this.type = type;
            this.hasRead = hasRead;
            this.groups = groups;
        }

        @Override
        public String toString() {
            return "Notice(" + type + ")";
        }
    }

    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static FakeNotice notice(int type, boolean hasRead, int... groups) {
        return new FakeNotice(type, hasRead, groups);
    }

    private static void rulesAreExplicit() {
        check(DyQuietRules.noticeRules().size() == 3, "three built-in row rules");
        check(!DyQuietRules.suppressesNotice(31), "comments, replies and @ notices are never hidden");
        check(!DyQuietRules.suppressesNotice(999), "unknown notices fail open");
        for (int suppressed : new int[]{33, 41, 458}) {
            check(DyQuietRules.suppressesNotice(suppressed), "expected rule for " + suppressed);
        }
    }

    private static void filterIsNonDestructive() {
        FakeNotice comment = notice(31, true, 456);
        FakeNotice reply = notice(31, true, 457);
        FakeNotice unknown = notice(999, true, 1206);
        List<Object> input = new ArrayList<Object>(Arrays.<Object>asList(comment, reply, unknown));
        List<Object> snapshot = new ArrayList<>(input);

        List<Object> result = NoticeFilter.filter(input);
        check(result == input, "same list instance returned when nothing is removed");
        check(result.equals(snapshot), "input is untouched");
    }

    private static void filterRemovesOnlyConfiguredRows() {
        FakeNotice comment = notice(31, false, 456, 660);
        FakeNotice reply = notice(31, true, 456);
        FakeNotice like = notice(41, false, 456, 457);
        FakeNotice follow = notice(33, false, 401);
        FakeNotice favorite = notice(458, true, 434);
        FakeNotice unknown = notice(999, true, 1206);
        FakeNotice nullNotice = null;
        List<Object> input = new ArrayList<Object>(
                Arrays.<Object>asList(comment, like, follow, reply, favorite, unknown, nullNotice));

        List<Object> result = NoticeFilter.filter(input);
        check(result != input, "changed list is a new instance");
        check(result.size() == 4, "three rows removed, null kept");
        check(result.get(0) == comment && result.get(1) == reply, "comment and reply kept in order");
        check(result.get(2) == unknown && result.get(3) == null, "unknown and null entries kept");
        check(input.size() == 7 && input.get(0) == comment, "original list not mutated");
        check(NoticeFilter.filter(new ArrayList<Object>()) == null, "empty source maps to null");
        check(NoticeFilter.filter(null) == null, "null source maps to null");
    }

    private static void resetCounters() {
        for (int group : new int[]{44, 401, 434, 436, 456, 457, 487, 567, 660, 1200, 1206, 999}) {
            UnreadRules.recordRaw(group, 0);
        }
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
    }

    private static void counterCacheIsDefensive() {
        resetCounters();
        UnreadRules.recordRaw(456, 17);
        check(UnreadRules.raw(456) == 17, "last raw value is observable");
        Map<Integer, Integer> copy = UnreadRules.snapshot();
        copy.put(456, 999);
        check(UnreadRules.raw(456) == 17, "caller cannot mutate internal cache");
        check(UnreadRules.raw(999) == 0, "unknown cached group defaults to zero");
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

    public static void main(String[] args) {
        rulesAreExplicit();
        filterIsNonDestructive();
        filterRemovesOnlyConfiguredRows();
        followCountersAreAlwaysHidden();
        interactionCountersFollowCommentFloor();
        counterCacheIsDefensive();
        pushCategoriesUseStructuredRules();
        pushTextFallbackIsConservative();
        System.out.println("DyQuietCoreTest: " + checks + " checks passed");
    }
}
