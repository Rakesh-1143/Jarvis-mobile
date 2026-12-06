package com.growthos.jarvis;

import android.util.Log;

/**
 * Logs errors that Jarvis can safely carry on after ("best effort" steps such as releasing a recognizer that is
 * already gone, or a receiver that was never registered). Nothing is hidden: each one is written to logcat with
 * its stack trace, so real bugs show up in {@code adb logcat -s Jarvis}.
 *
 * Safe in plain JVM unit tests, where android.util.Log is only a stub.
 */
final class ErrorLog {
    static final String TAG = "Jarvis";

    private ErrorLog() { }

    /** Logs a failure that was handled by carrying on. where = class and step, for example "MyVoice.stop". */
    static void ignored(String where, Throwable error) {
        try {
            Log.w(TAG, where + " failed (carrying on)", error);
        } catch (Throwable stubOnly) { // JVM unit tests: android.util.Log is not available
            System.err.println(TAG + ": " + where + " failed (carrying on): " + error);
        }
    }
}
