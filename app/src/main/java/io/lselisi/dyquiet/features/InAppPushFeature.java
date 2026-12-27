package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.NoticeAccess;
import io.lselisi.dyquiet.core.PushCategoryExtractor;
import io.lselisi.dyquiet.rules.PushRules;
import io.lselisi.dyquiet.util.Diag;

import java.util.HashSet;
import java.util.Set;

/**
 * Stops suppressed social events at the in-app push entry. The server sends a raw
 * JSON extra alongside the rendered push; its aggr_notice_type is the same kind of
 * structured signal used by the notification list, not a guess based on copy.
 */
public final class InAppPushFeature {
    private static final String HANDLER =
            "com.ss.android.ugc.aweme.socialnotice.innerpush.SocialInteractionInnerPushHandler";

    private InAppPushFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        XposedInterface.Hooker gate = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                try {
                    Object push = chain.getArg(0);
                    Decision decision = inspect(push);
                    if (decision.suppress) {
                        Diag.verbose("push in-app withheld: " + decision.reason);
                        return null;
                    }
                } catch (Throwable error) {
                    // Unknown or reshaped payloads fail open, never hiding normal pushes.
                    Diag.warn("push in-app: failed open: " + error);
                }
                return chain.proceed();
            }
        };
        support.intercept(loader, HANDLER, "receiveInnerPush", 2, gate);
        support.intercept(loader, HANDLER, "showInnerPush", 1, gate);
        support.intercept(loader, HANDLER, "showAssembleInnerPush", 1, new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                try {
                    Object value = chain.getArg(0);
                    if (value instanceof java.util.List) {
                        java.util.List<?> messages = (java.util.List<?>) value;
                        java.util.ArrayList<Object> allowed = new java.util.ArrayList<>();
                        for (Object message : messages) {
                            if (!inspect(message).suppress) allowed.add(message);
                        }
                        if (allowed.isEmpty()) {
                            if (!messages.isEmpty()) Diag.verbose("push in-app aggregated batch withheld");
                            return null;
                        }
                        if (allowed.size() != messages.size()) {
                            Object[] arguments = chain.getArgs().toArray();
                            arguments[0] = allowed;
                            Diag.verbose("push in-app batch filtered: " + messages.size() + " -> " + allowed.size());
                            return chain.proceed(arguments);
                        }
                    }
                } catch (Throwable error) {
                    Diag.warn("push in-app batch: failed open: " + error);
                }
                return chain.proceed();
            }
        });
    }

    private static final class Decision {
        final boolean suppress;
        final String reason;

        Decision(boolean suppress, String reason) {
            this.suppress = suppress;
            this.reason = reason;
        }
    }

    /** Douyin's InnerPushMessage.extraStr is the raw SocialInnerPushMessage JSON. */
    private static Decision inspect(Object push) {
        String raw = string(NoticeAccess.field(push, "extraStr"));
        Set<String> categories = raw.isEmpty()
                ? new HashSet<String>() : PushCategoryExtractor.fromText(raw);
        String title = string(NoticeAccess.field(push, "title"));
        String text = string(NoticeAccess.field(push, "text"));
        boolean suppress = PushRules.shouldSuppress(categories, title, text);
        if (suppress) {
            return new Decision(true, categories.isEmpty()
                    ? "structured category absent; rendered event matched"
                    : "categories=" + categories);
        }
        return new Decision(false, categories.isEmpty() ? "unknown or allowed" : "allowed category");
    }

    private static String string(Object value) {
        return value instanceof CharSequence ? value.toString() : "";
    }
}
