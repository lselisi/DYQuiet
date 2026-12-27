package io.lselisi.dyquiet.features;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.core.NoticeAccess;
import io.lselisi.dyquiet.rules.DyQuietRules;
import io.lselisi.dyquiet.util.Diag;

import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Collapses hidden notification rows after they are bound. The adapter keeps
 * Douyin's complete raw data, so its cursor, diff updates and load-more logic
 * continue to operate on the original history. When hidden rows leave the list
 * too short to scroll, request the next page through the adapter's own
 * load-more callback.
 */
public final class NoticeListFeature {
    private static final String ADAPTER =
            "com.ss.android.ugc.aweme.socialnotice.view.adapter.NotificationAdapterV2";
    private static final Map<View, LayoutSnapshot> LAYOUTS = new WeakHashMap<>();
    private static final Map<Object, Integer> LOAD_MORE_REQUESTS = new WeakHashMap<>();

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
                    int type = NoticeAccess.typeOf(notices.get(index));
                    boolean hide = DyQuietRules.suppressesNotice(type);
                    Field itemView = holder.getClass().getField("itemView");
                    Object value = itemView.get(holder);
                    View view = value instanceof View ? (View) value : null;
                    if (view != null) {
                        collapse(view, hide);
                        if (containsHidden(notices)) {
                            scheduleLoadMore(chain.getThisObject(), view);
                        }
                    }
                } catch (Throwable error) {
                    Diag.warn("row: failed open: " + error);
                }
                return rendered;
            }
        };
        support.intercept(loader, ADAPTER, "onBindBasicViewHolder", 2, rowHook);
    }

    private static boolean containsHidden(List<?> notices) {
        for (Object notice : notices) {
            if (DyQuietRules.suppressesNotice(NoticeAccess.typeOf(notice))) return true;
        }
        return false;
    }

    private static void scheduleLoadMore(final Object adapter, final View rowView) {
        rowView.post(new Runnable() {
            @Override
            public void run() {
                try {
                    checkLoadMore(adapter);
                } catch (Throwable error) {
                    Diag.verbose("loadmore: failed open: " + error);
                }
            }
        });
    }

    private static void checkLoadMore(Object adapter) {
        List<?> notices = rawNotices(adapter);
        if (notices.isEmpty() || !containsHidden(notices)) return;
        View recyclerView = recyclerView(adapter);
        if (recyclerView == null || recyclerView.getHeight() <= 0 || !recyclerView.isShown()) return;
        int count = notices.size();
        Integer requested = LOAD_MORE_REQUESTS.get(adapter);
        if (requested != null && requested.intValue() == count) return;
        Object callback = NoticeAccess.field(adapter, "q");
        Object status = call(adapter, "currentStatus");
        Object canScrollDown = call(recyclerView, "canScrollVertically", 1);
        if (callback == null || !Boolean.FALSE.equals(canScrollDown)
                || !(status instanceof Number)) return;
        int state = ((Number) status).intValue();
        // 2 = pull-up/error-ready, -1 = idle before the native footer is shown;
        // 0 means a request is already loading and 1 means history is exhausted.
        if (state != 2 && state != -1) return;
        LOAD_MORE_REQUESTS.put(adapter, count);
        invoke(callback, "loadMore");
    }

    private static List<?> rawNotices(Object adapter) {
        Object raw = NoticeAccess.field(adapter, "x");
        return raw instanceof List ? (List<?>) raw : Collections.emptyList();
    }

    private static View recyclerView(Object adapter) {
        Object known = NoticeAccess.field(adapter, "m");
        return known instanceof View ? (View) known : null;
    }

    private static Object call(Object target, String name, Object... args) {
        Method method = findMethod(target, name, args.length);
        if (method == null) return null;
        try {
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean invoke(Object target, String name, Object... args) {
        Method method = findMethod(target, name, args.length);
        if (method == null) return false;
        try {
            method.setAccessible(true);
            method.invoke(target, args);
            return true;
        } catch (Throwable error) {
            Diag.verbose("loadmore: " + name + " failed open: " + error);
            return false;
        }
    }

    private static Method findMethod(Object target, String name, int parameterCount) {
        if (target == null) return null;
        for (Class<?> owner = target.getClass(); owner != null; owner = owner.getSuperclass()) {
            for (Method method : owner.getDeclaredMethods()) {
                if (method.getName().equals(name)
                        && method.getParameterTypes().length == parameterCount) {
                    return method;
                }
            }
        }
        return null;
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
