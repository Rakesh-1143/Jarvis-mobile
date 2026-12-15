package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.util.regex.Pattern;

/**
 * Plain-language trouble: "wifi is not working", "my internet is slow", "bluetooth won't connect", "mobile data isn't
 * working", "my phone isn't charging". Jarvis says what it sees (the connection the phone is on), gives the two or three
 * steps that fix most cases, and opens the right settings page. It changes nothing by itself.
 */
final class FixIt {
    private FixIt() { }

    private static final String BROKEN = "\\s+(?:is\\s+|are\\s+)?(?:not working|isn't working|is not working|not connecting|isn't connecting|won't connect|wont connect|keeps disconnecting|keep disconnecting|keeps dropping|keep dropping|stopped working|is down|is off|is very slow|is so slow|is too slow|is slow|slow|slow hai|bahut slow hai|not coming|nahi chal raha|connect nahi ho raha|nahi aa raha|band hai|kaam nahi kar raha|pani cheyyatledu|raavadam ledu|work avvatledu)(?:\\s+(?:today|now|again))?$";
    private static final Pattern WIFI = Pattern.compile("^(?:my\\s+|the\\s+)?(?:wifi|wi-fi|wi fi)(?:\\s+connection)?" + BROKEN + "|^(?:i\\s+)?can(?:'t|t| not|not)\\s+(?:connect\\s+to|join|open)\\s+(?:the\\s+|my\\s+)?wifi(?:\\s+settings)?$");
    private static final Pattern NET = Pattern.compile("^(?:my\\s+|the\\s+)?(?:internet|net|network|connection|signal)" + BROKEN + "|^(?:there(?:'s| is)\\s+)?no\\s+(?:internet|network|signal)(?:\\s+connection)?$|^(?:why is|why's)\\s+(?:my\\s+|the\\s+)?(?:internet|net)\\s+(?:so\\s+)?slow$");
    private static final Pattern BT = Pattern.compile("^(?:my\\s+|the\\s+)?(?:bluetooth|earbuds|earphones|headphones|buds|airpods|speaker|watch)" + BROKEN + "|^(?:i\\s+)?can(?:'t|t| not|not)\\s+connect\\s+(?:my\\s+)?(?:bluetooth|earbuds|earphones|headphones|buds|speaker|watch)$");
    private static final Pattern DATA = Pattern.compile("^(?:my\\s+|the\\s+)?(?:mobile data|data|4g|5g|hotspot)" + BROKEN);
    private static final Pattern CHARGE = Pattern.compile("^(?:my\\s+)?(?:phone|mobile|battery)\\s+(?:is\\s+)?(?:not charging|isn't charging|won't charge|charging (?:very |so )?slow(?:ly)?|is charging slowly|charges slowly|charge nahi ho raha|charge nahi hota|charge avvatledu|charge kaavadam ledu)$");

    /** {"INFO", "moto14:fix", "wifi|internet|bluetooth|data|charging"}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 60) return null;
        String which = WIFI.matcher(t).matches() ? "wifi" : NET.matcher(t).matches() ? "internet" : BT.matcher(t).matches() ? "bluetooth"
                : DATA.matcher(t).matches() ? "data" : CHARGE.matcher(t).matches() ? "charging" : null;
        return which == null ? null : new String[]{"INFO", "moto14:fix", which};
    }

    static void run(WakeWordService s, String heard, String which, Runnable done) {
        s.remember(heard, "fix " + which);
        String action = which.equals("bluetooth") ? android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
                : which.equals("wifi") ? android.provider.Settings.ACTION_WIFI_SETTINGS
                : which.equals("charging") ? Intent.ACTION_POWER_USAGE_SUMMARY
                : which.equals("data") ? android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS : android.provider.Settings.ACTION_WIRELESS_SETTINGS;
        Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (i.resolveActivity(s.getPackageManager()) == null) i = new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppOpener.open(s, i);
        s.say(words(which, connection(s)), done);
    }

    /** "wifi", "wifi-no-internet", "mobile", "mobile-no-internet" or "none". */
    private static String connection(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc == null) return "none";
            String kind = nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "wifi" : nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "mobile" : "other";
            return nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? kind : kind + "-no-internet";
        } catch (Exception e) { ErrorLog.ignored("FixIt", e); return "unknown"; }
    }

    /** What Jarvis sees, then the steps that fix most cases. Plain Java (unit-tested). */
    static String words(String which, String conn) {
        String seen = conn.equals("none") ? "The phone has no connection right now. "
                : conn.equals("wifi") ? "You're on Wi-Fi and it reaches the internet. "
                : conn.equals("wifi-no-internet") ? "You're on Wi-Fi, but it isn't reaching the internet. "
                : conn.equals("mobile") ? "You're on mobile data and it reaches the internet. "
                : conn.equals("mobile-no-internet") ? "You're on mobile data, but it isn't reaching the internet. " : "";
        switch (which) {
            case "wifi": return boss(seen + "Try turning Wi-Fi off and on, then forget the network and join again. If others have the same trouble, restart the router.");
            case "bluetooth": return boss("Try turning Bluetooth off and on, and keep the device close and charged. If it still won't connect, forget it on this page and pair it again.");
            case "data": return boss(seen + "Check that mobile data is on and you have balance left, turn airplane mode on and off, and check the SIM used for data on this page.");
            case "charging": return boss("Try another cable and plug, clean the charging port gently, and restart the phone. This page shows what's using the battery.");
            default: return boss(seen + "Turning airplane mode on and off for a few seconds fixes most of this. If it's still slow, restart the phone, or switch between Wi-Fi and mobile data.");
        }
    }

    private static String boss(String said) { return "Boss, " + Character.toLowerCase(said.charAt(0)) + said.substring(1); }
}
