package io.lselisi.dyquiet;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.lselisi.dyquiet.util.Diag;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Shared, fail-open reflection/hook plumbing for feature modules. */
public final class HookSupport {
    private final XposedModule module;
    private final List<XposedInterface.HookHandle> handles = new ArrayList<>();
    private static final List<XposedInterface.HookHandle> ACTIVE = new ArrayList<>();

    public HookSupport(XposedModule module) {
        this.module = module;
    }

    public boolean intercept(ClassLoader loader, String className, String methodName, int parameterCount,
                             XposedInterface.Hooker hooker) {
        try {
            Class<?> owner = Class.forName(className, false, loader);
            Method target = null;
            for (Method candidate : owner.getDeclaredMethods()) {
                if (candidate.getName().equals(methodName)
                        && candidate.getParameterTypes().length == parameterCount) {
                    target = candidate;
                    break;
                }
            }
            if (target == null) {
                Diag.warn("hook missing: " + className + "." + methodName + "/" + parameterCount);
                return false;
            }
            XposedInterface.HookHandle handle = module.hook(target)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(hooker);
            handles.add(handle);
            ACTIVE.add(handle);
            Diag.verbose("hook ready: " + target.toGenericString());
            return true;
        } catch (Throwable error) {
            Diag.warn("hook failed: " + className + "." + methodName + "/" + parameterCount + ": " + error);
            return false;
        }
    }

    /** Hooks a constructor; the hooker receives the new instance through {@code getThisObject()}. */
    public boolean interceptConstructor(ClassLoader loader, String className, int parameterCount,
                                        XposedInterface.Hooker hooker) {
        try {
            Class<?> owner = Class.forName(className, false, loader);
            Constructor<?> target = null;
            for (Constructor<?> candidate : owner.getDeclaredConstructors()) {
                if (candidate.getParameterTypes().length == parameterCount) {
                    target = candidate;
                    break;
                }
            }
            if (target == null) {
                Diag.warn("hook missing: " + className + ".<init>/" + parameterCount);
                return false;
            }
            XposedInterface.HookHandle handle = module.hook(target)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(hooker);
            handles.add(handle);
            ACTIVE.add(handle);
            Diag.verbose("hook ready: " + target.toGenericString());
            return true;
        } catch (Throwable error) {
            Diag.warn("hook failed: " + className + ".<init>/" + parameterCount + ": " + error);
            return false;
        }
    }
}
