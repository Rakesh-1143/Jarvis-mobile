package com.growthos.jarvis;

import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.Build;
import android.provider.Settings;
import java.util.Calendar;
import java.util.regex.Pattern;

/**
 * "How much data have I used today", "what's my data usage this month", "aaj kitna data use hua": Jarvis says the
 * mobile data and Wi-Fi used, read from the phone's own counters only when asked. It needs the same "Usage access"
 * as screen time; without it, or on phones older than Android 10, Jarvis opens the phone's data usage page instead.
 */
final class DataUsage {
    private DataUsage() { }

    private static final String WHEN = "(?:\\s+(today|this month|so far|so far today|this month so far))?";
    private static final Pattern ASK = Pattern.compile(
            "^how much (?:mobile\\s+|internet\\s+|net\\s+)?(?:data|internet) (?:did i|have i|i have|i've|i) (?:use|used)" + WHEN + "$"
            + "|^(?:what(?:'s| is) )?(?:my\\s+)?(?:mobile\\s+)?data usage" + WHEN.replace("(today", "(?:for\\s+)?(today") + "$"
            + "|^(?:what(?:'s| is) )?(?:my\\s+)?(?:mobile\\s+)?data (?:used|use)" + WHEN + "$"
            + "|^(aaj|is mahine|ivvala|ee roju)?\\s*(?:kitna\\s+)?(?:mobile\\s+|net\\s+|internet\\s+)?data\\s+(?:kitna|entha|enta)?\\s*(?:use|kharch|kharcha|vaadanu|vadanu)\\s*(?:hua|ho gaya|hua hai|kiya|ayyindi|aindi|chesanu)?$");
    /** "how much data is left", "check my data balance", "kitna data bacha hai": the plan's balance is only in the network's app. */
    private static final Pattern LEFT = Pattern.compile("^(?:how much (?:mobile\\s+)?data (?:is |do i have )?(?:left|remaining|balance)(?: today)?|(?:check |what(?:'s| is) |tell me )?(?:my\\s+)?(?:mobile\\s+)?data (?:balance|left|remaining)"
            + "|(?:mera\\s+)?(?:kitna\\s+)?data\\s+(?:kitna\\s+)?(?:bacha|baki|baaki)(?:\\s+hai)?|(?:naa\\s+)?data\\s+(?:entha|enta)\\s+(?:undi|migilindi|migindi))$");
    static final String LEFT_TIP = " For what's left on your plan, open your network's app, like MyJio, Airtel Thanks or Vi.";

    /** "my data usage" alone is the data usage page, as before. */
    private static final Pattern PAGE = Pattern.compile("^(?:show|check|open)\\s+.*|^(?:my\\s+)?(?:mobile\\s+)?data usage$");

    /** {"INFO", "moto14:data", "today" | "month"}, or null. */
    static String[] parse(String t) {
        if (t == null || !t.contains("data") && !t.contains("internet")) return null;
        if (LEFT.matcher(t).matches()) return new String[]{"INFO", "moto14:data", "left"};
        java.util.regex.Matcher m = ASK.matcher(t);
        if (!m.matches() || PAGE.matcher(t).matches()) return null;
        String when = "";
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) { when = m.group(i); break; }
        return new String[]{"INFO", "moto14:data", when.contains("month") || when.contains("mahine") ? "month" : "today"};
    }

    /** Runs "moto14:data" on the main thread. */
    static void run(WakeWordService s, String heard, String when, Runnable done) {
        boolean month = when.equals("month");
        long[] used = Build.VERSION.SDK_INT >= 29 && AppUsage.allowed(s) ? bytes(s, month) : null;
        if (used == null) {
            s.remember(heard, "data usage page");
            AppOpener.open(s, new Intent(Build.VERSION.SDK_INT >= 28 ? Settings.ACTION_DATA_USAGE_SETTINGS : Settings.ACTION_DATA_ROAMING_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            s.say((Build.VERSION.SDK_INT >= 29 ? "Here's your data usage, Boss. To have me say it, turn on usage access for Jarvis in Settings." : "Here's your data usage, Boss.") + (when.equals("left") ? LEFT_TIP : ""), done);
            return;
        }
        s.remember(heard, "data used " + when);
        s.say(words(used[0], used[1], month) + (when.equals("left") ? LEFT_TIP : ""), done);
    }

    /** {mobile bytes, Wi-Fi bytes} since midnight or the 1st of the month, or null when the phone won't say. */
    static long[] bytes(Context c, boolean month) {
        Calendar cal = Calendar.getInstance();
        if (month) cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
        long from = cal.getTimeInMillis(), now = System.currentTimeMillis();
        try {
            NetworkStatsManager nsm = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
            if (nsm == null) return null;
            return new long[]{total(nsm, ConnectivityManager.TYPE_MOBILE, from, now), total(nsm, ConnectivityManager.TYPE_WIFI, from, now)};
        } catch (Exception e) { // SecurityException, RemoteException
            return null;
        }
    }

    private static long total(NetworkStatsManager nsm, int type, long from, long now) throws android.os.RemoteException {
        NetworkStats.Bucket b = nsm.querySummaryForDevice(type, null, from, now);
        return b == null ? 0 : Math.max(0, b.getRxBytes()) + Math.max(0, b.getTxBytes());
    }

    /** "1.2 GB", "350 MB", "less than 1 MB". */
    static String size(long bytes) {
        long mb = bytes / (1024 * 1024);
        if (mb < 1) return "less than 1 MB";
        if (mb < 1024) return mb + " MB";
        long tenths = Math.round(bytes * 10.0 / (1024.0 * 1024 * 1024));
        return (tenths % 10 == 0 ? String.valueOf(tenths / 10) : tenths / 10 + "." + tenths % 10) + " GB";
    }

    static String words(long mobile, long wifi, boolean month) {
        String when = month ? "this month" : "today";
        if (mobile < 1024 * 1024 && wifi < 1024 * 1024) return "Boss, you've hardly used any data " + when + ".";
        if (wifi < 1024 * 1024) return "Boss, " + when + " you've used " + size(mobile) + " of mobile data.";
        if (mobile < 1024 * 1024) return "Boss, " + when + " you've used " + size(wifi) + " on Wi-Fi and almost no mobile data.";
        return "Boss, " + when + " you've used " + size(mobile) + " of mobile data and " + size(wifi) + " on Wi-Fi.";
    }
}
