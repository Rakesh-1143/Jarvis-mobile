package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * "uninstall instagram", "clear whatsapp cache", "how much storage does whatsapp use" open that app's info page (the
 * uninstall or clear tap stays with Ali); "set a screen time limit for instagram" opens Digital Wellbeing.
 */
public class AppInfoWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target; }

    @Test public void appInfo() {
        assertEquals("OPEN_APP|app info for instagram", said("uninstall instagram"));
        assertEquals("OPEN_APP|app info for snapchat", said("delete the snapchat app"));
        assertEquals("OPEN_APP|app info for whatsapp", said("clear whatsapp cache"));
        assertEquals("OPEN_APP|app info for whatsapp", said("how much storage does whatsapp use"));
        assertEquals("SCREEN_CMD|app_info", said("clear the cache"));
        assertEquals("SCREEN_CMD|uninstall", said("uninstall this app"));
    }

    @Test public void limitsAndBackup() {
        assertEquals("OPEN_SCREEN|screen_time", said("set a screen time limit for instagram"));
        assertEquals("INFO|moto14:page", said("is my backup on"));
    }
}
