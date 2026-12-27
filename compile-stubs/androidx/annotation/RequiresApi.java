package androidx.annotation;

/** Compile-time-only declaration; the real annotation comes from AndroidX at runtime. */
public @interface RequiresApi {
    int value() default 1;
    int api() default 1;
}
