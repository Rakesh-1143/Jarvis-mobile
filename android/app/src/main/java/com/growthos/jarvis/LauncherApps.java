package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Installed apps with an icon in the app drawer, for "open YouTube" and the brain. */
final class LauncherApps {
    private LauncherApps() {}

    private static List<AppMatcher.App> cache;
    private static long cacheAt;
    private static final long CACHE_MS = 2 * 60 * 1000;

    /** Cached for 2 minutes: reading every label is slow on a busy phone. */
    static synchronized List<AppMatcher.App> get(Context c) {
        Learning.load(c); // learned app names, before anyone matches a name
        long now = SystemClock.elapsedRealtime();
        if (cache != null && now - cacheAt < CACHE_MS) return cache;
        cache = Collections.unmodifiableList(load(c));
        cacheAt = now;
        return cache;
    }

    private static List<AppMatcher.App> load(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppMatcher.App> apps = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            if (r.activityInfo == null || !r.activityInfo.enabled) continue;
            CharSequence label = r.loadLabel(pm);
            if (label != null) apps.add(new AppMatcher.App(label.toString(), r.activityInfo.packageName));
        }
        return apps;
    }
}
