package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ChangedPackages;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Installed apps with an icon in the app drawer, for "open YouTube" and the brain.
 *
 * Every spoken command asks for this list on the main thread, so it must be quick. Reading every app's label is the
 * slow part (hundreds of ms on a busy phone), so labels are kept, and after the 2 minute cache runs out Android's
 * "which packages changed" counter is asked first (one cheap call): nothing installed, removed or updated means the
 * list is still right and is kept. When something changed, only the changed apps' labels are read again.
 */
final class LauncherApps {
    private LauncherApps() {}

    private static volatile List<AppMatcher.App> cache;
    private static long cacheAt, fullAt;
    /** Android's package change counter when the list was read; -1 unknown. */
    private static int sequence = -1;
    /** Labels already read, by "package/activity". */
    private static Map<String, String> labels = new HashMap<>();
    static final long CACHE_MS = 2 * 60 * 1000;
    /** Every label is read again at least this often (a language change renames apps). */
    static final long FULL_RELOAD_MS = 30 * 60 * 1000;

    enum Refresh { KEEP, LABELS_KEPT, FULL }

    /**
     * What to do when the list is asked for (plain Java, unit-tested). age / fullAge = ms since the list / every label
     * was last read; changed = packages changed since then, empty when none, null when Android can't tell.
     */
    static Refresh refresh(boolean haveList, long age, long fullAge, Set<String> changed) {
        if (!haveList || fullAge >= FULL_RELOAD_MS) return Refresh.FULL;
        if (age < CACHE_MS) return Refresh.KEEP;
        if (changed != null && changed.isEmpty()) return Refresh.KEEP;
        return Refresh.LABELS_KEPT;
    }

    /** May a label read earlier be used again for this app? Not when its package changed or Android can't tell. */
    static boolean reuseLabel(String known, String pkg, Set<String> changed) {
        return known != null && changed != null && !changed.contains(pkg);
    }

    static synchronized List<AppMatcher.App> get(Context c) {
        Learning.load(c); // learned app names, before anyone matches a name
        long now = SystemClock.elapsedRealtime();
        boolean have = cache != null;
        if (have && now - cacheAt < CACHE_MS && now - fullAt < FULL_RELOAD_MS) return cache;
        PackageManager pm = c.getPackageManager();
        Set<String> changed = have ? changedSince(pm, sequence) : null;
        Refresh r = refresh(have, now - cacheAt, now - fullAt, changed);
        if (r == Refresh.KEEP) { cacheAt = now; return cache; }
        if (r == Refresh.FULL) { labels = new HashMap<>(); changed = null; fullAt = now; }
        int seqNow = currentSequence(pm); // read before the list: a change made while reading is seen next time
        cache = Collections.unmodifiableList(load(pm, changed));
        SearchPlace.installed = cache; // "search X in Y": Y is the app only when it is one
        sequence = seqNow;
        cacheAt = now;
        return cache;
    }

    /** The name of an app in the list read last, or null. Reads nothing itself, so any thread may ask. */
    static String known(String pkg) {
        List<AppMatcher.App> list = cache;
        if (list != null) for (AppMatcher.App a : list) if (a.packageName.equals(pkg)) return a.label;
        return null;
    }

    /** Packages changed after seq; empty = none; null = unknown. */
    private static Set<String> changedSince(PackageManager pm, int seq) {
        if (seq < 0) return null;
        try {
            ChangedPackages ch = pm.getChangedPackages(seq);
            if (ch == null) return Collections.emptySet();
            List<String> names = ch.getPackageNames();
            return names == null ? null : new HashSet<>(names);
        } catch (RuntimeException ex) { ErrorLog.ignored("LauncherApps.changedSince", ex); return null; }
    }

    /** Android's package change counter now: 0 when nothing changed since boot, -1 when it can't be read. */
    private static int currentSequence(PackageManager pm) {
        try {
            ChangedPackages ch = pm.getChangedPackages(0);
            return ch == null ? 0 : ch.getSequenceNumber();
        } catch (RuntimeException ex) { ErrorLog.ignored("LauncherApps.currentSequence", ex); return -1; }
    }

    /** changed: packages whose labels must be read again (null = read every label). */
    private static List<AppMatcher.App> load(PackageManager pm, Set<String> changed) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppMatcher.App> apps = new ArrayList<>();
        Map<String, String> seen = new HashMap<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            if (r.activityInfo == null || !r.activityInfo.enabled) continue;
            String pkg = r.activityInfo.packageName, key = pkg + "/" + r.activityInfo.name;
            String label = labels.get(key);
            if (!reuseLabel(label, pkg, changed)) {
                CharSequence l = r.loadLabel(pm);
                label = l == null ? null : l.toString();
            }
            if (label == null) continue;
            seen.put(key, label);
            apps.add(new AppMatcher.App(label, pkg));
        }
        labels = seen; // removed apps' labels go
        return apps;
    }
}
