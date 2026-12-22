package com.growthos.jarvis;

import java.util.Locale;

/** Phone-maker tips for keeping Hey Jarvis on all day. Plain Java, unit-tested. */
final class PhoneTips {
    private PhoneTips() { }

    static boolean isMoto(String manufacturer) {
        String m = manufacturer == null ? "" : manufacturer.toLowerCase(Locale.ROOT);
        return m.contains("motorola") || m.equals("moto") || m.contains("lenovo");
    }

    static final String MOTO = "Moto phones (like the moto g31): if Hey Jarvis stops after a while, check three things. "
            + "1) Settings → Battery → Battery Saver: switch off \"Set a schedule\" / \"Turn on automatically\". "
            + "2) Settings → Apps → KALKI → App battery usage (or Battery): choose Unrestricted. "
            + "3) Don't swipe KALKI away in Recents: the watchdog brings it back, but that can take up to 15 minutes.";

    /**
     * A short spoken reason why listening may have stopped, or null when nothing on this list is wrong.
     * Used by "why did you stop listening".
     */
    static String stopReason(boolean powerSave, boolean unrestricted, boolean dataBlocked, boolean defaultAssistant) {
        if (powerSave) return "Battery Saver is on, Boss. It pauses me in the background. Turn it off and I'll keep listening.";
        if (!unrestricted) return "Android is limiting my battery, Boss. Set KALKI's battery to Unrestricted under Always on in Jarvis setup.";
        if (!defaultAssistant) return "I'm not your default assistant, Boss, so Android doesn't let me restart by myself. Choose KALKI as assistant under Basics to get started in Jarvis setup.";
        if (dataBlocked) return "Data Saver blocks my internet in the background, Boss, so AI answers fail when the screen is off.";
        return null;
    }
}
