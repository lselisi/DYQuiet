package io.lselisi.dyquiet.rules;

/**
 * One suppression rule for social notifications.
 *
 * <p>Rules are deliberately small and data-driven. To cover a new notification, add a
 * rule to {@link DyQuietRules#noticeRules()} instead of adding another hook or patching
 * the filtering logic.</p>
 */
public final class NoticeRule {
    public final int type;
    public final String id;

    public NoticeRule(int type, String id) {
        this.type = type;
        this.id = id;
    }
}
