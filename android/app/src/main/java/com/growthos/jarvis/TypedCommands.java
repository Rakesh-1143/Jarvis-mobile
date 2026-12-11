package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.json.JSONObject;

/**
 * Phone actions typed in the app's chat ("call amma", "open camera", "battery", "torch on", "alarm 6:30", "timer 5 minutes",
 * "volume up"), done by the phone instead of going to the AI. Only this short list: anything else (messages, payments,
 * screen taps, settings) is left to the chat. A call only opens the dialer with the number, so the dialer is the
 * confirmation: nothing is rung without the user's tap. A typed call is done only for a phone number or a contact's
 * whole name ("Call of Duty tips" and "call ravi tomorrow" are chat), and money or password apps are never opened.
 * Answers {"handled":true,"say":"..."} or {"handled":false} as a JSON string (the page's JarvisNative.runCommand contract).
 */
final class TypedCommands {
    private TypedCommands() { }

    static final int MAX_TEXT = 300;
    // A typed question that only mentions the battery ("which phone has the best battery?") stays with the chat.
    private static final String BATTERY_ASK = "^(?:(?:what(?:s| is)|check|show|tell me)\\s+)?(?:(?:my|the)\\s+)?(?:phone\\s+)?(?:battery|charge)"
            + "(?:\\s+(?:level|percentage|percent|status|left|now))?$|^how much (?:battery|charge)(?: is)?(?: left| do i have)?(?: on my phone)?$";

    /** The command when the typed text is one of the allowed phone actions, else null. Plain Java (unit-tested). */
    static VoiceCommand allowed(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.isEmpty() || t.length() > MAX_TEXT) return null;
        VoiceCommand c = VoiceCommand.parse(t);
        if (c == null || c.loose || c.askBrain || c.when != null && !c.when.isEmpty()) return null;
        switch (c.type) {
            case CALL:
                // "call him" / "call this number" need what was said or shown before: the chat answers those.
                if (c.target == null || c.target.trim().isEmpty() || c.target.trim().matches("(?i)(?:him|her|them|me|back)")
                        || ScreenControl.shownNumber(c.target)) return null;
                return c;
            case OPEN_APP: return c.target == null || c.target.trim().isEmpty() ? null : c;
            case TORCH: case ALARM: case TIMER: case VOLUME: return c;
            case BATTERY: return AppMatcher.norm(t).matches(BATTERY_ASK) ? c : null;
            default: return null;
        }
    }

    /** Runs a typed phone action; intents are started on the main thread. */
    static String run(Context c, String text) {
        Handler main = new Handler(Looper.getMainLooper());
        return run(c, text, i -> main.post(() -> start(c, i)));
    }

    static String run(Context c, String text, Consumer<Intent> starter) {
        VoiceCommand cmd = allowed(text);
        if (cmd == null) return notHandled();
        // A page calling again and again (a loop, a bad script) gets one phone action a second at most.
        if (!takeTurn(android.os.SystemClock.elapsedRealtime())) return handled("One moment, Boss.");
        try {
            switch (cmd.type) {
                case CALL: return call(c, cmd.target, starter);
                case OPEN_APP: {
                    AppMatcher.App app = AppMatcher.match(cmd.target, LauncherApps.get(c));
                    if (app != null && sensitiveApp(app.packageName)) return handled("Open that app yourself, Boss.");
                    Intent launch = app == null ? null : c.getPackageManager().getLaunchIntentForPackage(app.packageName);
                    if (launch == null) return notHandled(); // not an app on this phone: the chat answers
                    return open(c, launch, "Opening " + app.label + ".", starter);
                }
                case BATTERY: return handled(PhoneActions.battery(c));
                case TORCH: return handled(PhoneActions.torch(c, "on".equals(cmd.target)));
                case VOLUME: return handled(PhoneActions.volume(c, cmd.target));
                case ALARM: {
                    String[] hm = cmd.target.split(":");
                    int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
                    String when = String.format(Locale.ENGLISH, "%d:%02d %s", h % 12 == 0 ? 12 : h % 12, mi, h < 12 ? "AM" : "PM");
                    return open(c, PhoneActions.alarm(h, mi), "Alarm set for " + when + ", Boss.", starter);
                }
                case TIMER: {
                    int secs = Integer.parseInt(cmd.target);
                    String len = secs % 3600 == 0 ? secs / 3600 + " hour" + (secs == 3600 ? "" : "s") : secs % 60 == 0 ? secs / 60 + " minute" + (secs == 60 ? "" : "s") : secs + " seconds";
                    return open(c, PhoneActions.timer(secs), "Timer for " + len + ", Boss.", starter);
                }
                default: return notHandled();
            }
        } catch (RuntimeException e) {
            ErrorLog.ignored("TypedCommands.run", e);
            return notHandled();
        }
    }

    /** "call amma mobile" / "call 98765 43210": opens the dialer with the number; the user taps Call. Anything else: the chat. */
    private static String call(Context c, String who, Consumer<Intent> starter) {
        String[] plan = callPlan(who, Contacts.allowed(c), () -> Contacts.withNumbers(c));
        if (plan == null) return notHandled();
        if (plan[0] == null) return handled(plan[1]);
        return open(c, dial(plan[0]), "Opening the dialer for " + plan[1] + ". Tap call to ring.", starter);
    }

    /**
     * What a typed call does: {number, name} to dial, {null, words} to answer (several people share the name), or null to
     * leave it to the chat (no contacts permission, nobody fits, or only loosely: "call of duty tips", "ring a bell",
     * "call ravi tomorrow"). Plain Java (unit-tested).
     */
    static String[] callPlan(String who, boolean contactsAllowed, java.util.function.Supplier<List<AppMatcher.App>> contacts) {
        String number = SpokenNumbers.phone(who);
        if (number != null) return new String[]{number, SpokenNumbers.spaced(number)};
        if (!contactsAllowed || who == null) return null;
        List<AppMatcher.App> people = contacts.get();
        if (people == null || people.isEmpty()) return null;
        List<AppMatcher.App> choices = AppMatcher.sameNameChoices(who, people);
        if (!choices.isEmpty()) {
            for (AppMatcher.App a : choices) if (!wholeName(who, a)) return null;
            return new String[]{null, whichOne(who, choices)};
        }
        AppMatcher.App p = AppMatcher.matchName(who, people);
        if (!wholeName(who, p)) return null;
        return new String[]{p.packageName, p.label + (p.kind.isEmpty() || "other".equals(p.kind) ? "" : " (" + p.kind + ")")};
    }

    private static final String KIND_WORDS = "(?:mobile|cell|cellphone|phone|work|office|home|landline|number|no|on|at|his|her|their|the)";

    /**
     * True when every word typed names this contact ("ravi", "ravi kumar", "ravi's work number") or it is a family word
     * the contact was matched by ("amma"): no leftover words ("tomorrow", "tips", "overflow") and no sound-alike guess.
     */
    static boolean wholeName(String who, AppMatcher.App p) {
        if (p == null || who == null) return false;
        String q = AppMatcher.norm(who.replaceAll("(?i)(\\p{L})['\u2019]s\\b", "$1")).replaceFirst("^(?:the|my|to)\\s+", "")
                .replaceFirst("\\s+(?:garu|gaaru|ji|sir)$", "");
        if (q.isEmpty()) return false;
        if (AppMatcher.isRelationWord(q)) return true;
        java.util.Set<String> label = new java.util.HashSet<>(java.util.Arrays.asList(AppMatcher.norm(p.label).split(" ")));
        if (p.latin != null) label.addAll(java.util.Arrays.asList(AppMatcher.norm(p.latin).split(" ")));
        String compactQ = q.replace(" ", "");
        if (compactQ.equals(AppMatcher.norm(p.label).replace(" ", "")) || p.latin != null && compactQ.equals(AppMatcher.norm(p.latin).replace(" ", ""))) return true;
        boolean kindSaid = AppMatcher.splitKind(who) != null, named = false;
        for (String w : q.split(" ")) {
            if (label.contains(w)) { named = true; continue; }
            if (kindSaid && w.matches(KIND_WORDS)) continue;
            return false;
        }
        return named;
    }

    /** Money, banking, trading and password apps: never opened from the typed chat (the voice path refuses them too). */
    static boolean sensitiveApp(String pkg) { return pkg == null || WhatsAppSender.blocked(pkg) || WhatsAppSender.payApp(pkg); }

    static final long TURN_MS = 1000L;
    private static long lastTurn = -TURN_MS;

    /** True when a typed phone action may run now: at most one per {@link #TURN_MS}. */
    static synchronized boolean takeTurn(long now) {
        if (!turnDue(lastTurn, now)) return false;
        lastTurn = now;
        return true;
    }

    /** Pure: the last action was at {@code last}; may one run at {@code now}? (A clock that went back allows it.) */
    static boolean turnDue(long last, long now) { return now - last >= TURN_MS || now < last; }

    /** The dialer with the number filled in (the dial screen, never a direct call): nothing rings until the user taps Call. */
    static Intent dial(String number) {
        return new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + PhoneActions.dialString(number)));
    }

    /** "I have 2 contacts called Ravi: Ravi Kumar or Ravi Teja. Type the full name." */
    static String whichOne(String who, List<AppMatcher.App> choices) {
        StringBuilder b = new StringBuilder("Boss, I have ").append(choices.size()).append(" contacts called ").append(who.trim()).append(": ");
        for (int i = 0; i < choices.size(); i++) b.append(i == 0 ? "" : i == choices.size() - 1 ? " or " : ", ").append(choices.get(i).label);
        return b.append(". Type the full name.").toString();
    }

    /** Only screens the launch rules allow (an app, the dialer, the Clock), never anything else. */
    private static String open(Context c, Intent i, String say, Consumer<Intent> starter) {
        if (!LaunchRules.allowed(LaunchActivity.target(i, c.getPackageName(), true))) return notHandled();
        starter.accept(i);
        return handled(say);
    }

    private static void start(Context c, Intent i) {
        if (!(c instanceof android.app.Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (RuntimeException e) { ErrorLog.ignored("TypedCommands.start", e); }
    }

    static String handled(String say) {
        try { return new JSONObject().put("handled", true).put("say", say == null ? "" : say).toString(); }
        catch (org.json.JSONException e) { ErrorLog.ignored("TypedCommands.handled", e); return notHandled(); }
    }

    static String notHandled() { return "{\"handled\":false}"; }
}
