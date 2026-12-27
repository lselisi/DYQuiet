package io.lselisi.dyquiet.core;

import java.lang.reflect.Field;
import java.util.Collection;

/** Small reflection boundary around Douyin's BaseNotice model. */
public final class NoticeAccess {
    private NoticeAccess() {}

    /** Reads a field from the notice hierarchy without coupling rules to obfuscated classes. */
    public static Object field(Object target, String name) {
        if (target == null) return null;
        Class<?> owner = target.getClass();
        while (owner != null) {
            try {
                Field field = owner.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
                owner = owner.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    public static int typeOf(Object notice) {
        if (notice == null) return Integer.MIN_VALUE;
        try {
            Field field = notice.getClass().getField("type");
            return field.getInt(notice);
        } catch (Throwable ignored) {
            return Integer.MIN_VALUE;
        }
    }

    /** True only when Douyin explicitly marks the notice as unread. */
    public static boolean isUnread(Object notice) {
        if (notice == null) return false;
        try {
            Field field = notice.getClass().getField("hasRead");
            return !field.getBoolean(notice);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Adds every count group to which this notice contributes. */
    public static void collectGroups(Object notice, Collection<Integer> out) {
        if (notice == null) return;
        try {
            Field field = notice.getClass().getField("groups");
            Object value = field.get(notice);
            if (value instanceof int[]) {
                for (int group : (int[]) value) out.add(group);
            } else if (value instanceof long[]) {
                for (long group : (long[]) value) out.add((int) group);
            } else if (value instanceof Integer[]) {
                for (Integer group : (Integer[]) value) if (group != null) out.add(group);
            } else if (value instanceof Collection) {
                for (Object group : (Collection<?>) value) {
                    if (group instanceof Number) out.add(((Number) group).intValue());
                }
            }
        } catch (Throwable ignored) {
            // A missing count-group field must not affect row filtering.
        }
    }
}
