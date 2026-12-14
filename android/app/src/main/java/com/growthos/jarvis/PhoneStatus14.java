package com.growthos.jarvis;

import android.app.ActivityManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Quick questions about the phone answered on the phone, with no AI and nothing kept running: "am I on wifi",
 * "is my data on", "am I online", "how much RAM is free", "what Android version is this", "which phone is this".
 * Each answer reads the system once when asked.
 */
final class PhoneStatus14 {
    private PhoneStatus14() { }

    private static final Pattern NET = Pattern.compile("^(?:is|am i|are we)\\s+(?:my\\s+|the\\s+)?(?:connected to (?:the )?)?(wifi|wi fi|internet|mobile data|data|online|on wifi|on the internet|on data)(?:\\s+(?:on|working|connected))?$"
            + "|^(?:is|am i)\\s+(?:my\\s+)?(?:phone\\s+)?(?:connected|online)(?:\\s+to\\s+(?:the\\s+)?(wifi|internet))?$|^(?:what|which)\\s+(?:network|connection)\\s+am i on$"
            + "|^(?:net|internet|wifi|data)\\s+(?:chal raha hai|chalu hai|on hai|connected hai)(?:\\s+kya)?$|^(?:kya\\s+)?(?:net|internet|wifi)\\s+(?:hai|chal raha hai)(?:\\s+kya)?$"
            + "|^(?:net|internet|wifi|data)\\s+(?:unda|undaa|vastunda|on lo unda|connect ayyinda)$");
    private static final Pattern RAM = Pattern.compile("^(?:how much|how much free)\\s+(?:ram|memory)\\s+(?:is\\s+)?(?:free|left|available|is free|do i have)$|^(?:how much|what's my|what is my)\\s+(?:free\\s+)?ram$|^(?:ram|memory)\\s+(?:kitni|kitna)\\s+(?:free|khali|bachi)\\s+(?:hai|he)$|^ram\\s+entha\\s+free\\s+undi$");
    private static final Pattern VERSION = Pattern.compile("^(?:what|which)\\s+(?:android\\s+)?version\\s+(?:of android\\s+)?(?:is this|is my phone|am i on|do i have|is it)$|^(?:what|which)\\s+android\\s+(?:version\\s+)?(?:is this|am i on|do i have|is my phone on)$|^android\\s+version\\s+(?:kya|kaunsa|konsa)\\s+hai$");
    private static final Pattern MODEL = Pattern.compile("^(?:which|what)\\s+(?:phone|mobile|model)\\s+(?:is this|do i have|am i using)$|^(?:what's|what is)\\s+my\\s+(?:phone|phone model|mobile)$|^(?:ye|yeh)\\s+(?:kaunsa|konsa)\\s+(?:phone|mobile)\\s+hai$");

    private static final String[] WORDS = {"wifi", "wi fi", "net", "data", "online", "connected", "ram", "memory", "android", "phone", "mobile", "model"};

    /** {"INFO", "moto14:status", "net" | "ram" | "version" | "model"}, or null. */
    static String[] parse(String t) {
        if (t.length() > 50) return null;
        boolean maybe = false;
        for (String w : WORDS) if (t.contains(w)) { maybe = true; break; }
        if (!maybe) return null;
        if (NET.matcher(t).matches()) return info("net");
        if (RAM.matcher(t).matches()) return info("ram");
        if (VERSION.matcher(t).matches()) return info("version");
        if (MODEL.matcher(t).matches()) return info("model");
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
            case "version": return "Boss, this phone runs Android " + Build.VERSION.RELEASE + ".";
            case "model": return "Boss, this is a " + modelName(Build.MANUFACTURER, Build.MODEL) + ".";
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
