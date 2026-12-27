package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.NoticeFilter;
import io.lselisi.dyquiet.util.Diag;

import java.util.List;

/** Removes hidden notifications before Douyin's message-list adapter receives them. */
public final class NoticeListFeature {
    private static final String ADAPTER =
            "com.ss.android.ugc.aweme.socialnotice.view.adapter.NotificationAdapterV2";

    private NoticeListFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        XposedInterface.Hooker listHook = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                String site = chain.getExecutable().getName();
                Object argument = chain.getArg(0);
                if (!(argument instanceof List)) return chain.proceed();
                try {
                    List<?> original = (List<?>) argument;
                    List<Object> filtered = NoticeFilter.filter(original);
                    Diag.verbose("list " + site + ": " + original.size() + " -> "
                            + (filtered == null ? 0 : filtered.size()));
                    if (filtered == original) return chain.proceed();
                    Object[] arguments = chain.getArgs().toArray();
                    arguments[0] = filtered;
                    return chain.proceed(arguments);
                } catch (Throwable error) {
                    Diag.warn("list: failed, keeping original: " + error);
                    return chain.proceed();
                }
            }
        };
        support.intercept(loader, ADAPTER, "setData", 1, listHook);
        support.intercept(loader, ADAPTER, "LJLL", 1, listHook);
    }
}
