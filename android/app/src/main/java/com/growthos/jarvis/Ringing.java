package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * A plain "stop", "quiet", "band karo", "aapu", "I'm up" or "5 more minutes" while the Clock app's alarm or timer rings, "stop" and
 * "quiet" while a call rings, and "stop" while music plays: about that sound. It used to end only Jarvis's own turn: "Okay
 * Boss", and the alarm rang on.
 */
final class Ringing {
    private Ringing() { }

    /** STOP names no sound ("stop", "quiet"), ALARM and RING name one ("stop the alarm", "phone chup karo"). */
    enum Want { STOP, ALARM, RING, UP, SNOOZE }

    private static final String START = "^(?:(?:ok(?:ay)?|please|jarvis|hey|now|just|oh|no|arey|arre|abe|haan|yes|yeah)\\s+)*", END = "(?:\\s+(?:please|now|jarvis|boss|yaar|ra|na|bro|already|le|anna))*$";
    private static final String IT = "(?:it|that|this|(?:the|that|this)\\s+(?:sound|noise|thing))", THE = "(?:the\\s+|that\\s+|this\\s+|my\\s+)?", KARO = "(?:karo|kar\\s+do|kardo|kar|chey|cheyi|cheyyi|cheseyi|chesey)", AAPU = "(?:aapu|aapey|aapeyi|aapeyyi|aapandi|aapeyandi|apu|apey|apeyi)";
    private static final Pattern STOP = Pattern.compile(START + "(?:stop(?:\\s+stop)*|(?:stop|silence|mute|dismiss|quiet)(?:\\s+" + IT + ")?|(?:turn|switch|shut)\\s+(?:" + IT + "\\s+off|off(?:\\s+" + IT + ")?)|make\\s+it\\s+stop|(?:be\\s+)?quiet|shut\\s+(?:up|it)|enough|that's\\s+enough|off"
            + "|chup(?:\\s+(?:karo|kar|raho|ho\\s+jao|ho\\s+ja))?|bas(?:\\s+(?:karo|kar\\s+do|kar|bas))*|(?:(?:isko|ise|ye|yeh|idi|adi|deenni|daanni)\\s+)?(?:band|bandh|off|chup)\\s+" + KARO + "|band|ruko|roko|rok\\s+do|(?:(?:adi|idi|deenni|daanni)\\s+)?" + AAPU + "|aagu|aagipo|(?:inka\\s+)?chaa?lu)" + END);
    private static final Pattern ALARM = Pattern.compile(START + "(?:cancel(?:\\s+it)?|(?:stop|silence|mute|dismiss|turn\\s+off|switch\\s+off|shut\\s+off|cancel)\\s+" + THE + "(?:alarm|alaram|timer|ringing|ring)|turn\\s+" + THE + "(?:alarm|timer)\\s+off|(?:alarm|alaram|timer|ring)\\s+(?:ko\\s+|ni\\s+)?(?:stop|off|" + AAPU + "|(?:band|bandh|off|stop|chup|silent)\\s+" + KARO + ")|silent(?:\\s+" + KARO + ")?)" + END);
    private static final Pattern RING = Pattern.compile(START + "(?:(?:stop|silence|mute|quiet|turn\\s+off)\\s+" + THE + "(?:ringing|ring|ringer|ringtone|call|phone)|(?:call|phone|ring|ringtone)\\s+(?:ko\\s+|ni\\s+)?(?:" + AAPU + "|(?:chup|silent|mute)\\s+" + KARO + ")|silent(?:\\s+" + KARO + ")?|mute(?:\\s+" + KARO + ")?)" + END);
    private static final Pattern UP = Pattern.compile(START + "(?:(?:i'?m|i\\s+am)\\s+(?:up|awake|getting\\s+up|waking\\s+up)|(?:main\\s+|mai\\s+|hum\\s+)?(?:uth|jaag|jag)\\s+(?:gaya|gayi|gaye|raha|rahi)(?:\\s+(?:hoon|hu|hun|hai|hain))?|(?:nenu\\s+|nen\\s+)?(?:lechanu|lechaanu|lechipoya|lechipoyanu|lechesanu|lechesa|lestunna|lestunnanu|lesthunna|lesthunnanu|melukunna|melkonna))" + END);
    private static final String N = "(\\d{1,2})\\s*(?:minutes?|mins?|nimishaa?lu|nimishaa?la|nimushaa?lu)";
    private static final Pattern SNOOZE = Pattern.compile(START + "(?:let\\s+me\\s+(?:sleep|rest)(?:\\s+for)?\\s+|give\\s+me\\s+|i\\s+(?:want|need)\\s+(?:to\\s+sleep\\s+(?:for\\s+)?)?|snooze\\s+(?:it\\s+)?(?:for\\s+)?|wake\\s+me(?:\\s+up)?\\s+(?:again\\s+)?(?:in|after)\\s+|in\\s+|after\\s+|aur\\s+|bas\\s+|inko\\s+|inka\\s+|inkoka\\s+|maro\\s+)*"
            + "(?:" + N + "|(\\d{1,2})\\s+more\\s+(?:minutes?|mins?))(?:\\s+(?:more|later|of\\s+sleep|to\\s+sleep|aur|sone\\s+do|so\\s+lene\\s+do|sona\\s+hai|baad|mein|ke\\s+baad|padukunta|padukuntanu|padukoni|padukovali|nidrapota|aagu|aagi|tarvata|taruvata|lepu|uthana|uthao|jagana))*" + END
            + "|" + START + "(?:snooze(?:\\s+it)?|let\\s+me\\s+(?:sleep|rest)(?:\\s+(?:more|a\\s+(?:bit|little)(?:\\s+(?:more|longer))?|some\\s+more))?|(?:a\\s+(?:few|couple\\s+of)|some)\\s+more\\s+minutes|a\\s+(?:bit|little)\\s+(?:more|longer)|later|not\\s+(?:now|yet)|wake\\s+me(?:\\s+up)?\\s+later"
            + "|(?:thodi\\s+der\\s+|aur\\s+|mujhe\\s+)*(?:sone\\s+do|so\\s+lene\\s+do)|thodi\\s+der\\s+(?:aur|baad)|baad\\s+mein|(?:inka\\s+|inko\\s+|konchem\\s+(?:sepu\\s+)?|kasepu\\s+|kaasepu\\s+)*(?:padukunta|padukuntanu|padukoni|padukonivvu|nidrapota)|konchem\\s+sepu|kaa?sepu|tarvata|taruvata)" + END);

    /** What a sentence means while an alarm or a timer rings; null: it is about something else. minutes[0]: how long to snooze, 0 when not said. Plain Java (unit-tested). */
    static Want want(String heard, int[] minutes) {
        minutes[0] = 0;
        if (heard == null || heard.length() > 60) return null;
        String t = TeluguScript.has(heard) ? TeluguScript.latin(heard) : HindiScript.has(heard) ? HindiScript.latin(heard) : heard;
        t = t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ").replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return null;
        String said = Reword13.numbers(Spoken.numbers(t));
        t = (said == null ? Spoken.numbers(t) : said).replaceAll("\\s+", " ").trim();
        if (STOP.matcher(t).matches()) return Want.STOP;
        if (RING.matcher(t).matches()) return t.matches(".*\\b(?:call|phone|mute)\\b.*") ? Want.RING : Want.ALARM; // "stop the ringing" can be either: see handle()
        if (ALARM.matcher(t).matches()) return Want.ALARM;
        if (UP.matcher(t).matches()) return Want.UP;
        Matcher m = SNOOZE.matcher(t);
        if (!m.matches()) return null;
        String n = m.group(1) != null ? m.group(1) : m.group(2);
        if (n != null) minutes[0] = Integer.parseInt(n);
        return n != null && minutes[0] == 0 ? null : Want.SNOOZE;
    }

    /** An alarm or a timer of a clock app sounds now (or Jarvis's own "where is my phone"). */
    static boolean alarm(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try {
            if (am != null) for (AudioPlaybackConfiguration p : am.getActivePlaybackConfigurations()) if (p.getAudioAttributes().getUsage() == AudioAttributes.USAGE_ALARM) return true;
        } catch (RuntimeException e) { ErrorLog.ignored("Ringing.alarm", e); }
        return JarvisNotifications.clockRings();
    }

    /** Main thread, before anything else is made of a sentence. True: it was about the sound, and is done. */
    static boolean handle(WakeWordService s, String text) {
        int[] minutes = new int[1];
        Want w = want(text, minutes);
        if (w == null) return false;
        if (w != Want.RING && alarm(s)) return alarm(s, text, w, minutes[0]);
        if (w == Want.UP || w == Want.SNOOZE) return false;
        if ((w != Want.ALARM || text.toLowerCase(Locale.ROOT).matches(".*(?:ring|silent).*")) && JarvisNotifications.connected() && JarvisNotifications.ringingCaller() != null) { // the ringer comes back when the call stops ringing
            s.remember(text, "ringing call: quiet");
            FlipToSilence.quiet(s);
            s.endInteraction();
            return true;
        }
        if (w != Want.STOP || s.sessionListen || !MediaKeys.wasPlaying(s)) return false;
        s.remember(text, "media pause");
        s.lastAction = new VoiceCommand(VoiceCommand.Type.MEDIA, "pause"); // then "play it again"
        s.main.postDelayed(() -> MediaKeys.send(s, "pause"), 300); // after Jarvis gives the sound back
        s.endInteraction();
        return true;
    }

    private static boolean alarm(WakeWordService s, String text, Want w, int minutes) {
        s.remember(text, "ringing: " + (w == Want.SNOOZE ? "snooze " + minutes : "stop"));
        if (w == Want.SNOOZE) { snooze(s, minutes); return true; }
        stop(s);
        if (w == Want.UP && VoiceCommand.parse(text).type != VoiceCommand.Type.UNKNOWN) return false; // "I'm awake": the morning's briefing, as before
        s.say(w == Want.UP ? "Good, Boss. The alarm is off." : "Stopped, Boss.", s::endInteraction);
        return true;
    }

    // ---------- the Clock app ----------

    private static final Pattern SNOOZE_BUTTON = Pattern.compile("(?i).*(?:snooze|स्नूज|तात्कालिक|స్నూజ్|తాత్కాలిక).*"), STOP_BUTTON = Pattern.compile("(?i).*(?:stop|dismiss|turn off|switch off|बंद|रोक|ख़ारिज|खारिज|ఆపు|ఆపి|ఆపండి|విస్మరిం|తీసివే).*");
    static boolean snoozeButton(CharSequence title) { return title != null && SNOOZE_BUTTON.matcher(title).matches(); }
    static boolean stopButton(CharSequence title) { return title != null && !snoozeButton(title) && STOP_BUTTON.matcher(title).matches(); }
    /** "+1 min": only a timer has it. */
    static boolean moreButton(CharSequence title) { return title != null && title.toString().matches("(?i).*(?:\\+\\s?1\\b|\\b1 ?min|add ).*"); }
    static boolean endButton(CharSequence title) { return title != null && title.toString().matches("(?i)(?:stop|delete|reset|cancel|pause)\\b.*|.*(?:बंद|रोक|हटा|రీసెట్|ఆపు|ఆపి|పాజ్|తొలగి).*"); }

    /**
     * Silences what the Clock app rings: with the button of its own notification, else by asking the app. A timer goes first: "the
     * alarm that rings" is also the next one when none does, and tomorrow's alarm must stay.
     */
    static void stop(WakeWordService s) {
        SystemControl.stopRinging();
        if (!alarm(s)) return; // it was Jarvis's own "where is my phone"
        LocalDateTime next = Extras.nextAlarmAt(s);
        Runnable ask = () -> {
            clock(s, "timer");
            untilQuiet(s, 1500, () -> { }, () -> { clock(s, "ringing"); s.main.postDelayed(() -> keep(s, next), 2500); });
        };
        if (JarvisNotifications.pressClock(true, null, Ringing::stopButton)) untilQuiet(s, 1200, () -> { }, ask); else ask.run();
    }

    /** The alarm that was to ring next is gone: the sound had just ended by itself. It is set again. */
    private static void keep(WakeWordService s, LocalDateTime next) {
        LocalDateTime left = Extras.nextAlarmAt(s);
        if (next != null && (left == null || left.isAfter(next))) AppOpener.open(s, PhoneActions.alarm(next.getHour(), next.getMinute()));
    }

    /** The alarm rings again later, minutes from now or as long as the Clock app waits; what is said is when it will. A timer has no snooze: a new one starts. */
    static void snooze(WakeWordService s, int minutes) {
        if (minutes > 0 || !JarvisNotifications.pressClock(true, null, Ringing::snoozeButton)) clock(s, minutes > 0 ? "snooze:" + minutes : "snooze");
        untilQuiet(s, 1800, () -> s.say(snoozed(Extras.nextAlarmAt(s), LocalDateTime.now()), s::endInteraction), () -> {
            int m = minutes > 0 ? minutes : 5;
            stop(s);
            AppOpener.open(s, PhoneActions.timer(m * 60));
            s.say(m + (m == 1 ? " more minute, Boss." : " more minutes, Boss."), s::endInteraction);
        });
    }

    /** "Okay Boss, it rings again at 6:05 AM." when that is within the hour. Plain Java (unit-tested). */
    static String snoozed(LocalDateTime next, LocalDateTime now) {
        long in = next == null ? -1 : java.time.Duration.between(now, next).toMinutes();
        return in < 0 || in > 60 ? "Snoozed, Boss." : "Okay Boss, it rings again at " + DailyBriefing.spokenTime(next.getHour(), next.getMinute()) + ".";
    }

    /**
     * "Cancel the timer". One that rings stops. Android has no command for one that still runs, and it used to be called stopped
     * while it ran on: Jarvis pauses it in the Clock app's notification, or on its screen, or says so.
     */
    static void timer(WakeWordService s, String heard) {
        if (alarm(s)) { TimerLeft.remember(s, heard, "alarm timer"); stop(s); s.say("Timer stopped, Boss.", s::endInteraction); return; }
        if (JarvisNotifications.pressClock(false, Ringing::moreButton, Ringing::endButton)) { TimerLeft.remember(s, heard, "alarm timer"); s.say("Timer stopped, Boss.", s::endInteraction); return; }
        Intent page = new Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        android.content.ComponentName app = page.resolveActivity(s.getPackageManager());
        AppOpener.open(s, page);
        int turn = s.turn;
        Runnable press = () -> {
            if (turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return;
            String key = WhatsAppSender.running() && app != null && app.getPackageName().equals(WhatsAppSender.foregroundApp()) ? timerKey() : null;
            if (key == null || WhatsAppSender.tap(key) == null) { timerLeftOn(s, heard); return; }
            WaitUntil.then(s.main, 2000, () -> !key.equals(timerKey()), () -> { // said only when the button did its work: it is "Start" now, or gone
                if (turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return;
                if (key.equals(timerKey())) { timerLeftOn(s, heard); return; }
                TimerLeft.remember(s, heard, "alarm timer");
                s.say("Timer stopped, Boss.", s::endInteraction);
            });
        };
        if (!WhatsAppSender.running() || app == null) { press.run(); return; }
        java.util.function.BooleanSupplier front = () -> app.getPackageName().equals(WhatsAppSender.foregroundApp()), shown = () -> front.getAsBoolean() && timerKey() != null;
        WaitUntil.then(s.main, 1800, shown, () -> { // Android 11's Clock app opens on its alarms: its "Timer" tab first
            String tab = front.getAsBoolean() && timerKey() == null ? WhatsAppSender.peek("Timer") : null;
            if (timerTab(tab)) WhatsAppSender.tap(tab);
            WaitUntil.then(s.main, 2000, shown, press);
        });
    }

    /** The tab "Timer", not "Timer 1" or "Set a timer". Plain Java (unit-tested). */
    static boolean timerTab(String label) { return label != null && Pattern.matches("(?is)\\s*timers?(?:\\s*,.*|\\s+tab\\b.*)?\\s*", label); }

    private static void timerLeftOn(WakeWordService s, String heard) {
        s.remember(heard, "timer: showing the Clock app's timers");
        s.say("Boss, I can't stop a running timer by myself. I've opened the Clock app's timers, please stop it there.", s::endInteraction);
    }

    /** The words on the timer's own button on the Clock app's screen now, or null. */
    private static String timerKey() {
        for (String k : new String[]{"Pause", "Stop", "Delete", "Reset"}) {
            String label = WhatsAppSender.peek(k);
            if (timerButton(label)) return label;
        }
        return null;
    }

    /** "Pause", "Stop timer"; never the "Stopwatch" tab, which "Stop" used to press while the timer ran on. Plain Java (unit-tested). */
    static boolean timerButton(String label) { return label != null && Pattern.matches("(?is)\\s*(?:pause|stop|delete|reset)\\b.*", label); }

    private static void untilQuiet(WakeWordService s, int ms, Runnable quiet, Runnable still) {
        if (!alarm(s)) { quiet.run(); return; }
        if (ms <= 0) { still.run(); return; }
        s.main.postDelayed(() -> untilQuiet(s, ms - 250, quiet, still), 250);
    }

    private static void clock(WakeWordService s, String target) { AppOpener.open(s, SystemControl.alarmIntent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
}
