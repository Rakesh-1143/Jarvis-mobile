package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * "Stop navigation", "exit navigation", "navigation band karo", "navigation aapeyi": presses the Exit button in the
 * notification that Google Maps (or another map app) shows while it guides, which works from any screen. With no such
 * notification, or without notification reading, Maps is closed. "navigation band karo" looked for an app called navigation.
 */
final class StopWay {
    private StopWay() { }

    private static final String WAY = "(?:the\\s+)?(?:navigation|navigating|directions|route|google\\s+maps\\s+navigation|maps\\s+navigation)";
    private static final Pattern SAID = Pattern.compile("^(?:stop|end|exit|cancel|quit|close|turn\\s+off|switch\\s+off)\\s+" + WAY + "(?:\\s+now)?$|^stop\\s+(?:guiding|navigating)(?:\\s+me)?$"
            + "|^" + WAY + "\\s+(?:ko\\s+)?(?:band\\s+(?:karo|kar\\s*do|kardo)|roko|rok\\s*do|(?:stop|off|cancel|close|end)(?:\\s+(?:karo|kar\\s*do|kardo|chey|cheyi|cheyyi|cheyandi|cheseyi))?|aapu|aapey|aapeyi|aapeyyi|aapesey|aapeseyi|aapandi)$");
    /** The button's words in the languages Maps is used in here. */
    private static final Pattern EXIT = Pattern.compile("(?i)(?:exit|stop|end|close|quit)(?:\\s+navigation)?|.*(?:बाहर निकलें|बंद करें|रोकें|నిష్క్రమించు|ఆపివేయి|మూసివేయి).*");
    private static final String[] MAPS = {"com.google.android.apps.maps", "com.google.android.apps.navlite", "com.waze", "com.mmi.maps", "com.here.app.maps"};
    static final String ID = "moto14:stopway";

    /** The command for these words, or null. t: plain small Latin letters. */
    static VoiceCommand parse(String t) { return t.length() < 60 && SAID.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.INFO, ID) : null; }

    static boolean exits(CharSequence button) { return button != null && EXIT.matcher(button.toString().trim()).matches(); }

    static void run(WakeWordService s, String heard) {
        for (String pkg : MAPS) if (JarvisNotifications.press(pkg, StopWay::exits)) {
            s.remember(heard, "navigation ended with the notification's button");
            s.say("Navigation stopped, Boss.", s::endInteraction);
            return;
        }
        s.commands.execute(heard, new VoiceCommand(VoiceCommand.Type.CLOSE_APP, "maps"), java.util.Collections.emptyList(), null, true);
    }
}
