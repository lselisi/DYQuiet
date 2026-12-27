package io.lselisi.dyquiet;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import io.lselisi.dyquiet.features.InAppPushFeature;
import io.lselisi.dyquiet.features.NoticeCountFeature;
import io.lselisi.dyquiet.features.NoticeListFeature;
import io.lselisi.dyquiet.features.NoticePreviewFeature;
import io.lselisi.dyquiet.features.NotificationPushFeature;
import io.lselisi.dyquiet.features.PromoCardFeature;
import io.lselisi.dyquiet.util.Diag;

/**
 * DYQuiet entry point. The package guard is enforced by the framework scope and repeated
 * here so the module can never install a hook into an unrelated application.
 */
public final class DyQuietModule extends XposedModule {
    public static final String DOUYIN_PACKAGE = "com.ss.android.ugc.aweme";

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        if (!DOUYIN_PACKAGE.equals(param.getPackageName())) return;
        ClassLoader loader = param.getDefaultClassLoader();
        HookSupport support = new HookSupport(this);
        Diag.attach(new Diag.Sink() {
            @Override
            public void write(int priority, String tag, String message) {
                DyQuietModule.this.log(priority, tag, message);
            }
        });
        Diag.verbose("loaded in " + DOUYIN_PACKAGE);
        NoticeListFeature.install(support, loader);
        NoticeCountFeature.install(support, loader);
        NoticePreviewFeature.install(support, loader);
        PromoCardFeature.install(support, loader);
        InAppPushFeature.install(support, loader);
        NotificationPushFeature.install(support, loader);
    }
}
