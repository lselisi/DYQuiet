package io.lselisi.dyquiet.features;

import android.app.Notification;
import android.app.NotificationManager;
import android.os.Bundle;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.PushCategoryExtractor;
import io.lselisi.dyquiet.rules.PushRules;
import io.lselisi.dyquiet.util.Diag;

import java.util.HashSet;
import java.util.Set;

/**
 * Last safety net for notifications posted through Android's NotificationManager,
 * including third-party push SDKs. It drops only notifications whose structured
 * raw payload (or, when absent, unambiguous rendered text) matches a hidden rule.
 */
public final class NotificationPushFeature {
    private static final String MANAGER = "android.app.NotificationManager";

    private NotificationPushFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        XposedInterface.Hooker gate = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                try {
                    for (Object argument : chain.getArgs()) {
                        if (!(argument instanceof Notification)) continue;
                        Decision decision = inspect((Notification) argument);
                        if (decision.suppress) {
                            Diag.verbose("push system withheld: " + decision.reason);
                            return null;
                        }
                    }
                } catch (Throwable error) {
                    // A notification must never be lost because a payload was reshaped.
                    Diag.warn("push system: failed open: " + error);
                }
                return chain.proceed();
            }
        };
        support.intercept(loader, MANAGER, "notify", 2, gate);
        support.intercept(loader, MANAGER, "notify", 3, gate);
        support.intercept(loader, MANAGER, "notifyAsPackage", 4, gate);
    }

    private static final class Decision {
        final boolean suppress;
        final String reason;

        Decision(boolean suppress, String reason) {
            this.suppress = suppress;
            this.reason = reason;
        }
    }

    private static Decision inspect(Notification notification) {
        Set<String> categories = new HashSet<>();
        Bundle extras = notification.extras;
        String title = "";
        String text = "";
        if (extras != null) {
            title = chars(extras.getCharSequence(Notification.EXTRA_TITLE));
            text = chars(extras.getCharSequence(Notification.EXTRA_TEXT));
            String big = chars(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (big.length() > text.length()) text = big;
            inspectBundle(extras, categories, 0);
        }
        boolean suppress = PushRules.shouldSuppress(categories, title, text);
        if (suppress) {
            return new Decision(true, categories.isEmpty()
                    ? "structured category absent; rendered event matched"
                    : "categories=" + categories);
        }
        return new Decision(false, categories.isEmpty() ? "unknown or allowed" : "allowed category");
    }

    private static void inspectBundle(Bundle bundle, Set<String> out, int depth) {
        if (bundle == null || depth > 3 || out.size() >= 16) return;
        for (String key : bundle.keySet()) {
            if (key == null || out.size() >= 16) break;
            Object value;
            try {
                value = bundle.get(key);
            } catch (Throwable ignored) {
                continue;
            }
            if (value instanceof Bundle) {
                inspectBundle((Bundle) value, out, depth + 1);
            } else if (value instanceof CharSequence) {
                String s = value.toString();
                if (s.length() > 200_000) continue;
                if (key.endsWith("aggr_notice_type") && s.length() < 64) {
                    String type = s.trim();
                    if (!type.isEmpty()) out.add(type);
                    continue;
                }
                PushCategoryExtractor.collectText(s, out, 0);
            }
        }
    }

    private static String chars(CharSequence value) {
        return value == null ? "" : value.toString();
    }
}
