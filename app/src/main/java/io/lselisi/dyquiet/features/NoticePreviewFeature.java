package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.NoticeAccess;
import io.lselisi.dyquiet.rules.DyQuietRules;
import io.lselisi.dyquiet.util.Diag;

/**
 * Prevents a hidden interaction from becoming the text preview of the aggregated
 * interaction row on the main message tab.
 *
 * <p>Douyin builds that preview from the newest raw notice ({@code this.v}).
 * Allowed notices (comments, replies, @ and other rows) keep Douyin's original
 * rendering. If the newest notice belongs to a hidden rule, the subtitle is
 * withheld while the native row remains available as the entry to allowed
 * messages. The unread numbers are independently handled by NoticeCountFeature.</p>
 */
public final class NoticePreviewFeature {
    private static final String BASE =
            "com.ss.android.ugc.aweme.socialnotice.session.AbsInteractiveNoticeSessionInteract";

    private NoticePreviewFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        support.intercept(loader, BASE, "LJJIJIL", 1, new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object rendered = chain.proceed();
                try {
                    Object notice = NoticeAccess.field(chain.getThisObject(), "v");
                    if (DyQuietRules.suppressesNotice(NoticeAccess.typeOf(notice))) {
                        Diag.verbose("preview withheld");
                        return "";
                    }
                } catch (Throwable error) {
                    Diag.warn("preview: failed open: " + error);
                }
                return rendered;
            }
        });
    }
}
