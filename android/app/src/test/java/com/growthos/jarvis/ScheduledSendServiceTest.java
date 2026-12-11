package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.After;
import org.junit.Test;

/** The short foreground service that keeps Jarvis running while a scheduled WhatsApp message is sent. */
public class ScheduledSendServiceTest {
    /** A context whose startForegroundService() counts calls, or throws like Android does from the background. */
    private static final class FakeContext extends ContextWrapper {
        int starts;
        final RuntimeException refuse;
        FakeContext(RuntimeException refuse) { super(null); this.refuse = refuse; }
        @Override public Context getApplicationContext() { return this; }
        @Override public String getPackageName() { return "com.growthos.jarvis"; }
        @Override public ComponentName startForegroundService(Intent service) {
            starts++;
            if (refuse != null) throw refuse;
            return null;
        }
    }

    @After public void reset() { ScheduledSendService.stop(); }

    @Test public void stoppingBeforeAnyStartIsHarmless() {
        ScheduledSendService.stop();
        ScheduledSendService.stop();
    }

    @Test public void startAsksAndroidForTheForegroundService() {
        FakeContext c = new FakeContext(null);
        assertTrue(ScheduledSendService.start(c));
        assertEquals(1, c.starts);
    }

    @Test public void aRefusedStartIsReportedNotThrown() {
        // Android 12+ throws ForegroundServiceStartNotAllowedException (an IllegalStateException) when not allowed.
        FakeContext c = new FakeContext(new IllegalStateException("not allowed"));
        assertFalse(ScheduledSendService.start(c));
    }

    @Test public void declaredAsAShortForegroundService() throws Exception {
        File m = new File("src/main/AndroidManifest.xml");
        if (!m.exists()) m = new File("app/src/main/AndroidManifest.xml");
        if (!m.exists()) m = new File("android/app/src/main/AndroidManifest.xml");
        String xml = new String(Files.readAllBytes(m.toPath()), StandardCharsets.UTF_8);
        assertTrue(xml.matches("(?s).*<service android:name=\"\\.ScheduledSendService\"[^>]*android:exported=\"false\"[^>]*android:foregroundServiceType=\"shortService\".*"));
    }
}
