package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.NoticeAccess;
import io.lselisi.dyquiet.core.NoticePreviewPolicy;
import io.lselisi.dyquiet.util.Diag;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the main interaction-row subtitle useful without exposing hidden likes,
 * follows or favourites. A visible notice keeps Douyin's own text. When the
 * newest notice is hidden, the last visible preview for that row is retained;
 * a fresh process falls back to a neutral entry hint instead of blank or a
 * hidden event's text.
 */
public final class NoticePreviewFeature {
    private static final String BASE =
            "com.ss.android.ugc.aweme.socialnotice.session.AbsInteractiveNoticeSessionInteract";
    private static final ConcurrentHashMap<Integer, String> LAST_VISIBLE = new ConcurrentHashMap<>();

    private NoticePreviewFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        support.intercept(loader, BASE, "LJJIJIL", 1, new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object self = chain.getThisObject();
                Object rendered;
                try {
                    rendered = chain.proceed();
                } catch (Throwable error) {
                    Diag.warn("preview: native render failed, using fallback: " + error);
                    rendered = null;
                }
                // Douyin populates this field while generating the native hint.
                Object notice = NoticeAccess.field(self, "v");
                String text = rendered instanceof String ? (String) rendered : "";
                int group = groupOf(self);
                boolean hasNotice = notice != null;
                int type = hasNotice ? NoticeAccess.typeOf(notice) : Integer.MIN_VALUE;
                if (NoticePreviewPolicy.canDisplay(type, hasNotice) && !text.trim().isEmpty()) {
                    LAST_VISIBLE.put(group, text);
                    return rendered;
                }
                return NoticePreviewPolicy.choose(hasNotice, type, text, LAST_VISIBLE.get(group));
            }
        });
    }

    private static int groupOf(Object self) {
        Object value = NoticeAccess.field(self, "u");
        return value instanceof Number ? ((Number) value).intValue() : 456;
    }
}
