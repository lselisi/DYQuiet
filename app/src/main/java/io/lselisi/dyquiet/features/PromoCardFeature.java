package io.lselisi.dyquiet.features;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import io.github.libxposed.api.XposedInterface;
import io.lselisi.dyquiet.HookSupport;
import io.lselisi.dyquiet.util.Diag;

/**
 * Hides Douyin's profile publish-guide bubble ("发作品让更多人看到").
 *
 * <p>The bubble is native {@code ProfileBubbleLayout}, driven by the dedicated
 * {@code PandaCardEntriesRichExt} controller. The card is remote-configurable
 * (copy, artwork and visibility all change server-side), so we suppress the
 * controller's presentation methods and hide the initial native view. Other
 * profile banners and the Compose card entries are separate views and are
 * deliberately left untouched.</p>
 */
public final class PromoCardFeature {
    private static final String CONTROLLER =
            "com.ss.android.ugc.aweme.profile.tips.PandaCardEntriesRichExt";
    private static final String BUBBLE =
            "com.ss.android.ugc.aweme.profile.ui.view.ProfileBubbleLayout";

    private PromoCardFeature() {}

    public static void install(HookSupport support, ClassLoader loader) {
        // Entry point that refreshes the guide from server state and asks the banner
        // area to present PUBLISH_GUIDE. Its return type is void.
        support.intercept(loader, CONTROLLER, "LJJLIIIJILLIZJL", 4,
                returning("promo: suppressed presentation refresh"));
        // Deferred layout callback that decides whether to reveal the bubble.
        support.intercept(loader, CONTROLLER, "LJJLIIIJ", 0,
                returning("promo: suppressed deferred reveal"));
        // The only animation path that makes the bubble visible again.
        support.intercept(loader, CONTROLLER, "LJJLIIIJJI", 2,
                returning("promo: suppressed reveal animation"));

        // Hide the inflated native bubble immediately, including its single-child
        // wrapper so no empty card or gap remains before the controller runs again.
        support.interceptConstructor(loader, BUBBLE, 2, new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object result = chain.proceed();
                try {
                    Object instance = chain.getThisObject();
                    if (instance instanceof View) {
                        final View bubble = (View) instance;
                        bubble.post(new Runnable() {
                            @Override
                            public void run() {
                                hideBubbleAndWrapper(bubble);
                            }
                        });
                    }
                } catch (Throwable error) {
                    Diag.warn("promo: hide failed: " + error);
                }
                return result;
            }
        });
    }

    private static XposedInterface.Hooker returning(final String note) {
        return new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) {
                Diag.verbose(note);
                return null;
            }
        };
    }

    private static void hideBubbleAndWrapper(View bubble) {
        try {
            bubble.setVisibility(View.GONE);
            ViewParent parent = bubble.getParent();
            if (parent instanceof ViewGroup) {
                ViewGroup wrapper = (ViewGroup) parent;
                // Never hide a shared container; only the wrapper that solely hosts this bubble.
                if (wrapper.getChildCount() == 1 && wrapper.getChildAt(0) == bubble) {
                    wrapper.setVisibility(View.GONE);
                }
            }
        } catch (Throwable error) {
            Diag.warn("promo: hide failed: " + error);
        }
    }
}
