package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.rules.UnreadRules;
import io.lselisi.dyquiet.util.Diag;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/**
 * Adjusts Douyin's original per-group unread numbers before the UI reads them.
 *
 * <p>Follow notices are dropped to zero. Interaction counters keep the original
 * comment count (group 44) and discard likes/favourites. Nothing is written back
 * to storage: numbers are derived on read, so a redelivered server count can
 * never stay stuck below its real value.</p>
 */
public final class NoticeCountFeature {
    private static final String STORE = "X.1I85";
    private static final ThreadLocal<Boolean> READING_COMMENTS = new ThreadLocal<>();
    private static final Object STORE_LOCK = new Object();
    private static WeakReference<Object> lastStore = new WeakReference<>(null);

    private NoticeCountFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        /* Cache raw values observed on reads and writes for the current store. */
        final XposedInterface.Hooker storeWrite = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                trackStore(chain.getThisObject());
                int group = ((Number) chain.getArg(0)).intValue();
                int value = ((Number) chain.getArg(1)).intValue();
                UnreadRules.recordRaw(group, value);
                return chain.proceed();
            }
        };
        final XposedInterface.Hooker storeGet = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object store = chain.getThisObject();
                trackStore(store);
                Object result = chain.proceed();
                if (!(result instanceof Number)) return result;
                int group = ((Number) chain.getArg(0)).intValue();
                int raw = ((Number) result).intValue();
                UnreadRules.recordRaw(group, raw);
                if (UnreadRules.isInteraction(group)) {
                    if (Boolean.TRUE.equals(READING_COMMENTS.get())) {
                        return result;
                    }
                    readComments(store);
                }
                int adjusted = UnreadRules.adjust(group, raw);
                if (Diag.VERBOSE && raw != 0
                        && (adjusted != raw || UnreadRules.isInteraction(group))) {
                    Diag.verbose("count g=" + group + " raw=" + raw + " shown=" + adjusted
                            + " comments=" + UnreadRules.raw(UnreadRules.COMMENTS));
                }
                return raw == adjusted ? result : Integer.valueOf(adjusted);
            }
        };
        final XposedInterface.Hooker total = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object result = chain.proceed();
                if (Diag.VERBOSE && result instanceof Number) {
                    Diag.verbose("total shown=" + result);
                }
                return result;
            }
        };
        support.intercept(loader, STORE, "LIZIZ", 2, storeWrite);
        support.intercept(loader, STORE, "LIZ", 1, storeGet);
        support.intercept(loader, "X.1I1u", "LJFF", 0, total);
    }

    /**
     * Read the real comment counter before an interaction counter is adjusted.
     * The interaction read may arrive before the comment write, so the cached
     * value cannot be trusted to tell "no comments" from "not received yet".
     */
    private static void readComments(Object store) {
        READING_COMMENTS.set(Boolean.TRUE);
        try {
            Method method = store.getClass().getDeclaredMethod("LIZ", int.class);
            method.setAccessible(true);
            Object value = method.invoke(store, UnreadRules.COMMENTS);
            if (value instanceof Number) {
                int comments = ((Number) value).intValue();
                UnreadRules.recordRaw(UnreadRules.COMMENTS, comments);
            } else {
                UnreadRules.forget(UnreadRules.COMMENTS);
            }
        } catch (Throwable ignored) {
            UnreadRules.forget(UnreadRules.COMMENTS);
        } finally {
            READING_COMMENTS.remove();
        }
    }

    private static void trackStore(Object store) {
        if (store == null) return;
        synchronized (STORE_LOCK) {
            if (lastStore.get() == store) return;
            UnreadRules.clear();
            lastStore = new WeakReference<>(store);
        }
    }
}
