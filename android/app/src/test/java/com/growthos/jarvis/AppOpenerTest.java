package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.provider.AlarmClock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** Two things opened in a row both arrive (AlarmsOnPhoneTest shows it with the real Clock app). */
public class AppOpenerTest {
    @Test public void theClockAppGetsOneRequestAtATime() {
        assertEquals("nothing before it", 0, AppOpener.pause(50_000, 0));
        assertEquals("long after the last one", 0, AppOpener.pause(50_000, 49_000));
        assertEquals("a moment after the last one", 850, AppOpener.pause(50_000, 50_850));
        assertTrue("never for long", AppOpener.pause(0, 9_000_000) <= 9_000);
        assertTrue(AppOpener.asksClock(AlarmClock.ACTION_SET_ALARM) && AppOpener.asksClock(AlarmClock.ACTION_DISMISS_TIMER));
        assertFalse("a page of the Clock app", AppOpener.asksClock(AlarmClock.ACTION_SHOW_ALARMS));
        assertFalse(AppOpener.asksClock(null));
    }

    @Test public void eachOpeningGetsItsOwnScreen() throws Exception {
        for (String f : new String[]{"AppOpener", "JarvisSessionService"}) {
            String s = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/" + f + ".java")), StandardCharsets.UTF_8);
            assertTrue(f, s.contains("FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK"));
        }
    }
}
