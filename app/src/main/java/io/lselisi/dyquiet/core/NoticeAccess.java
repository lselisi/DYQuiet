package io.lselisi.dyquiet.core;

import java.lang.reflect.Field;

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

}
