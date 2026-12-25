package com.growthos.jarvis;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.util.regex.Pattern;

/**
 * Plain-language trouble: "wifi is not working", "my internet is slow", "bluetooth won't connect", "mobile data isn't
 * working", "my phone isn't charging", "phone ring avvatledu enduku". Jarvis says what it sees (the connection the phone is
 * on, or that it is on silent), gives the two or three steps that fix most cases, and opens the right settings page. It
 * changes nothing by itself.
 */
final class FixIt {
    private FixIt() { }

    private static final String BROKEN = "\\s+(?:is\\s+|are\\s+)?(?:not working|isn't working|is not working|not connecting|isn't connecting|won't connect|wont connect|keeps disconnecting|keep disconnecting|keeps dropping|keep dropping|stopped working|is down|is off|is very slow|is so slow|is too slow|is slow|slow|slow hai|bahut slow hai|not coming|nahi chal raha|connect nahi ho raha|nahi aa raha|band hai|kaam nahi kar raha|pani cheyyatledu|raavadam ledu|work avvatledu)(?:\\s+(?:today|now|again))?$";
    private static final Pattern WIFI = Pattern.compile("^(?:my\\s+|the\\s+)?(?:wifi|wi-fi|wi fi)(?:\\s+connection)?" + BROKEN + "|^(?:i\\s+)?can(?:'t|t| not|not)\\s+(?:connect\\s+to|join|open)\\s+(?:the\\s+|my\\s+)?wifi(?:\\s+settings)?$");
    private static final Pattern NET = Pattern.compile("^(?:my\\s+|the\\s+)?(?:internet|net|network|connection|signal)" + BROKEN + "|^(?:there(?:'s| is)\\s+)?no\\s+(?:internet|network|signal)(?:\\s+connection)?$|^(?:why is|why's)\\s+(?:my\\s+|the\\s+)?(?:internet|net)\\s+(?:so\\s+)?slow$");
    private static final Pattern BT = Pattern.compile("^(?:my\\s+|the\\s+)?(?:bluetooth|earbuds|earphones|headphones|buds|airpods|speaker|watch)" + BROKEN + "|^(?:i\\s+)?can(?:'t|t| not|not)\\s+connect\\s+(?:my\\s+)?(?:bluetooth|earbuds|earphones|headphones|buds|speaker|watch)$");
    private static final Pattern DATA = Pattern.compile("^(?:my\\s+|the\\s+)?(?:mobile data|data|4g|5g|hotspot)" + BROKEN);
    private static final Pattern CHARGE = Pattern.compile("^(?:my\\s+)?(?:phone|mobile|battery)\\s+(?:is\\s+)?(?:not charging|isn't charging|won't charge|charging (?:very |so )?slow(?:ly)?|is charging slowly|charges slowly|charge nahi ho raha|charge nahi hota|charge avvatledu|charge kaavadam ledu)$");

    private static final Pattern ROTATE = Pattern.compile("^(?:my\\s+|the\\s+)?(?:screen|display|phone)\\s+(?:is\\s+)?(?:not rotating|isn't rotating|won't rotate|wont rotate|doesn't rotate|does not rotate|is not turning sideways|keeps rotating|rotate nahi ho raha|rotate avvatledu)$|^(?:auto rotate|auto-rotate|rotation)" + BROKEN);
    private static final Pattern KEYS = Pattern.compile("^(?:my\\s+|the\\s+)?keyboard\\s+(?:is\\s+)?(?:not showing|isn't showing|not coming|not opening|isn't opening|won't open|disappeared|is gone|not working|isn't working|is not working|nahi aa raha|raavadam ledu)$");
    private static final Pattern NOTIF = Pattern.compile("^(?:my\\s+|the\\s+)?notifications?\\s+(?:are\\s+|is\\s+)?(?:not coming|aren't coming|not showing|aren't showing|not working|stopped coming|stopped|late|coming late|nahi aa rahe|nahi aa raha|raavadam ledu)$|^(?:i(?:'m| am)\\s+)?not getting (?:any\\s+)?notifications$");
    private static final Pattern CALLS = Pattern.compile("^(?:i\\s+)?can(?:'t|t| not|not)\\s+hear\\s+(?:the\\s+)?(?:caller|other person|people|anyone|anything)(?:\\s+on (?:the\\s+)?calls?)?$|^(?:nobody|no one)\\s+(?:can\\s+)?hears?\\s+me(?:\\s+on (?:the\\s+)?calls?)?$|^(?:people|they|the other person)\\s+can(?:'t|t| not|not)\\s+hear\\s+me(?:\\s+on (?:the\\s+)?calls?)?$|^(?:the\\s+)?call (?:sound|voice|audio) is (?:low|bad|not clear|breaking)$");
    private static final Pattern STOLEN = Pattern.compile("^(?:(?:someone|somebody)\\s+stole\\s+my\\s+(?:phone|mobile)|my\\s+(?:phone|mobile)\\s+(?:is|got|was|has been)\\s+stolen|find my (?:device|android)|(?:open\\s+)?find hub|(?:mera\\s+)?(?:phone|mobile)\\s+chori\\s+ho\\s+gaya|naa\\s+(?:phone|mobile)\\s+(?:dongilincharu|poyindi))$");
    private static final Pattern APP_BROKEN = Pattern.compile("^(?:my\\s+|the\\s+)?([a-z][a-z0-9 ]{1,20}?)(?:\\s+app)?\\s+(?:is\\s+)?(?:not working|isn't working|is not working|keeps crashing|is crashing|keeps closing|stopped working|not opening|isn't opening|won't open|is stuck|nahi chal raha|kaam nahi kar raha|open nahi ho raha|pani cheyyatledu|open avvatledu)$");

    private static final String MY = "(?:(?:my|the|naa|na|maa|mera|meri|mere)\\s+)?", PHONE = "(?:phone|fone|mobile)", KYUN = "(?:(?:kyun|kyu|kyon)\\s+)?";
    /** "isn't happening" and "isn't coming" in Telugu, as recognizers write them: "avvatledu", "avvadam ledu", "kavatledu", "ravatledu". */
    private static final String TE_NOT = "a?(?:th?|dh?)?(?:a|am)?\\s?ledh?u(?:\\s+(?:enduku|endukani|emaindi|em ayindi))?", RA = "ra{1,2}[vw]?" + TE_NOT;
    private static final String AVVA = "(?:a[vw]{1,2}|ka{1,2}[vw]?|ra{1,2}[vw]?)" + TE_NOT, TE_WHY = "(?:(?:enduku|sarigga|asalu)\\s+)?";
    private static final String HI_IS = "(?:\\s+(?:raha|rahi|rahe))?(?:\\s+(?:hai|hain|he))?";
    /** "my phone is not ringing", "why isn't my phone ringing", "ringtone not working", "phone ring avvatledu", "phone ki ghanti nahi baj rahi". */
    private static final Pattern RINGING = Pattern.compile("^(?=.*\\b(?:not|isn't|isnt|aren't|doesn't|doesnt|didn't|didnt|won't|wont|never|stopped)\\b)(?:why\\s+)?(?:(?:is|are|does|did|has|isn't|isnt|aren't|doesn't|doesnt|didn't|didnt|won't)\\s+)?"
            + MY + "(?:" + PHONE + "|calls?)\\s+(?:(?:is|are|does|did|has|will)\\s+)?(?:(?:not|isn't|isnt|aren't|doesn't|doesnt|didn't|didnt|won't|wont|never|stopped)\\s+)?(?:ring|rings|ringing|rang)(?:\\s+(?:when|for|on|at all|any ?more|now|today|properly)\\b.*)?$"
            + "|^(?:why\\s+is\\s+)?" + MY + "(?:ringtone|ring tone|ringer)\\s+(?:is\\s+)?(?:not|isn't|isnt|doesn't|doesnt|won't|stopped)\\s+(?:work|working|play|playing|ring|ringing|coming)$"
            + "|^(?:call\\s+(?:vaste|vasthe|vachinappudu|vachina kuda)\\s+)?" + MY + "(?:" + PHONE + "|calls?)\\s+" + TE_WHY + "(?:(?:ring|sound|ringtone)\\s+" + TE_WHY + AVVA + "|mo{1,2}g" + TE_NOT + ")$|^(?:ring|ringtone)\\s+" + AVVA + "$"
            + "|^(?:call\\s+(?:aane|ane)\\s+(?:par|pe)\\s+)?" + MY + PHONE + "\\s+(?:(?:ka|ki|ke|pe|par|mein|me)\\s+)?" + KYUN + "(?:(?:ring|ringtone|ghanti)\\s+" + KYUN + "nahin?\\s+(?:ho|hota|hoti|baj|bajta|bajti|aa|aati|kar|karta)|baj\\s+nahin?|nahin?\\s+baj(?:ta|ti)?)" + HI_IS + "$"
            + "|^" + MY + "(?:ringtone|ghanti)\\s+" + KYUN + "nahin?\\s+(?:baj|bajti|aa|aati)" + HI_IS + "$");
    /** "i'm not getting calls", "calls are not coming", "calls ravatledu enduku", "call nahi aa rahe". */
    private static final Pattern INCOMING = Pattern.compile("^(?:why\\s+am\\s+i\\s+|i(?:'m|\\s+am)\\s+)not\\s+(?:getting|receiving)\\s+(?:(?:any|my|incoming|phone)\\s+)*calls(?:\\s+any ?more)?$|^(?:people|nobody|no one)\\s+can(?:'t|t| not|not)?\\s+(?:call|reach)\\s+me$"
            + "|^(?:why\\s+are\\s+)?" + MY + "(?:(?:incoming|phone)\\s+)?calls\\s+(?:are\\s+)?(?:not|aren't|stopped)\\s+(?:coming|working|arriving)(?:\\s+in)?$"
            + "|^(?:naaku\\s+|naa\\s+)?(?:(?:incoming|phone)\\s+)?calls?\\s+" + TE_WHY + RA + "$|^(?:mujhe\\s+|mere\\s+)?(?:(?:incoming|phone)\\s+)?(?:calls?|phone)\\s+" + KYUN + "nahin?\\s+(?:aa|aate|aati|aata)" + HI_IS + "$");

    /** {"INFO", "moto14:fix", "wifi|internet|bluetooth|data|charging|rotate|keyboard|notifications|calls|ringing|incoming|app:<name>"}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 60) return null;
        String which = WIFI.matcher(t).matches() ? "wifi" : NET.matcher(t).matches() ? "internet" : BT.matcher(t).matches() ? "bluetooth"
                : DATA.matcher(t).matches() ? "data" : CHARGE.matcher(t).matches() ? "charging" : ROTATE.matcher(t).matches() ? "rotate"
                : KEYS.matcher(t).matches() ? "keyboard" : NOTIF.matcher(t).matches() ? "notifications" : CALLS.matcher(t).matches() ? "calls" : STOLEN.matcher(t).matches() ? "stolen"
                : RINGING.matcher(t).matches() ? "ringing" : INCOMING.matcher(t).matches() ? "incoming" : null;
        if (which == null) {
            java.util.regex.Matcher m = APP_BROKEN.matcher(t);
            if (m.matches() && !m.group(1).trim().matches("phone|mobile|device|jarvis|screen|touch|it|this") && AppMatcher.isKnownApp(m.group(1).trim())) which = "app:" + m.group(1).trim();
        }
        return which == null ? null : new String[]{"INFO", "moto14:fix", which};
    }

    static void run(WakeWordService s, String heard, String which, Runnable done) {
        s.remember(heard, "fix " + which);
        if (which.startsWith("app:")) { app(s, which.substring(4), done); return; }
        if (which.equals("stolen")) {
            Intent f = s.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.adm");
            if (f != null) AppOpener.open(s, f.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            s.say(words("stolen", ""), done);
            return;
        }
        String seen = which.equals("ringing") || which.equals("incoming") ? quiet(s) : connection(s);
        String action = which.equals("rotate") ? android.provider.Settings.ACTION_DISPLAY_SETTINGS
                : which.equals("keyboard") ? android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS
                : which.equals("notifications") ? "android.settings.NOTIFICATION_SETTINGS"
                : which.equals("calls") || !seen.startsWith("Airplane") && (which.equals("ringing") || which.equals("incoming") && !seen.isEmpty()) ? android.provider.Settings.ACTION_SOUND_SETTINGS
                : which.equals("bluetooth") ? android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
                : which.equals("wifi") ? android.provider.Settings.ACTION_WIFI_SETTINGS
                : which.equals("charging") ? Intent.ACTION_POWER_USAGE_SUMMARY
                : which.equals("data") ? android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS : android.provider.Settings.ACTION_WIRELESS_SETTINGS;
        Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (i.resolveActivity(s.getPackageManager()) == null) i = new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppOpener.open(s, i);
        s.say(words(which, seen), done);
    }

    /** What keeps a call quiet on this phone right now, or "". */
    private static String quiet(Context c) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            return quiet(android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0,
                    nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL, am.getRingerMode(),
                    PhoneStatus14.percent(am.getStreamVolume(AudioManager.STREAM_RING), am.getStreamMaxVolume(AudioManager.STREAM_RING)));
        } catch (RuntimeException e) { ErrorLog.ignored("FixIt.quiet", e); return ""; }
    }

    /** The first thing in the way of a ringing phone, and what to say to change it. Plain Java (unit-tested). */
    static String quiet(boolean airplane, boolean doNotDisturb, int ringer, int percent) {
        if (airplane) return "Airplane mode is on, so calls can't come in. Turn it off on this page.";
        if (doNotDisturb) return "Do not disturb is on, so most calls stay quiet. Say, turn off do not disturb.";
        if (ringer == AudioManager.RINGER_MODE_SILENT) return "The phone is on silent. Say, ringer on, and calls will ring again.";
        if (ringer == AudioManager.RINGER_MODE_VIBRATE) return "The phone is on vibrate, so it only buzzes. Say, ringer on, and calls will ring again.";
        return percent < 30 ? "The ringer is only at " + percent + "%. Say, ringtone volume up." : "";
    }

    /** "whatsapp is not working": that app's own info page, where it can be force stopped or its cache cleared. */
    private static void app(WakeWordService s, String name, Runnable done) {
        AppMatcher.App a = AppMatcher.match(name, LauncherApps.get(s));
        if (a == null) { s.say("Boss, I couldn't find " + name + " on this phone.", done); return; }
        Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + a.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppOpener.open(s, i);
        s.say(words("app:" + a.label, connection(s)), done);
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

    /** What Jarvis sees (the connection, or for calls what {@link #quiet} said), then the steps that fix most cases. Plain Java (unit-tested). */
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
            case "stolen": return boss("On another phone or a computer, open android dot com slash find and sign in with your Google account. It shows the lost phone on a map, and can ring, lock or erase it. Call your SIM company too, to block the SIM.");
            case "rotate": return boss("Auto-rotate is a tile in quick settings: swipe down twice and turn it on. Some apps, like the home screen, stay upright anyway.");
            case "keyboard": return boss("Tap the text box once more. If the keyboard still won't show, restart the phone, and check here that your keyboard is turned on.");
            case "notifications": return boss("Check that do not disturb and battery saver are off, and that the app's notifications are allowed on this page. Restarting the phone helps too.");
            case "calls": return boss("Press volume up during the call, and check that no Bluetooth earbuds are connected. If they can't hear you, keep the bottom of the phone clear and take off a thick cover.");
            case "ringing": return boss(!conn.isEmpty() ? conn : "The ringer is on. Check that no Bluetooth earbuds are connected, and that the caller isn't blocked or set to a silent ringtone.");
            case "incoming": return boss(!conn.isEmpty() ? conn : "The ringer is on, so the calls may not be reaching the phone. Turn airplane mode on and off, check that your recharge hasn't run out, and that call forwarding is off in the Phone app.");
            case "charging": return boss("Try another cable and plug, clean the charging port gently, and restart the phone. This page shows what's using the battery.");
            default:
                if (which.startsWith("app:")) return boss("This is " + which.substring(4) + "'s info page. Tap Force stop, then open it again. If it still fails, clear its cache under Storage, or update it in the Play Store." + (seen.contains("isn't reaching") || seen.startsWith("The phone has no") ? " " + seen.trim() : ""));
                return boss(seen + "Turning airplane mode on and off for a few seconds fixes most of this. If it's still slow, restart the phone, or switch between Wi-Fi and mobile data.");
        }
    }

    private static String boss(String said) { return "Boss, " + Character.toLowerCase(said.charAt(0)) + said.substring(1); }
}
