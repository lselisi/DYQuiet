package io.lselisi.dyquiet.util;

import android.util.Log;

/**
 * Opt-in development diagnostics. The shipped build keeps this false; hook failures
 * are the only thing reported in release builds.
 */
public final class Diag {
    private Diag() {}

    public static final boolean VERBOSE = false;
    public static final String TAG = "DYQuiet";

    /** Lets the Xposed runtime capture the same records in its module journal. */
    public interface Sink {
        void write(int priority, String tag, String message);
    }

    private static volatile Sink sink;

    public static void attach(Sink destination) {
        sink = destination;
    }

    private static void emit(int priority, String message) {
        try {
            Sink destination = sink;
            if (destination != null) {
                destination.write(priority, TAG, message);
            } else {
                Log.println(priority, TAG, message);
            }
        } catch (Throwable ignored) {
            // Never let diagnostics affect Douyin.
        }
    }

    public static void verbose(String message) {
        if (!VERBOSE) return;
        emit(Log.INFO, message);
    }

    public static void warn(String message) {
        emit(Log.WARN, message);
    }
}
