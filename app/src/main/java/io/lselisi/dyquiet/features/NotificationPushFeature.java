package io.lselisi.dyquiet.features;

import android.app.Notification;
import android.app.NotificationManager;
import android.os.Bundle;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.rules.PushRules;
import io.lselisi.dyquiet.util.Diag;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Last safety net for notifications posted through Android's NotificationManager,
 * including third-party push SDKs. It drops only notifications whose structured
 * raw payload (or, when absent, unambiguous rendered text) matches a hidden rule.
 */
public final class NotificationPushFeature {
    private static final String MANAGER = "android.app.NotificationManager";
    private static final Pattern RAW_CATEGORY = Pattern.compile(
            "\\\\?\"aggr_notice_type\\\\?\"\\s*:\\s*\\\\?\"([^\"\\\\]+)");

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
        for (String category : categories) {
            if (PushRules.suppressesAggregate(category)) {
                return new Decision(true, "category=" + category);
            }
        }
        if (!categories.isEmpty()) return new Decision(false, "allowed category");
        if (PushRules.suppressesRendered(title, text)) {
            return new Decision(true, "structured category absent; rendered event matched");
        }
        return new Decision(false, "unknown or allowed");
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
                inspectText(s, out, depth);
            }
        }
    }

    private static void inspectText(String value, Set<String> out, int depth) {
        if (value.length() < 2 || value.length() > 200_000 || out.size() >= 16) return;
        Matcher raw = RAW_CATEGORY.matcher(value);
        if (raw.find()) {
            out.add(raw.group(1));
            return;
        }
        String trimmed = value.trim();
        if (!(trimmed.startsWith("{") || trimmed.startsWith("[")) || depth > 3) return;
        try {
            if (trimmed.startsWith("{")) inspectJson(new JSONObject(trimmed), out, depth + 1);
            else inspectJsonArray(new JSONArray(trimmed), out, depth + 1);
        } catch (Throwable ignored) {
            // Not JSON; the raw matcher above already covered escaped payloads.
        }
    }

    private static void inspectJson(JSONObject object, Set<String> out, int depth) {
        if (depth > 4 || out.size() >= 16) return;
        String type = object.optString("aggr_notice_type", "").trim();
        if (!type.isEmpty()) {
            out.add(type);
            return;
        }
        java.util.Iterator<String> keys = object.keys();
        while (keys.hasNext() && out.size() < 16) {
            Object child = object.opt(keys.next());
            if (child instanceof JSONObject) inspectJson((JSONObject) child, out, depth + 1);
            else if (child instanceof JSONArray) inspectJsonArray((JSONArray) child, out, depth + 1);
            else if (child instanceof String) inspectText((String) child, out, depth + 1);
        }
    }

    private static void inspectJsonArray(JSONArray array, Set<String> out, int depth) {
        if (depth > 4 || out.size() >= 16) return;
        for (int i = 0; i < array.length() && i < 16 && out.size() < 16; i++) {
            Object child = array.opt(i);
            if (child instanceof JSONObject) inspectJson((JSONObject) child, out, depth + 1);
            else if (child instanceof JSONArray) inspectJsonArray((JSONArray) child, out, depth + 1);
            else if (child instanceof String) inspectText((String) child, out, depth + 1);
        }
    }

    private static String chars(CharSequence value) {
        return value == null ? "" : value.toString();
    }
}
