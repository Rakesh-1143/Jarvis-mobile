package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "Update WhatsApp" opens its Play Store page; "update my apps" the Play Store; "update my phone" stays System update. */
public class AppUpdateTest {
    private static String[] a(String app) { return new String[]{"INFO", "moto14:appupdate", app}; }

    @Test public void appPagesAndAllApps() {
        assertArrayEquals(a("whatsapp"), AppUpdate.parse("update whatsapp"));
        assertArrayEquals(a("instagram"), AppUpdate.parse("update instagram app"));
        assertArrayEquals(a("youtube"), AppUpdate.parse("is there an update for youtube"));
        assertArrayEquals(a(""), AppUpdate.parse("update my apps"));
        assertArrayEquals(a(""), AppUpdate.parse("update all my apps"));
        assertNull(AppUpdate.parse("update my phone"));
        assertNull(AppUpdate.parse("update the shopping list"));
        assertNull(AppUpdate.parse("update me on the news"));
        assertNull(AppUpdate.parse("update my status"));
        assertArrayEquals(new String[]{"INFO", "moto14:update", ""}, Moto14.parse("update my phone"));
        assertArrayEquals(a("whatsapp"), Moto14.parse("update whatsapp"));
    }
}
