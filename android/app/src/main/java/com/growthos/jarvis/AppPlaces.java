package com.growthos.jarvis;

import android.content.Intent;
import android.net.Uri;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "open YouTube shorts", "open WhatsApp status", "open camera in video mode", "open WhatsApp app info": a place inside
 * an app. Before, these were "an app called YouTube shorts" (not found, or a slow trip to the AI). Now the app opens at
 * once and the place's tab is pressed with Jarvis control. Only a short place name is pressed (never send, pay,
 * delete and the like), so this can't do anything the owner didn't ask for. Nothing runs in the background.
 */
final class AppPlaces {
    private AppPlaces() { }

    private static final Pattern APP_INFO = Pattern.compile("^(?:the\\s+)?app\\s+(?:settings|info|details)\\s+(?:for|of)\\s+(.+)$|^(.+?)\\s+app\\s+(?:settings|info|details)$");
    private static final Pattern VIDEO_CAMERA = Pattern.compile("^(?:the\\s+)?(?:camera\\s+(?:in|on)\\s+video(?:\\s+mode)?|video\\s+camera|video\\s+recorder)$");
    private static final Pattern FRONT_CAMERA = Pattern.compile("^(?:the\\s+)?(?:front|selfie)\\s+camera$|^camera\\s+(?:in|on)\\s+(?:selfie|front)(?:\\s+mode)?$");
    private static final Pattern CALL_LOG = Pattern.compile("^(?:the\\s+|my\\s+)?(?:call\\s+logs?|call\\s+history|calls?\\s+list|recent\\s+calls|recents)$");
    /** Words a place name never has: pressing them would do something, not go somewhere. */
    private static final Pattern NOT_A_PLACE = Pattern.compile("\\b(?:pay|send|delete|remove|uninstall|buy|order|call|post|block|report|log ?out|sign ?out|reset|clear|forward|share|install|update|accept|decline|confirm|transfer|withdraw)\\b|\\d|^(?:tab|button|icon|option|section|page)$"); // "the calls tab" is no tab in the phone app
    private static final List<String> FILLER = Arrays.asList("my", "the", "a", "all", "for", "of", "in", "on", "to", "and");

    /** Web links the app itself opens at that place (no tap needed). */
    private static final String[][] LINKS = {
            {"youtube shorts", "https://www.youtube.com/shorts", "com.google.android.youtube"},
            {"instagram reels", "https://www.instagram.com/reels/", "com.instagram.android"},
            {"youtube subscriptions", "https://www.youtube.com/feed/subscriptions", "com.google.android.youtube"},
            {"youtube history", "https://www.youtube.com/feed/history", "com.google.android.youtube"},
            {"youtube watch later", "https://www.youtube.com/playlist?list=WL", "com.google.android.youtube"},
            {"instagram dms", "https://www.instagram.com/direct/inbox/", "com.instagram.android"},
            {"instagram messages", "https://www.instagram.com/direct/inbox/", "com.instagram.android"},
    };

    /**
     * {app words, place words} when the target is an app's name and then a short place ("youtube shorts" → youtube, shorts),
     * or null. isApp says whether words name an installed app. Pure (unit-tested).
     */
    static String[] split(String target, java.util.function.Predicate<String> isApp) {
        if (target == null) return null;
        String[] w = target.toLowerCase(Locale.ROOT).trim().split("\\s+");
        int start = 0;
        while (start < w.length && FILLER.contains(w[start])) start++;
        for (int k = Math.min(3, w.length - start - 1); k >= 1; k--) {
            String app = String.join(" ", Arrays.copyOfRange(w, start, start + k));
            if (app.length() < 3 || !isApp.test(app)) continue;
            int r = start + k;
            while (r < w.length && FILLER.contains(w[r])) r++;
            if (r >= w.length || w.length - r > 3) return null;
            String place = String.join(" ", Arrays.copyOfRange(w, r, w.length));
            return NOT_A_PLACE.matcher(place).find() ? null : new String[]{app, place};
        }
        return null;
    }

    /** True when the words were a place in an app and it was opened (and its tab pressed). */
    static boolean open(WakeWordService s, String heard, String target, List<AppMatcher.App> apps) {
        if (target == null || target.isEmpty()) return false;
        String t = target.toLowerCase(Locale.ROOT).trim();
        Intent direct = null;
        String words = null;
        Matcher m;
        for (String[] l : LINKS) {
            if (!t.replaceFirst("^(?:my|the)\\s+", "").equals(l[0])) continue;
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(l[1])).setPackage(l[2]);
            if (i.resolveActivity(s.getPackageManager()) != null) { direct = i; words = "Opening " + l[0] + "."; }
        }
        if (direct == null && VIDEO_CAMERA.matcher(t).matches()) { direct = new Intent(android.provider.MediaStore.INTENT_ACTION_VIDEO_CAMERA); words = "Here's the video camera, Boss."; }
        if (direct == null && FRONT_CAMERA.matcher(t).matches()) {
            direct = new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                    .putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
            words = "Here's the camera, Boss. Tap the switch button if it isn't the front one.";
        }
        if (direct == null && CALL_LOG.matcher(t).matches()) { // the phone app's list of recent calls
            direct = new Intent(Intent.ACTION_VIEW).setType(android.provider.CallLog.Calls.CONTENT_TYPE);
            words = "Here are your recent calls, Boss.";
        }
        if (direct == null && (m = APP_INFO.matcher(t)).matches()) {
            AppMatcher.App app = AppMatcher.match(m.group(1) != null ? m.group(1) : m.group(2), apps);
            if (app == null) return false;
            direct = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName));
            words = "Here's " + app.label + "'s app info, Boss.";
        }
        if (direct != null) {
            s.remember(heard, "opened " + t);
            AppOpener.open(s, direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            s.say(words, s::endInteraction);
            return true;
        }
        String[] parts = split(t, w -> AppMatcher.names(w, AppMatcher.match(w, apps))); // by its name, not its sound: "carrom pool" is no "pool" in Chrome
        if (parts == null) return playInstead(s, heard, t, apps);
        AppMatcher.App app = AppMatcher.match(parts[0], apps);
        Intent launch = app == null ? null : s.getPackageManager().getLaunchIntentForPackage(app.packageName);
        if (launch == null) return false;
        final String place = parts[1];
        s.remember(heard, "opened " + app.label + ", then " + place);
        AppOpener.open(s, launch);
        InApp.tapWhenShown(s, heard, InApp.OPEN_DELAY_MS, app.packageName, "Here's " + place + ", Boss.", "Here's " + app.label + ", Boss. I couldn't find " + place + " on the screen.", OnScreen.names(place).toArray(new String[0]));
        return true;
    }

    /** "kesariya chalao", "believer pettu": no app has that name, and the words asked for playing, so the song plays. */
    private static final Pattern PLAY_ASKED = Pattern.compile(".*\\s(?:chalao|chala do|chalado|lagao|laga do|bajao|baja do|pettu|pettandi|play karo|play kar do|play cheyi|vinipinchu)$|^(?:chalao|chala do|chalado|lagao|laga do|bajao|baja do|pettu|play karo|play chey|play cheyyi)\\s.+");

    private static boolean playInstead(WakeWordService s, String heard, String t, List<AppMatcher.App> apps) {
        String h = heard == null ? "" : heard.toLowerCase(Locale.ROOT).replaceAll("[.,!?]", " ").replaceAll("\\s+", " ").trim();
        if (!PLAY_ASKED.matcher(h).matches()) return false;
        VoiceCommand play = VoiceCommand.parse("play " + t);
        if (play.type != VoiceCommand.Type.SEARCH) return false;
        s.remember(heard, "no app called " + t + ", so it plays");
        s.commands.execute(heard, play, new java.util.ArrayList<>(), apps, false);
        return true;
    }
}
