package io.github.libxposed.annotation;

/** Compile-time-only declaration for the vendored Xposed API archive. */
public @interface SinceApi {
    int value();
}
