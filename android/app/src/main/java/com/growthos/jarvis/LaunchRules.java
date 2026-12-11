package com.growthos.jarvis;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Which screens Jarvis may open through {@link LaunchActivity}: an app, a search, a page inside an app, a settings page,
 * the Clock, the camera, or a form the user still has to finish and save (a new contact, an event, a text, an e-mail).
 * Never a payment, a plain file, or another app's hidden screen. Plain Java (unit-tested); LaunchActivity fills a
 * {@link Target} from the real Intent.
 */
final class LaunchRules {
    private LaunchRules() { }

    // Android's action names, written out so this class needs no Android code (they are fixed public strings).
    static final String MAIN = "android.intent.action.MAIN", VIEW = "android.intent.action.VIEW", SEARCH = "android.intent.action.SEARCH",
            WEB_SEARCH = "android.intent.action.WEB_SEARCH", SEND = "android.intent.action.SEND", SENDTO = "android.intent.action.SENDTO",
            INSERT = "android.intent.action.INSERT", DELETE = "android.intent.action.DELETE", CHOOSER = "android.intent.action.CHOOSER",
            CALL = "android.intent.action.CALL", DIAL = "android.intent.action.DIAL", SET_WALLPAPER = "android.intent.action.SET_WALLPAPER",
            POWER_USAGE = "android.intent.action.POWER_USAGE_SUMMARY", AUTO_REVOKE = "android.intent.action.AUTO_REVOKE_PERMISSIONS",
            STILL_CAMERA = "android.media.action.STILL_IMAGE_CAMERA", VIDEO_CAMERA = "android.media.action.VIDEO_CAMERA",
            RECORD_SOUND = "android.provider.MediaStore.RECORD_SOUND", PLAY_FROM_SEARCH = "android.media.action.MEDIA_PLAY_FROM_SEARCH",
            CATEGORY_HOME = "android.intent.category.HOME", APP_DETAILS = "android.settings.APPLICATION_DETAILS_SETTINGS";
    private static final List<String> CLOCK = Arrays.asList("android.intent.action.SET_ALARM", "android.intent.action.SET_TIMER",
            "android.intent.action.DISMISS_ALARM", "android.intent.action.SNOOZE_ALARM", "android.intent.action.DISMISS_TIMER", "android.intent.action.SHOW_ALARMS");
    private static final List<String> VIEW_SCHEMES = Arrays.asList("https", "market", "geo", "spotify", "google.navigation");
    private static final String CALENDAR_EVENTS = "content://com.android.calendar/events";
    private static final List<String> INSERT_TYPES = Arrays.asList("vnd.android.cursor.dir/event", "vnd.android.cursor.dir/raw_contact");
    private static final String PACKAGE_NAME = "[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+";

    /** What LaunchActivity needs to know about one Intent, as plain values. */
    static final class Target {
        String action, scheme, data, type, pkg, componentPkg, componentClass, streamScheme, streamAuthority;
        /** The app's own package (com.growthos.jarvis). */
        String ownPkg;
        Set<String> categories = Collections.emptySet();
        boolean hasStream, extraIntents;
        /** The intent a share sheet wraps (ACTION_CHOOSER's EXTRA_INTENT), and an app-type selector ("open the gallery"). */
        Target inner, selector;

        Target action(String a) { action = a; return this; }
        Target data(String s, String whole) { scheme = s; data = whole; return this; }
        Target type(String t) { type = t; return this; }
        Target pkg(String p) { pkg = p; return this; }
        Target component(String p, String cls) { componentPkg = p; componentClass = cls; return this; }
        Target own(String p) { ownPkg = p; return this; }
        Target categories(String... c) { categories = new HashSet<>(Arrays.asList(c)); return this; }
        Target stream(String s, String authority) { hasStream = true; streamScheme = s; streamAuthority = authority; return this; }
    }

    /** True when Jarvis may start this. Everything not listed here is refused. */
    static boolean allowed(Target t) {
        if (t == null) return false;
        String a = t.action;
        boolean noData = t.data == null;
        if (t.componentPkg != null) {
            // Jarvis's own screens (the setup screen as a fallback), but never this trampoline again.
            if (t.componentPkg.equals(t.ownPkg)) return !String.valueOf(t.componentClass).endsWith(".LaunchActivity");
            if (!MAIN.equals(a)) return false; // another app's screen only by its normal "open app" entry
        }
        if (a == null) return false;
        if (MAIN.equals(a)) {
            if (!noData) return false;
            if (t.componentPkg != null || t.pkg != null) return true;
            if (t.categories.contains(CATEGORY_HOME)) return true; // "close app": go to the home screen
            // "open my photos": Android picks the gallery app (Intent.makeMainSelectorActivity).
            Target s = t.selector;
            if (s != null && MAIN.equals(s.action) && s.data == null && s.componentPkg == null)
                for (String c : s.categories) if (c.startsWith("android.intent.category.APP_")) return true;
            return false;
        }
        if (SEARCH.equals(a) || WEB_SEARCH.equals(a)) return noData;
        if (VIEW.equals(a)) return !noData && VIEW_SCHEMES.contains(t.scheme);
        if (STILL_CAMERA.equals(a) || VIDEO_CAMERA.equals(a) || RECORD_SOUND.equals(a) || SET_WALLPAPER.equals(a)) return noData;
        // "play believer": YouTube Music or Spotify finds the song and plays it.
        if (PLAY_FROM_SEARCH.equals(a)) return noData && t.pkg != null;
        // Calls are placed only after the user said yes to "Call X, Boss?".
        if (CALL.equals(a) || DIAL.equals(a)) return "tel".equals(t.scheme);
        if (CLOCK.contains(a)) return noData;
        // A text or e-mail form: the user still taps Send in their app.
        if (SENDTO.equals(a)) return "mailto".equals(t.scheme) || "smsto".equals(t.scheme) || "sms".equals(t.scheme);
        // A new calendar event or contact form: the user still taps Save.
        if (INSERT.equals(a)) return CALENDAR_EVENTS.equals(t.data) || noData && INSERT_TYPES.contains(t.type);
        // Android asks "Uninstall?" itself; nothing is removed without the user's tap.
        if (DELETE.equals(a)) return isPackageData(t);
        if (a.startsWith("android.settings.") || POWER_USAGE.equals(a) || AUTO_REVOKE.equals(a)) {
            if (noData) return !AUTO_REVOKE.equals(a);
            // App info for any app ("clear this app's cache"); every other per-app page only for Jarvis itself.
            return isPackageData(t) && (APP_DETAILS.equals(a) || t.data.equals("package:" + t.ownPkg));
        }
        if (SEND.equals(a)) return send(t, false);
        // The share sheet around one allowed share (or the wallpaper picker); no extra targets of its own.
        if (CHOOSER.equals(a)) {
            Target in = t.inner;
            if (!noData || t.extraIntents || in == null || in.componentPkg != null) return false;
            return SEND.equals(in.action) ? send(in, true) : SET_WALLPAPER.equals(in.action) && in.data == null;
        }
        return false;
    }

    /** Text into an app the user named ("ask Claude ..."), or a picture Jarvis saved (MediaStore or its own files). No plain file paths. */
    private static boolean send(Target t, boolean inChooser) {
        if (t.data != null || t.extraIntents || t.pkg == null && !inChooser) return false;
        if ("text/plain".equals(t.type)) return !t.hasStream;
        if (t.type == null || !t.type.startsWith("image/") || !t.hasStream) return false;
        if (!"content".equals(t.streamScheme) || t.streamAuthority == null) return false;
        String auth = t.streamAuthority;
        return auth.equals("media") || t.ownPkg != null && (auth.equals(t.ownPkg + ".fileprovider") || auth.equals(t.ownPkg + ".files"));
    }

    private static boolean isPackageData(Target t) {
        return "package".equals(t.scheme) && t.data != null && t.data.startsWith("package:") && t.data.substring(8).matches(PACKAGE_NAME);
    }
}
