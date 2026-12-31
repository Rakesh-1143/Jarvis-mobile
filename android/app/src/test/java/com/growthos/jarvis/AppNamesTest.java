package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** An app nobody has must not open another one that only sounds like it. */
public class AppNamesTest {
    private static List<AppMatcher.App> apps(String... labels) {
        List<AppMatcher.App> l = new ArrayList<>();
        for (String s : labels) l.add(new AppMatcher.App(s, "p." + s.toLowerCase().replace(" ", "")));
        return l;
    }

    @Test public void soundAlikesStayClosed() {
        List<AppMatcher.App> apps = apps("Chrome", "Gemini", "Themes", "News", "Google Lens");
        for (String s : new String[]{"carrom", "remini", "teams"}) {
            assertNull(s, AppMatcher.match(s, apps));
            assertTrue(s, AppMatcher.aliasMissing(s, apps));
        }
        assertEquals("News", AppMatcher.match("google news", apps).label);
        assertEquals("Carrom Pool", AppMatcher.match("carrom", apps("Chrome", "Carrom Pool")).label);
    }

    /** "carrom pool" was Chrome, and then "pool" looked for on its screen. */
    @Test public void aPlaceInAnAppNeedsItsName() {
        List<AppMatcher.App> apps = apps("Chrome", "YouTube");
        assertNull(AppPlaces.split("carrom pool", w -> AppMatcher.names(w, AppMatcher.match(w, apps))));
        assertArrayEquals(new String[]{"youtube", "shorts"}, AppPlaces.split("youtube shorts", w -> AppMatcher.names(w, AppMatcher.match(w, apps))));
    }
}
