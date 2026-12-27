package io.lselisi.dyquiet.core;

import io.lselisi.dyquiet.rules.DyQuietRules;

import java.util.ArrayList;
import java.util.List;

/** Pure list transformation; no Android or framework types, easy to unit test. */
public final class NoticeFilter {
    private NoticeFilter() {}

    public static boolean shouldHide(Object notice) {
        return DyQuietRules.suppressesNotice(NoticeAccess.typeOf(notice));
    }

    /**
     * Returns the original list when nothing needs hiding, otherwise a new list.
     * The input list is never mutated.
     */
    public static List<Object> filter(List<?> source) {
        if (source == null || source.isEmpty()) return null;
        int firstRemoved = -1;
        int size = source.size();
        for (int i = 0; i < size; i++) {
            if (shouldHide(source.get(i))) {
                firstRemoved = i;
                break;
            }
        }
        if (firstRemoved < 0) {
            @SuppressWarnings("unchecked")
            List<Object> same = (List<Object>) (List<?>) source;
            return same;
        }
        List<Object> kept = new ArrayList<>(size - 1);
        for (int i = 0; i < size; i++) {
            Object notice = source.get(i);
            if (!shouldHide(notice)) kept.add(notice);
        }
        return kept;
    }
}
