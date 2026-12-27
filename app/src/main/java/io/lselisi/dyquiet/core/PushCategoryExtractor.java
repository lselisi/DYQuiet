package io.lselisi.dyquiet.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared extraction of structured push categories. Both the in-app and system
 * notification gates use this so the same payload produces the same category set.
 * Traversal never stops at the first category and collects nested JSON strings too.
 */
public final class PushCategoryExtractor {
    private static final int MAX_CATEGORIES = 16;
    private static final int MAX_DEPTH = 4;
    private static final int MAX_TEXT = 200_000;
    private static final Pattern RAW = Pattern.compile(
            "\\\\?\"aggr_notice_type\\\\?\"\\s*:\\s*\\\\?\"([^\"\\\\]+)");

    private PushCategoryExtractor() {}

    public static Set<String> fromText(String text) {
        Set<String> out = new HashSet<>();
        collectText(text, out, 0);
        return out;
    }

    /** Adds every category found in JSON text, a nested JSON string, or escaped raw text. */
    public static void collectText(String text, Set<String> out, int depth) {
        if (text == null || depth > MAX_DEPTH || out.size() >= MAX_CATEGORIES) return;
        if (text.length() > MAX_TEXT) return;
        String trimmed = text.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                if (trimmed.startsWith("{")) collectJson(new JSONObject(trimmed), out, depth);
                else collectJsonArray(new JSONArray(trimmed), out, depth);
                return;
            } catch (Throwable ignored) {
                // Not standalone JSON; fall through to the raw scan.
            }
        }
        Matcher matcher = RAW.matcher(text);
        while (matcher.find() && out.size() < MAX_CATEGORIES) {
            String type = matcher.group(1).trim();
            if (!type.isEmpty()) out.add(type);
        }
    }

    private static void collectJson(JSONObject object, Set<String> out, int depth) {
        if (object == null || depth > MAX_DEPTH || out.size() >= MAX_CATEGORIES) return;
        String type = object.optString("aggr_notice_type", "").trim();
        if (!type.isEmpty() && out.size() < MAX_CATEGORIES) out.add(type);
        Iterator<String> keys = object.keys();
        while (keys.hasNext() && out.size() < MAX_CATEGORIES) {
            collectChild(object.opt(keys.next()), out, depth + 1);
        }
    }

    private static void collectJsonArray(JSONArray array, Set<String> out, int depth) {
        if (array == null || depth > MAX_DEPTH || out.size() >= MAX_CATEGORIES) return;
        for (int i = 0; i < array.length() && i < 64 && out.size() < MAX_CATEGORIES; i++) {
            collectChild(array.opt(i), out, depth + 1);
        }
    }

    private static void collectChild(Object child, Set<String> out, int depth) {
        if (child instanceof JSONObject) collectJson((JSONObject) child, out, depth);
        else if (child instanceof JSONArray) collectJsonArray((JSONArray) child, out, depth);
        else if (child instanceof CharSequence) collectText(child.toString(), out, depth);
    }
}
