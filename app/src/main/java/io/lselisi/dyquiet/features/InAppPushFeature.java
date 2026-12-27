package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.NoticeAccess;
import io.lselisi.dyquiet.rules.PushRules;
import io.lselisi.dyquiet.util.Diag;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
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
        Set<String> categories = new HashSet<>();
        if (!raw.isEmpty()) {
            try {
                JSONObject json = new JSONObject(raw);
                collectCategories(json, categories, 0);
            } catch (Throwable ignored) {
                // The handler itself treats malformed JSON as an empty model.
            }
        }
        for (String category : categories) {
            if (PushRules.suppressesAggregate(category)) {
                return new Decision(true, "category=" + category);
            }
        }
        if (!categories.isEmpty()) return new Decision(false, "allowed category");
        String title = string(NoticeAccess.field(push, "title"));
        String text = string(NoticeAccess.field(push, "text"));
        if (PushRules.suppressesRendered(title, text)) {
            return new Decision(true, "structured category absent; rendered event matched");
        }
        return new Decision(false, "unknown or allowed");
    }

    private static void collectCategories(Object value, Set<String> out, int depth) {
        if (value == null || depth > 3 || out.size() >= 16) return;
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            if (object.has("aggr_notice_type")) {
                String type = object.optString("aggr_notice_type", "").trim();
                if (!type.isEmpty()) out.add(type);
            }
            Iterator<String> keys = object.keys();
            while (keys.hasNext() && out.size() < 16) {
                Object child = object.opt(keys.next());
                if (child instanceof JSONObject || child instanceof JSONArray) {
                    collectCategories(child, out, depth + 1);
                }
            }
        } else if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length() && i < 16 && out.size() < 16; i++) {
                Object child = array.opt(i);
                if (child instanceof JSONObject || child instanceof JSONArray) {
                    collectCategories(child, out, depth + 1);
                }
            }
        }
    }

    private static String string(Object value) {
        return value instanceof CharSequence ? value.toString() : "";
    }
}
