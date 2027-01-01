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
 * "volume up", "play believer on youtube"), done by the phone instead of going to the AI. Only this short list: anything else (messages, payments,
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
            case HOME_DEVICE: return HomeOrder.of(c.target) == null ? null : c;
            case BATTERY: return AppMatcher.norm(t).matches(BATTERY_ASK) ? c : null;
            case SEARCH: return c.target != null && c.target.matches("youtube|yt") && !c.message.trim().isEmpty() && VoiceCommand.wantsPlay(t) ? c : null; // "play believer on youtube"; a search stays in the chat
            default: return null;
        }
    }

    /** Runs a typed phone action; intents are started on the main thread. */
    static String run(Context c, String text) {
        Handler main = new Handler(Looper.getMainLooper());
        return run(c, text, i -> main.post(() -> start(c, i)));
    }

    static String run(Context c, String text, Consumer<Intent> starter) {
        // "agent: order milk on blinkit" typed: the screen agent does it, the same as when spoken (questions get a Yes/No card)
        String agent = AgentTyped.start(text);
        if (agent != null) return handled(agent);
        AgentExtras.Result extra = AgentExtras.typed(c, text); // "what did you do last time", "dry run ...", "run the last job again"
        if (extra != null) return handled(extra.goal == null ? extra.say : AgentTyped.startJob(extra.goal, extra.dry));
        String live = live(c, text, starter);
        if (live != null) return live;
        HomeStore.load(c);
        VoiceCommand cmd = allowed(text);
        if (cmd == null) return notHandled();
        // A page calling again and again (a loop, a bad script) gets one phone action a second at most.
        if (!takeTurn(android.os.SystemClock.elapsedRealtime())) return handled("One moment, Boss.");
        try {
            switch (cmd.type) {
                case CALL: return call(c, cmd.target, starter);
                case OPEN_APP: {
                    AppMatcher.App app = AppMatcher.matchSpoken(cmd.target, LauncherApps.get(c));
                    if (app != null && sensitiveApp(app.packageName)) return handled("Open that app yourself, Boss.");
                    Intent launch = app == null ? null : c.getPackageManager().getLaunchIntentForPackage(app.packageName);
                    if (launch == null) return notHandled(); // not an app on this phone: the chat answers
                    return open(c, launch, "Opening " + app.label + ".", starter);
                }
                case BATTERY: return handled(PhoneActions.battery(c));
                case HOME_DEVICE: { String done = HomeControl.typed(c, cmd); return done == null ? notHandled() : handled(done); }
                case TORCH: return handled(PhoneActions.torch(c, "on".equals(cmd.target)));
                case VOLUME: return handled(PhoneActions.volume(c, cmd.target));
                case ALARM: {
                    String[] hm = cmd.target.split(":");
                    int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
                    String when = String.format(Locale.ENGLISH, "%d:%02d %s", h % 12 == 0 ? 12 : h % 12, mi, h < 12 ? "AM" : "PM");
                    return open(c, PhoneActions.alarm(h, mi, cmd.message), "Alarm set for " + when + AlarmDays.words(cmd.message) + ", Boss.", starter);
                }
                case TIMER: {
                    int secs = Integer.parseInt(cmd.target);
                    String len = secs % 3600 == 0 ? secs / 3600 + " hour" + (secs == 3600 ? "" : "s") : secs % 60 == 0 ? secs / 60 + " minute" + (secs == 60 ? "" : "s") : secs + " seconds";
                    return open(c, PhoneActions.timer(secs), "Timer for " + len + ", Boss.", starter);
                }
                case SEARCH: return youtube(c, text, cmd.message.trim(), starter);
                default: return notHandled();
            }
        } catch (RuntimeException e) {
            ErrorLog.ignored("TypedCommands.run", e);
            return notHandled();
        }
    }

    /** "open your eyes", "translate live between Telugu and Hindi": opens the screen for it, as when it is spoken. Null for other words. */
    private static String live(Context c, String text, Consumer<Intent> starter) {
        boolean eyes = Boolean.TRUE.equals(Eyes.command(text, false, false));
        if (!eyes && InterpretWords.start(text, "en", "hi") == null) return null;
        String no = eyes ? Eyes.problem(c) : Interpreter.problem(c);
        if (no != null) return handled(no);
        String[] two = eyes ? null : InterpretWords.start(text, Interpreter.owner(c), Interpreter.other(c));
        if (two != null) Interpreter.languages(c, two[0], two[1]);
        starter.accept(new Intent(c, eyes ? EyesActivity.class : InterpreterActivity.class));
        return handled(eyes ? "Show me, Boss." : "Okay Boss. Just talk, I'll translate.");
    }

    /** "play believer on youtube": the results in the YouTube app, and the first video when Jarvis control can tap it. */
    private static String youtube(Context c, String text, String query, Consumer<Intent> starter) {
        if (!Searches.installed(c, Searches.YOUTUBE)) return notHandled(); // the page looks the video up
        WakeWordService s = WhatsAppSender.running() ? WakeWordService.running() : null;
        String said = open(c, Searches.intent(c, Searches.YOUTUBE, query), "Opening " + query + " on YouTube" + (s != null ? " and starting the first video." : ". Tap the one you want."), starter);
        if (s != null) PlayVideos.first(s, text, query);
        return said;
    }

    /** "call amma mobile" / "call 98765 43210": opens the dialer with the number; the user taps Call. Anything else: the chat. */
    private static String call(Context c, String who, Consumer<Intent> starter) {
        String[] plan = callPlan(who, Contacts.allowed(c), () -> Contacts.withNumbers(c));
        if (plan == null) return notHandled();
        if (plan[0] == null && NEEDS_CONTACTS.equals(plan[1])) return needsContacts(who);
        if (plan[0] == null) return handled(plan[1]);
        return open(c, dial(plan[0]), "Opening the dialer for " + plan[1] + ". Tap call to ring.", starter);
    }

    /**
     * What a typed call does: {number, name} to dial, {null, words} to answer (several people share the name),
     * {null, {@link #NEEDS_CONTACTS}} when it looks like a name but Contacts isn't allowed yet, or null to leave it to the
     * chat (nobody fits, or only loosely: "call of duty tips", "ring a bell", "call ravi tomorrow"). Plain Java (unit-tested).
     */
    static String[] callPlan(String who, boolean contactsAllowed, java.util.function.Supplier<List<AppMatcher.App>> contacts) {
        String number = SpokenNumbers.phone(who);
        if (number != null) return new String[]{number, SpokenNumbers.spaced(number)};
        if (who == null) return null;
        if (!contactsAllowed) return looksLikeName(who) ? new String[]{null, NEEDS_CONTACTS} : null;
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

    /** The second part of a {@link #callPlan} that waits for the Contacts permission. */
    static final String NEEDS_CONTACTS = "needs-contacts";
    /** The answer when Contacts stays off. */
    static final String CONTACTS_DENIED = "Allow Contacts so I can call people by name.";
    /** Words after "call" that make it chat rather than a name ("call the police", "call ravi tomorrow"). */
    private static final java.util.Set<String> NOT_NAME_WORDS = new java.util.HashSet<>(java.util.Arrays.asList(
            "the", "a", "an", "of", "it", "this", "that", "these", "those", "some", "any", "my", "your", "me", "him", "her", "them", "us",
            "back", "again", "now", "today", "tomorrow", "tonight", "later", "soon", "morning", "evening", "afternoon", "night", "please",
            "tips", "tricks", "guide", "stack", "overflow", "function", "method", "api", "police", "ambulance", "bell", "duty", "center",
            "centre", "log", "logs", "graph", "graphs", "and", "or", "to", "for", "with", "on", "at", "in", "about", "when", "if",
            "customer", "care", "support", "service", "helpline", "emergency", "recording", "recordings", "history", "settings", "waiting"));

    /**
     * True for 1 to 3 words of letters only that could be a contact's name ("amma", "ravi kumar"), so a typed call can ask
     * for Contacts instead of going to the chat. Plain Java (unit-tested).
     */
    static boolean looksLikeName(String who) {
        if (who == null) return false;
        String q = who.trim().toLowerCase(Locale.ROOT).replaceFirst("^my\\s+", ""); // "call my mom"
        // Letters with their marks, so names in Indian scripts count too ("అమ్మ", "अम्मा").
        if (!q.matches("\\p{L}[\\p{L}\\p{M}]*(?:\\s+\\p{L}[\\p{L}\\p{M}]*){0,2}")) return false;
        for (String w : q.split("\\s+")) if (NOT_NAME_WORDS.contains(w)) return false;
        return true;
    }

    /** {"handled":true,"say":"…","needsContacts":true}: the app asks for Contacts, then runs the same text again. */
    static String needsContacts(String who) {
        try {
            return new JSONObject().put("handled", true).put("say", "Allow Contacts and I'll open the dialer for " + who.trim() + ".")
                    .put("needsContacts", true).toString();
        } catch (org.json.JSONException e) { ErrorLog.ignored("TypedCommands.needsContacts", e); return notHandled(); }
    }

    /** What a {@link #run} answer says, or null when it wasn't handled. */
    static String sayOf(String answer) {
        try {
            JSONObject o = new JSONObject(answer == null ? "{}" : answer);
            return o.optBoolean("handled") ? o.optString("say", "") : null;
        } catch (org.json.JSONException e) { ErrorLog.ignored("TypedCommands.sayOf", e); return null; }
    }

    /** True for a {@link #run} answer that waits for the Contacts permission. */
    static boolean wantsContacts(String answer) { return answer != null && answer.contains("\"needsContacts\":true"); }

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
