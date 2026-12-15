package com.growthos.jarvis;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.app.NotificationManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.os.BatteryManager;
import android.provider.Settings;
import android.net.NetworkCapabilities;
import android.os.Build;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Quick questions about the phone answered on the phone, with no AI and nothing kept running: "am I on wifi",
 * "is my data on", "am I online", "how much RAM is free", "what Android version is this", "which phone is this",
 * "is the phone on silent", "what's the volume", "is DND on", "what's the brightness", "how long until fully charged".
 * Each answer reads the system once when asked.
 */
final class PhoneStatus14 {
    private PhoneStatus14() { }

    private static final Pattern NET = Pattern.compile("^(?:is|am i|are we)\\s+(?:my\\s+|the\\s+)?(?:connected to (?:the )?)?(wifi|wi fi|internet|mobile data|data|online|on wifi|on the internet|on data)(?:\\s+(?:on|working|connected))?$"
            + "|^(?:is|am i)\\s+(?:my\\s+)?(?:phone\\s+)?(?:connected|online)(?:\\s+to\\s+(?:the\\s+)?(wifi|internet))?$|^(?:what|which)\\s+(?:network|connection)\\s+am i on$"
            + "|^(?:net|internet|wifi|data)\\s+(?:chal raha hai|chalu hai|on hai|connected hai)(?:\\s+kya)?$|^(?:kya\\s+)?(?:net|internet|wifi)\\s+(?:hai|chal raha hai)(?:\\s+kya)?$"
            + "|^(?:net|internet|wifi|data)\\s+(?:unda|undaa|vastunda|on lo unda|connect ayyinda)$");
    private static final Pattern RAM = Pattern.compile("^(?:how much|how much free)\\s+(?:ram|memory)\\s+(?:is\\s+)?(?:free|left|available|is free|do i have)$|^(?:how much|what's my|what is my)\\s+(?:free\\s+)?ram$|^(?:ram|memory)\\s+(?:kitni|kitna)\\s+(?:free|khali|bachi)\\s+(?:hai|he)$|^ram\\s+entha\\s+free\\s+undi$"
            + "|^how much (?:ram|memory) (?:does|is in) (?:my|this) (?:phone|mobile)(?: have)?$|^(?:phone|mobile) (?:mein|me) (?:kitni|kitna) ram hai$");
    private static final Pattern IP = Pattern.compile("^(?:what's|what is|show|show me|tell me)\\s+(?:my\\s+)?(?:phone's\\s+)?ip(?:\\s+address)?$|^(?:mera\\s+)?ip\\s+address\\s+(?:kya hai|batao|dikhao)$|^naa\\s+ip\\s+address\\s+enti$");
    private static final Pattern VERSION = Pattern.compile("^(?:what|which)\\s+(?:android\\s+)?version\\s+(?:of android\\s+)?(?:is this|is my phone|am i on|do i have|is it)$|^(?:what|which)\\s+android\\s+(?:version\\s+)?(?:is this|am i on|do i have|is my phone on)$|^android\\s+version\\s+(?:kya|kaunsa|konsa)\\s+hai$");
    private static final Pattern MODEL = Pattern.compile("^(?:which|what)\\s+(?:phone|mobile|model)\\s+(?:is this|do i have|am i using)$|^(?:what's|what is)\\s+my\\s+(?:phone|phone model|mobile)$|^(?:ye|yeh)\\s+(?:kaunsa|konsa)\\s+(?:phone|mobile)\\s+hai$");

    private static final Pattern SOUND = Pattern.compile("^(?:what's|what is|how loud is)\\s+(?:the\\s+|my\\s+)?(?:volume|ringer|ringer volume|sound)(?:\\s+level)?$|^(?:is|is my)\\s+(?:the\\s+)?(?:phone|ringer|mobile)\\s+(?:on\\s+)?(?:silent|vibrate|mute|muted)$"
            + "|^(?:volume|awaaz|aawaz|awaz)\\s+(?:kitna|kitni)\\s+(?:hai|he)$|^(?:kya\\s+)?(?:phone|mobile)\\s+(?:silent|vibrate|mute)\\s+(?:pe|par|mein|me)\\s+hai(?:\\s+kya)?$|^volume\\s+entha\\s+undi$|^phone\\s+(?:silent|vibrate)\\s+lo\\s+unda$");
    private static final Pattern DND = Pattern.compile("^(?:is|is my)\\s+(?:the\\s+)?(?:dnd|do not disturb)(?:\\s+mode)?\\s+(?:on|turned on|enabled)$|^(?:dnd|do not disturb)\\s+(?:on hai|chalu hai|laga hai)(?:\\s+kya)?$|^dnd\\s+on\\s+lo\\s+unda$");
    private static final Pattern BRIGHT = Pattern.compile("^(?:what's|what is)\\s+(?:the\\s+|my\\s+)?(?:screen\\s+)?brightness(?:\\s+level)?$|^how bright is (?:the|my) screen$|^brightness\\s+(?:kitni|kitna)\\s+(?:hai|he)$|^brightness\\s+entha\\s+undi$");
    private static final Pattern BT = Pattern.compile("^(?:is|is my|is the)\\s+(?:phone's\\s+|phones\\s+)?bluetooth\\s+(?:on|turned on|enabled|switched on|connected)$|^(?:kya\\s+)?bluetooth\\s+(?:on hai|chalu hai|on he)(?:\\s+kya)?$"
            + "|^bluetooth\\s+(?:on\\s+lo\\s+)?(?:unda|undaa|undha)$");
    private static final Pattern LOC = Pattern.compile("^(?:is|is my|is the)\\s+(?:location|gps)(?:\\s+services?)?\\s+(?:on|turned on|enabled|switched on)$|^(?:kya\\s+)?(?:location|gps)\\s+(?:on hai|chalu hai|on he)(?:\\s+kya)?$"
            + "|^(?:location|gps)\\s+(?:on\\s+lo\\s+)?(?:unda|undaa|undha)$");
    private static final Pattern SLOW = Pattern.compile("^is my phone slow$|^(?:clear|clean|empty|free)(?:\\s+up)?\\s+(?:my\\s+|the\\s+|phone\\s+)?(?:ram|phone memory|memory)(?:\\s+(?:now|please))?$");
    private static final Pattern HEAT = Pattern.compile("^is my phone hot$");
    private static final Pattern CHARGE_TIME = Pattern.compile("^how long (?:until|till|before|for|will it take for) (?:the |my )?(?:phone |battery |it )?(?:is |to be |to get )?(?:fully charged|full|charged|charge fully)$|^when will (?:the|my) (?:phone|battery) be (?:fully )?(?:charged|full)$"
            + "|^(?:full charge|poora charge|pura charge|battery full)\\s+(?:kab|kitni der mein)\\s+(?:hoga|ho jayega|hogi|ho jayegi)$|^(?:full charge|charge full|battery full)\\s+(?:eppudu|entha sepu lo)\\s+(?:avtundi|avutundi)$"
            + "|^(?:how long|how much time|time) (?:to|till|until|left to|left for|left till|left until) (?:a |the )?(?:full charge|fully charged|full battery|100(?: percent|%)?)$"
            + "|^(?:charge|charging|phone|battery)\\s+(?:kab tak|kitni der mein|kab)\\s+(?:hoga|hogi|ho jayega|ho jayegi|full hoga|full hogi|poora hoga)$");

    private static final String[] WORDS = {"wifi", "wi fi", "net", "data", "online", "connected", "ram", "memory", "android", "phone", "mobile", "model",
            "volume", "awaaz", "aawaz", "awaz", "ringer", "sound", "dnd", "disturb", "bright", "charge", "full", "bluetooth", "location", "gps", "ip"};

    /** {"INFO", "moto14:status", "net" | "ram" | "version" | "model" | "sound" | "dnd" | "brightness" | "chargetime"}, or null. */
    static String[] parse(String t) {
        if (t.length() > 50) return null;
        boolean maybe = false;
        for (String w : WORDS) if (t.contains(w)) { maybe = true; break; }
        if (!maybe) return null;
        if (NET.matcher(t).matches()) return info("net");
        if (RAM.matcher(t).matches()) return info("ram");
        if (IP.matcher(t).matches()) return info("ip");
        if (VERSION.matcher(t).matches()) return info("version");
        if (MODEL.matcher(t).matches()) return info("model");
        if (SOUND.matcher(t).matches()) return info("sound");
        if (DND.matcher(t).matches()) return info("dnd");
        if (BRIGHT.matcher(t).matches()) return info("brightness");
        if (CHARGE_TIME.matcher(t).matches()) return info("chargetime");
        if (BT.matcher(t).matches()) return info("bluetooth");
        if (LOC.matcher(t).matches()) return info("location");
        if (SLOW.matcher(t).matches()) return info("slow");
        if (HEAT.matcher(t).matches()) return info("heat");
        return null;
    }

    private static String[] info(String what) { return new String[]{"INFO", "moto14:status", what}; }

    /** The spoken answer. */
    static String answer(Context c, String what) {
        switch (what) {
            case "ram": {
                ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                return ramWords(mi.availMem, mi.totalMem);
            }
            case "bluetooth": // the system's own setting: no Bluetooth permission needed to read it
                return onOffWords("Bluetooth", Settings.Global.getInt(c.getContentResolver(), Settings.Global.BLUETOOTH_ON, 0) == 1);
            case "location": {
                android.location.LocationManager lm = (android.location.LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
                boolean on = Build.VERSION.SDK_INT >= 28 ? lm != null && lm.isLocationEnabled()
                        : Settings.Secure.getInt(c.getContentResolver(), Settings.Secure.LOCATION_MODE, 0) != 0;
                return onOffWords("Location", on);
            }
            case "ip": return ipWords(localIp());
            case "version": return "Boss, this phone runs Android " + Build.VERSION.RELEASE + ".";
            case "model": return "Boss, this is a " + modelName(Build.MANUFACTURER, Build.MODEL) + ".";
            case "sound": {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                return soundWords(am.getRingerMode(), percent(am.getStreamVolume(AudioManager.STREAM_RING), am.getStreamMaxVolume(AudioManager.STREAM_RING)),
                        percent(am.getStreamVolume(AudioManager.STREAM_MUSIC), am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)));
            }
            case "dnd": {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                return dndWords(nm != null && nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL);
            }
            case "brightness": {
                int v = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
                int mode = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                return brightnessWords(v < 0 ? -1 : percent(v, 255), mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
            }
            case "slow": { // "my phone is slow": how much memory is free, and the one step that helps; nothing is closed without asking
                ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                return slowWords(mi.availMem, mi.totalMem, mi.lowMemory);
            }
            case "heat": { // "is my phone hot", "phone garam ho raha hai": the battery's own reading, no permission
                Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (b == null) return "Boss, I can't read the phone's temperature.";
                return heatWords(b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1000) / 10.0,
                        b.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) == BatteryManager.BATTERY_HEALTH_OVERHEAT);
            }
            case "chargetime": {
                BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
                long ms = Build.VERSION.SDK_INT >= 28 ? bm.computeChargeTimeRemaining() : -1;
                return chargeTimeWords(bm.isCharging(), bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), ms);
            }
            default: return netWords(network(c));
        }
    }

    /** "wifi", "data", "other" or "none". */
    private static String network(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (nc == null || !nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "none";
        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "wifi";
        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "data";
        return "other";
    }

    static String netWords(String kind) {
        switch (kind) {
            case "wifi": return "Boss, you're online on Wi-Fi.";
            case "data": return "Boss, you're online on mobile data, not Wi-Fi.";
            case "other": return "Boss, you're online.";
            default: return "Boss, the phone isn't connected to the internet right now.";
        }
    }

    /** Battery temperature in Celsius, and whether Android says it is overheating. */
    static String heatWords(double celsius, boolean overheat) {
        if (celsius < -50) return "Boss, I can't read the phone's temperature.";
        String deg = String.valueOf(Math.round(celsius));
        if (overheat || celsius >= 43) return "Boss, the battery is " + deg + " degrees, that's hot. Let it cool: unplug the charger and close games or the camera for a while.";
        if (celsius >= 38) return "Boss, the battery is " + deg + " degrees, a bit warm. It's fine, but heavy apps or charging while using it make it warmer.";
        return "Boss, the battery is " + deg + " degrees, that's normal.";
    }

    static String onOffWords(String what, boolean on) {
        return "Boss, " + what + " is " + (on ? "on." : "off. Say turn on " + what.toLowerCase(Locale.ROOT) + " if you want it.");
    }

    static int percent(int v, int max) { return max <= 0 ? 0 : Math.round(v * 100f / max); }

    static String soundWords(int ringerMode, int ringPct, int mediaPct) {
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) return "Boss, the phone is on silent. Media volume is " + mediaPct + "%.";
        if (ringerMode == AudioManager.RINGER_MODE_VIBRATE) return "Boss, the phone is on vibrate. Media volume is " + mediaPct + "%.";
        return "Boss, the ringer is at " + ringPct + "% and media volume is " + mediaPct + "%.";
    }

    /** The phone's own IPv4 address on the network it's on (not the public one), or null when offline. */
    private static String localIp() {
        try {
            for (java.net.NetworkInterface ni : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (java.net.InetAddress a : java.util.Collections.list(ni.getInetAddresses()))
                    if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
            }
        } catch (Exception ignored) { /* no network list: treated as offline below */ }
        return null;
    }

    static String ipWords(String ip) {
        return ip == null ? "Boss, you're not on a network right now, so the phone has no IP address."
                : "Boss, your phone's address on this network is " + ip + ". That's the local address, not the public one.";
    }

    static String dndWords(boolean on) { return on ? "Boss, Do Not Disturb is on." : "Boss, Do Not Disturb is off."; }

    static String brightnessWords(int pct, boolean auto) {
        if (pct < 0) return auto ? "Boss, brightness is set to automatic." : "Boss, I couldn't read the brightness.";
        return "Boss, brightness is at about " + pct + "%" + (auto ? ", set to automatic." : ".");
    }

    static String chargeTimeWords(boolean charging, int level, long ms) {
        if (level >= 100) return "Boss, the battery is already full.";
        if (!charging) return "Boss, the phone isn't charging right now. Battery is at " + level + "%.";
        if (ms <= 0) return "Boss, it's charging and at " + level + "%. The phone doesn't say how long it will take.";
        long min = Math.max(1, Math.round(ms / 60000.0));
        String time = min < 60 ? min + (min == 1 ? " minute" : " minutes") : (min / 60) + (min / 60 == 1 ? " hour" : " hours") + (min % 60 == 0 ? "" : " " + (min % 60) + " minutes");
        return "Boss, it's at " + level + "% and should be full in about " + time + ".";
    }

    static String slowWords(long free, long total, boolean low) {
        String ram = String.format(Locale.ENGLISH, "%.1f GB of %.0f GB", free / 1e9, Math.ceil(total / 1e9));
        if (low || free < total / 6) return "Boss, memory is nearly full: only " + ram + " is free. Say 'close all apps' and the phone should feel faster.";
        return "Boss, " + ram + " of memory is free, so memory isn't the problem. Restarting the phone or closing the app that's stuck usually helps.";
    }

    static String ramWords(long free, long total) {
        return String.format(Locale.ENGLISH, "Boss, about %.1f GB of %.0f GB memory is free.", free / 1e9, Math.ceil(total / 1e9));
    }

    /** "Motorola edge 50", never "motorola motorola edge 50". */
    static String modelName(String maker, String model) {
        String m = model == null ? "" : model.trim(), k = maker == null ? "" : maker.trim();
        if (k.isEmpty() || m.toLowerCase(Locale.ROOT).startsWith(k.toLowerCase(Locale.ROOT))) return m.isEmpty() ? "phone" : m;
        return Character.toUpperCase(k.charAt(0)) + k.substring(1) + " " + m;
    }
}
