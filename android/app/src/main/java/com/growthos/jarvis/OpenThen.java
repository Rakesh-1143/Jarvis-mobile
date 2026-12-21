package com.growthos.jarvis;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chains inside an app, like Skyfall: "open instagram and go to my profile", "open youtube then show my subscriptions".
 * Before, the whole sentence was read as an app called "instagram and go to my profile" (or the second half as another
 * app). Now Jarvis opens the app itself, waits for its first screen, and gives the screen agent the rest as the job
 * ("In Instagram: go to my profile"). Only when the rest is not a command Jarvis already does by itself ("open gmail and
 * turn on dnd" stays two phone commands), and never for money or password apps. Plain Java parts are unit-tested.
 */
final class OpenThen {
    private static final Pattern SPLIT = Pattern.compile("^(?:please\\s+)?(?:open|launch|start)\\s+(?:the\\s+|my\\s+)?(.{2,40}?)(?:\\s+app)?"
            + "(?:\\s*,\\s*(?:and\\s+|then\\s+|and then\\s+)?|\\s+and then\\s+|\\s+then\\s+|\\s+and\\s+|\\s+after that\\s+)(?:please\\s+)?(.{3,160})$");
    private static final Pattern TAIL = Pattern.compile("\\s+(?:there|in it|in there|in that app|please)$");
    private static final Pattern GO_TO = Pattern.compile("^(?:go to|show|show me|view|check|see)\\b.*");

    private static Handler handler;

    private OpenThen() { }

    /** {app words, the rest}, or null when the words aren't "open X and/then Y". */
    static String[] split(String heard) {
        if (heard == null) return null;
        String t = heard.toLowerCase(java.util.Locale.ROOT).replaceAll("[.!?]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:hey\\s+|ok\\s+|okay\\s+)?(?:jarvis|kalki)\\s*,?\\s+", "");
        Matcher m = SPLIT.matcher(t);
        if (!m.matches()) return null;
        String rest = TAIL.matcher(m.group(2).trim()).replaceFirst("").trim();
        return rest.length() < 3 ? null : new String[] {m.group(1).trim(), rest};
    }

    /**
     * True when the rest is a job inside the app for the agent: Jarvis's own reading of the whole sentence is only "open"
     * (or nothing), and the rest is no command Jarvis knows by itself ("show my subscriptions" isn't an app; "go to
     * settings" right after opening an app means that app's settings).
     */
    static boolean inApp(VoiceCommand.Type whole, VoiceCommand.Type rest, boolean restIsApp, String restWords) {
        if (whole != VoiceCommand.Type.OPEN_APP && whole != VoiceCommand.Type.UNKNOWN) return false;
        if (rest == VoiceCommand.Type.UNKNOWN || rest == VoiceCommand.Type.SCREEN_TASK) return true;
        return rest == VoiceCommand.Type.OPEN_APP && (!restIsApp || GO_TO.matcher(restWords == null ? "" : restWords).matches());
    }

    /** The agent's job once the app is open. */
    static String goal(String appLabel, String rest) { return "In " + appLabel + ": " + rest; }

    // ---------- on the phone ----------

    /** Opens the app and hands the rest to the screen agent; false when the words aren't such a chain (nothing done). */
    static boolean run(WhatsAppSender s, String heard, VoiceBus.Turn turn) {
        String[] p = split(heard);
        if (s == null || p == null) return false;
        List<AppMatcher.App> apps = WakeWordService.launcherApps(s);
        AppMatcher.App app = AppMatcher.match(p[0], apps);
        if (app == null || WhatsAppSender.blocked(app.packageName) || WhatsAppSender.payApp(app.packageName)) return false;
        VoiceCommand rest = VoiceCommand.parse(p[1]);
        boolean restIsApp = rest.type == VoiceCommand.Type.OPEN_APP && AppMatcher.match(rest.target, apps) != null;
        if (!inApp(VoiceCommand.parse(heard).type, rest.type, restIsApp, p[1])) return false;
        Intent launch = s.getPackageManager().getLaunchIntentForPackage(app.packageName);
        if (launch == null) return false;
        String job = goal(app.label, p[1]);
        AppOpener.open(s, launch);
        turn.working();
        ScreenSettle.afterLaunch(main(), app.packageName, 4000, 1500, () -> { if (turn.active()) ScreenAgent.start(job, turn); });
        return true;
    }

    private static synchronized Handler main() {
        if (handler == null) handler = new Handler(Looper.getMainLooper());
        return handler;
    }
}
