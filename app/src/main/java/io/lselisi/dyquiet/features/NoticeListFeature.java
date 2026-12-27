package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.NoticeAccess;
import io.lselisi.dyquiet.rules.DyQuietRules;
import io.lselisi.dyquiet.util.Diag;

import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Collapses hidden notification rows after they are bound. The adapter keeps
 * Douyin's complete raw data, so its cursor, diff updates and load-more logic
 * continue to operate on the original history.
 */
public final class NoticeListFeature {
    private static final String ADAPTER =
            "com.ss.android.ugc.aweme.socialnotice.view.adapter.NotificationAdapterV2";
    private static final Map<View, LayoutSnapshot> LAYOUTS = new WeakHashMap<>();

    private static final class LayoutSnapshot {
        final int width;
        final int height;
        final int minimumHeight;
        final int marginLeft;
        final int marginTop;
        final int marginRight;
        final int marginBottom;

        LayoutSnapshot(ViewGroup.LayoutParams params, int minimumHeight) {
            width = params.width;
            height = params.height;
            this.minimumHeight = minimumHeight;
            if (params instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
                marginLeft = margins.leftMargin;
                marginTop = margins.topMargin;
                marginRight = margins.rightMargin;
                marginBottom = margins.bottomMargin;
            } else {
                marginLeft = marginTop = marginRight = marginBottom = 0;
            }
        }
    }

    private NoticeListFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        XposedInterface.Hooker rowHook = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object rendered = chain.proceed();
                try {
                    Object holder = chain.getArg(0);
                    Object position = chain.getArg(1);
                    Object raw = NoticeAccess.field(chain.getThisObject(), "x");
                    if (holder == null || !(position instanceof Integer)
                            || !(raw instanceof List)) return rendered;
                    int index = ((Integer) position).intValue();
                    List<?> notices = (List<?>) raw;
                    if (index < 0 || index >= notices.size()) return rendered;
                    boolean hide = DyQuietRules.suppressesNotice(NoticeAccess.typeOf(notices.get(index)));
                    Field itemView = holder.getClass().getField("itemView");
                    Object value = itemView.get(holder);
                    View view = value instanceof View ? (View) value : null;
                    if (view != null) {
                        collapse(view, hide);
                    }
                } catch (Throwable error) {
                    Diag.warn("row: failed open: " + error);
                }
                return rendered;
            }
        };
        support.intercept(loader, ADAPTER, "onBindBasicViewHolder", 2, rowHook);
    }

    private static void collapse(View view, boolean hide) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params == null) {
            view.setVisibility(hide ? View.GONE : View.VISIBLE);
            return;
        }
        LayoutSnapshot original = LAYOUTS.get(view);
        if (original == null) {
            original = new LayoutSnapshot(params, view.getMinimumHeight());
            LAYOUTS.put(view, original);
        }
        int width = original.width;
        int height = hide ? 0 : original.height;
        int minimumHeight = hide ? 0 : original.minimumHeight;
        boolean marginsDiffer = false;
        if (params instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
            int left = hide ? 0 : original.marginLeft;
            int top = hide ? 0 : original.marginTop;
            int right = hide ? 0 : original.marginRight;
            int bottom = hide ? 0 : original.marginBottom;
            marginsDiffer = margins.leftMargin != left || margins.topMargin != top
                    || margins.rightMargin != right || margins.bottomMargin != bottom;
            margins.leftMargin = left;
            margins.topMargin = top;
            margins.rightMargin = right;
            margins.bottomMargin = bottom;
        }
        int visibility = hide ? View.GONE : View.VISIBLE;
        boolean changed = params.width != width || params.height != height
                || view.getMinimumHeight() != minimumHeight || marginsDiffer
                || view.getVisibility() != visibility;
        if (!changed) return;
        params.width = width;
        params.height = height;
        view.setMinimumHeight(minimumHeight);
        view.setVisibility(visibility);
        view.setLayoutParams(params);
    }
}
