package com.growthos.jarvis;

import static org.junit.Assert.*;
import android.webkit.WebSettings;
import org.junit.Test;

/** The native "no internet" screen and how pages load offline. */
public class OfflineViewTest {
    @Test public void offlineUsesTheSavedCopyOnlineTheNormalRules() {
        assertEquals(WebSettings.LOAD_DEFAULT, OfflineView.cacheMode(true));
        assertEquals(WebSettings.LOAD_CACHE_ELSE_NETWORK, OfflineView.cacheMode(false));
    }

    @Test public void tellsWhatStillWorks() {
        String m = OfflineView.message();
        assertTrue(m, m.contains("Talk to KALKI"));
        assertTrue(m, m.toLowerCase(java.util.Locale.ROOT).contains("connection"));
    }
}
