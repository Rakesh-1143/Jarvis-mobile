package com.growthos.jarvis;

import android.content.Intent;
import android.net.Uri;
import java.util.regex.Pattern;

/**
 * "Call an ambulance", "police ko call karo", "call the fire brigade": India's emergency numbers (108 ambulance,
 * 112 police and all emergencies, 101 fire) open on the dialer at once, with no question first, so one tap calls.
 * Jarvis never places the call itself, so a word misheard from the TV can't ring an emergency line.
 */
final class EmergencyDial {
    private EmergencyDial() { }

    private static final String END = "(?:\\s+(?:now|right now|quickly|fast|please|immediately|jaldi|jaldi se|tondaraga))*$";
    private static final Pattern AMBULANCE = Pattern.compile("^(?:please\\s+)?(?:call|get|phone|dial|send)\\s+(?:me\\s+)?(?:an?\\s+|the\\s+)?ambulance" + END
            + "|^i\\s+need\\s+an?\\s+ambulance" + END + "|^(?:jaldi\\s+)?ambulance\\s+(?:bulao|bula do|bulaiye|ko call karo|ko bulao|ko phone karo|pilavandi|pilu|ki call cheyi)" + END);
    private static final Pattern POLICE = Pattern.compile("^(?:please\\s+)?(?:call|phone|dial|get)\\s+(?:the\\s+)?police" + END
            + "|^police\\s+(?:ko\\s+)?(?:call karo|call kar do|bulao|bula do|phone karo)" + END + "|^police\\s+ki\\s+call\\s+cheyi" + END);
    private static final Pattern FIRE = Pattern.compile("^(?:please\\s+)?(?:call|phone|dial|get)\\s+(?:the\\s+)?fire\\s+(?:brigade|station|service|services|department|engine)" + END
            + "|^fire\\s+brigade\\s+(?:ko\\s+)?(?:call karo|bulao|bula do)" + END);
    private static final Pattern ANY = Pattern.compile("^(?:please\\s+)?(?:call|phone|dial)\\s+(?:the\\s+)?emergency(?:\\s+(?:services?|number|helpline))?" + END
            + "|^(?:make\\s+an?\\s+)?emergency\\s+call" + END);

    /** {"INFO", "moto14:sos", "108" | "112" | "101"}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 60 || !(t.contains("ambulance") || t.contains("police") || t.contains("fire") || t.contains("emergency"))) return null;
        String n = AMBULANCE.matcher(t).matches() ? "108" : POLICE.matcher(t).matches() || ANY.matcher(t).matches() ? "112" : FIRE.matcher(t).matches() ? "101" : null;
        return n == null ? null : new String[]{"INFO", "moto14:sos", n};
    }

    /** What Jarvis says once the number is on the dialer. Plain Java (unit-tested). */
    static String words(String n) {
        String who = n.equals("108") ? "Ambulance" : n.equals("101") ? "Fire brigade" : "Emergency";
        return who + ", " + n.charAt(0) + " " + n.charAt(1) + " " + n.charAt(2) + ", is ready on the dialer, Boss. Tap call.";
    }

    /** Runs "moto14:sos" on the main thread: the dialer with the number filled in (no call is placed by Jarvis). */
    static void run(WakeWordService s, String heard, String n, Runnable done) {
        if (!n.matches("108|112|101")) { done.run(); return; }
        s.remember(heard, "emergency dialer " + n);
        AppOpener.open(s, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + n)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        s.say(words(n), done);
    }
}
