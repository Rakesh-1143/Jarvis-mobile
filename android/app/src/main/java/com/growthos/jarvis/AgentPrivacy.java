package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONObject;

/**
 * Privacy controls for screen jobs, like openSkydive's and Freefall's "Private mode" and UllrAI's excluded apps:
 *  - Private mode ("private mode for WhatsApp"): screen jobs may only look at and act in that one app (and the home
 *    screen, to get there). Any other app on screen stops the job. Jobs aren't kept in the history meanwhile.
 *    "Private mode off" ends it.
 *  - Excluded apps ("never use Gmail in screen jobs"): the agent stops instead of reading or acting there, on top of the
 *    money and password apps it never touches. "Allow Gmail in screen jobs" takes an app off the list.
 * Settings stay on the phone. These only ever add limits; they never open up a money or password app.
 */
final class AgentPrivacy {
    static final String KEY_PRIVATE = "agent_private_app", KEY_EXCLUDED = "agent_excluded_apps";
    static final int MAX_EXCLUDED = 20;

    private AgentPrivacy() { }

    /** {package, label} of the private-mode app, or null when private mode is off. */
    static String[] privateApp(Context c) {
        if (c == null) return null;
        String v = WakeWordService.prefs(c).getString(KEY_PRIVATE, "");
        int bar = v.indexOf('|');
        return bar <= 0 ? null : new String[] {v.substring(0, bar), v.substring(bar + 1)};
    }

    static void setPrivate(Context c, String pkg, String label) {
        WakeWordService.prefs(c).edit().putString(KEY_PRIVATE, pkg == null ? "" : pkg + "|" + (label == null ? pkg : label)).apply();
    }

    static JSONObject excluded(Context c) {
        try { return new JSONObject(WakeWordService.prefs(c).getString(KEY_EXCLUDED, "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static void saveExcluded(Context c, JSONObject o) { WakeWordService.prefs(c).edit().putString(KEY_EXCLUDED, o.toString()).apply(); }

    /** Why the job must stop on this screen, or null when it may go on. Called before every look at the screen. */
    static String refuse(Context c, AccessibilityNodeInfo root) {
        if (c == null || root == null || root.getPackageName() == null) return null;
        String pkg = root.getPackageName().toString();
        return refusal(pkg, privateApp(c), excluded(c), isHome(c, pkg) || pkg.equals(c.getPackageName()));
    }

    /** True when pkg is the home screen (a launcher). Settings has a stand-in for it, shown only while the phone starts: not counted. */
    static boolean isHome(Context c, String pkg) {
        if (pkg == null || pkg.equals("com.android.settings")) return false;
        try {
            for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0))
                if (r.activityInfo != null && pkg.equals(r.activityInfo.packageName)) return true;
            return false;
        } catch (RuntimeException e) { return false; }
    }

    // ---------- pure ----------

    /** The words that stop a job in pkg, or null. homeOrOwn: the home screen or Jarvis itself (allowed in private mode). */
    static String refusal(String pkg, String[] priv, JSONObject excluded, boolean homeOrOwn) {
        if (pkg == null) return null;
        if (excluded != null && excluded.has(pkg))
            return "Boss, you asked me not to use " + excluded.optString(pkg, "that app") + " in screen jobs, so I stopped. Say allow " + excluded.optString(pkg, "it") + " to change that.";
        if (priv != null && !priv[0].equals(pkg) && !homeOrOwn)
            return "Boss, private mode keeps me inside " + priv[1] + ", so I stopped. Say private mode off to let me use other apps.";
        return null;
    }

    /** The excluded list with pkg added (at most MAX_EXCLUDED; the oldest goes). */
    static JSONObject exclude(JSONObject o, String pkg, String label) throws Exception {
        JSONObject r = o == null ? new JSONObject() : new JSONObject(o.toString());
        r.remove(pkg);
        List<String> keys = new ArrayList<>();
        for (Iterator<String> it = r.keys(); it.hasNext(); ) keys.add(it.next());
        while (keys.size() >= MAX_EXCLUDED) r.remove(keys.remove(0));
        r.put(pkg, label);
        return r;
    }

    /** "Gmail and Chrome", from the list's labels. */
    static String names(JSONObject o) {
        List<String> l = new ArrayList<>();
        if (o != null) for (Iterator<String> it = o.keys(); it.hasNext(); ) l.add(o.optString(it.next()));
        if (l.isEmpty()) return "";
        if (l.size() == 1) return l.get(0);
        return String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1);
    }
}
