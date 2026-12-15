package com.growthos.jarvis;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Process;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Screen time for one app, like Motorola's and Digital Wellbeing's: "how long have I used Instagram today",
 * "YouTube screen time", "aaj instagram kitna chalaya", "which apps did I use most today". Counted from Android's own
 * app-use log since midnight, only when asked (nothing runs in the background and nothing is stored). The phone asks
 * the user once to allow "Usage access" for Jarvis; until then Jarvis opens that page and says so.
 */
final class AppUsage {
    private AppUsage() { }

    private static final String TODAY = "(?:\\s+(?:today|so far|today so far|aaj|ivala|eeroju))?";
    private static final String APP = "(?:the\\s+)?([a-z0-9][a-z0-9 .&'+-]{1,30}?)(?:\\s+app)?";
    private static final Pattern ONE = Pattern.compile(
            "^how (?:long|much time|many hours|many minutes) (?:have i (?:used|been using|spent on)|did i (?:use|spend on|spend using)|was i on|i (?:used|spent on)) "
            + APP + TODAY + "$"
            + "|^how much (?:have i|did i) used? " + APP + TODAY + "$"
            + "|^(?:(?:show|tell|give|check)\\s+(?:me\\s+)?)?(?:my\\s+)?" + APP + " (?:screen time|app usage|usage today)" + TODAY + "$"
            + "|^(?:show |tell me |what(?:'s| is) )?(?:my\\s+)?(?:screen time|usage|time spent) (?:for|on|of|in) " + APP + TODAY + "$"
            + "|^(?:aaj\\s+)?(?:maine\\s+)?" + APP + " (?:pe|par|mein)?\\s*(?:aaj\\s+)?(?:kitna|kitni der|kitne ghante|kitna time) (?:chalaya|use kiya|dekha|bitaya|lagaya|chala)(?: hai)?$"
            + "|^(?:ivala|eeroju)\\s+" + APP + " (?:entha sepu|enni gantalu) (?:vaadanu|chusanu|vadanu)$");
    private static final Pattern TOP = Pattern.compile("^(?:which|what) apps? (?:did i use|have i used|do i use|i used)(?: the)? most" + TODAY + "$"
            + "|^(?:my\\s+|show my\\s+|show me my\\s+)?(?:most used|top) apps" + TODAY + "$|^where did my time go" + TODAY + "$"
            + "|^(?:aaj\\s+)?sabse zyada kaun sa app (?:chalaya|use kiya)(?: aaj)?$");
    /** Words that are not an app ("how long have I used my phone" stays the screen time page). */
    private static final Pattern NOT_APP = Pattern.compile("^(?:my |the |this )?(?:phone|mobile|screen|time|it|this|that|apps?|all apps|everything)$|^(?:how|what|whats|when|where|which|who|why|much|total|today|show|open|check|see|tell|give|my|me|daily|weekly)\\b.*");

    /** {"INFO", "moto14:usage", app ("" = the most used apps)}, or null. */
    static String[] parse(String t) {
        if (t == null) return null;
        if ((t.contains("most") || t.contains("top") || t.contains("time go") || t.contains("sabse")) && TOP.matcher(t).matches()) return new String[]{"INFO", "moto14:usage", ""};
        if (!(t.contains("how") || t.contains("time") || t.contains("usage") || t.contains("kitn") || t.contains("entha") || t.contains("enni"))) return null;
        Matcher m = ONE.matcher(t);
        if (!m.matches()) return null;
        String app = null;
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) { app = m.group(i).trim(); break; }
        if (app == null || app.isEmpty() || NOT_APP.matcher(app).matches()) return null;
        return new String[]{"INFO", "moto14:usage", app};
    }

    /** Runs "moto14:usage" on the main thread. */
    static void run(WakeWordService s, String heard, String app, Runnable done) {
        if (!allowed(s)) {
            s.remember(heard, "screen time: usage access off");
            AppOpener.open(s, new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            s.say("Boss, to count screen time I need usage access. Turn it on for Jarvis on this page, then ask me again.", done);
            return;
        }
        List<AppMatcher.App> apps = s.launcherApps();
        Map<String, Long> used = today(s);
        if (app.isEmpty()) {
            List<String[]> top = new ArrayList<>();
            String home = home(s);
            for (Map.Entry<String, Long> e : used.entrySet()) {
                String pkg = e.getKey();
                if (pkg.equals(s.getPackageName()) || pkg.equals(home)) continue;
                String label = label(apps, pkg);
                if (label != null) top.add(new String[]{label, String.valueOf(e.getValue())});
            }
            s.remember(heard, "most used apps today");
            s.say(topWords(top), done);
            return;
        }
        AppMatcher.App a = AppMatcher.match(app, apps);
        if (a == null) { s.remember(heard, "screen time: no app " + app); s.say("Boss, I couldn't find an app called " + app + " on this phone.", done); return; }
        Long ms = used.get(a.packageName);
        s.remember(heard, "screen time " + a.label);
        s.say(oneWords(a.label, ms == null ? 0 : ms), done);
    }

    static boolean allowed(Context c) {
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            return ops != null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static String home(Context c) {
        try {
            android.content.pm.ResolveInfo r = c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
            return r == null || r.activityInfo == null ? "" : r.activityInfo.packageName;
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String label(List<AppMatcher.App> apps, String pkg) {
        for (AppMatcher.App a : apps) if (a.packageName.equals(pkg)) return a.label;
        return null;
    }

    /** Milliseconds in front, per app, since midnight. */
    static Map<String, Long> today(Context c) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
        long from = cal.getTimeInMillis(), now = System.currentTimeMillis();
        Tally tally = new Tally(from);
        UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return tally.sum;
        UsageEvents ev = usm.queryEvents(from, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev != null && ev.hasNextEvent()) {
            ev.getNextEvent(e);
            tally.add(e.getPackageName(), e.getEventType(), e.getTimeStamp());
        }
        return tally.finish(now);
    }

    /**
     * Pure: adds up time in front from the app-use log. 1 = came to the front, 2 = left it (Android's MOVE_TO_FOREGROUND
     * and MOVE_TO_BACKGROUND, the same numbers as ACTIVITY_RESUMED and ACTIVITY_PAUSED). Only one app is in front at a
     * time, so a new app coming to the front ends the last one; an app that left before "from" is not counted.
     */
    static final class Tally {
        final Map<String, Long> sum = new HashMap<>();
        private final long from;
        private String open;
        private long since;

        Tally(long from) { this.from = from; }

        void add(String pkg, int type, long time) {
            if (pkg == null) return;
            if (type == 1) {
                if (pkg.equals(open)) return; // another screen of the same app
                close(time);
                open = pkg;
                since = Math.max(time, from);
            } else if (type == 2 && pkg.equals(open)) {
                close(time);
            }
        }

        private void close(long time) {
            if (open != null && time > since) sum.put(open, sum.getOrDefault(open, 0L) + (time - since));
            open = null;
        }

        Map<String, Long> finish(long now) { close(now); return sum; }
    }

    /** "1 hour 20 minutes", "45 minutes", "less than a minute". */
    static String length(long ms) {
        long min = ms / 60000, h = min / 60, m = min % 60;
        if (min < 1) return "less than a minute";
        String hours = h == 0 ? "" : h + (h == 1 ? " hour" : " hours");
        String mins = m == 0 ? "" : m + (m == 1 ? " minute" : " minutes");
        return (hours + " " + mins).trim();
    }

    static String oneWords(String label, long ms) {
        if (ms <= 0) return "Boss, you haven't used " + label + " today.";
        return "Boss, you've used " + label + " for " + length(ms) + " today.";
    }

    /** Pure: top = {label, ms}; the three most used, busiest first. */
    static String topWords(List<String[]> top) {
        List<String[]> l = new ArrayList<>(top);
        l.removeIf(x -> Long.parseLong(x[1]) < 60000);
        l.sort((a, b) -> Long.compare(Long.parseLong(b[1]), Long.parseLong(a[1])));
        if (l.isEmpty()) return "Boss, you've hardly used any apps today.";
        StringBuilder b = new StringBuilder("Boss, today you used ").append(l.get(0)[0]).append(" most, ").append(length(Long.parseLong(l.get(0)[1])));
        for (int i = 1; i < Math.min(3, l.size()); i++) b.append(i == Math.min(3, l.size()) - 1 ? ", and then " : ", then ").append(l.get(i)[0]).append(", ").append(length(Long.parseLong(l.get(i)[1])));
        return b.append(".").toString();
    }
}
