package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.rules.UnreadRules;
import io.lselisi.dyquiet.util.Diag;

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

    private NoticeCountFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        /* Cache raw values from server pushes. The map is replaced atomically as a
         * whole below; it is only used to look up the comment counter on reads. */
        final XposedInterface.Hooker storeWrite = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                int group = ((Number) chain.getArg(0)).intValue();
                int value = ((Number) chain.getArg(1)).intValue();
                UnreadRules.recordRaw(group, value);
                return chain.proceed();
            }
        };
        final XposedInterface.Hooker storeGet = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object result = chain.proceed();
                if (!(result instanceof Number)) return result;
                int group = ((Number) chain.getArg(0)).intValue();
                int raw = ((Number) result).intValue();
                UnreadRules.recordRaw(group, raw);
                int adjusted = UnreadRules.adjust(group, raw);
                if (Diag.VERBOSE && raw != 0 && (adjusted != raw || UnreadRules.isInteraction(group))) {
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
}
