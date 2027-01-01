package com.growthos.jarvis;

import java.time.LocalTime;

/**
 * Timers by name: "set a 5 minute tea timer", "cancel the tea timer", "chai ka timer band karo", "how much longer on the tea
 * timer". Jarvis doesn't keep timers itself: the Clock app runs them (AlarmClock.ACTION_SET_TIMER), and Jarvis writes each one
 * in its command log, with the sentence that named it ({@link TimerLeft}). Android has no command that stops a running timer
 * of the Clock app, by name or otherwise (ACTION_DISMISS_TIMER only ends one that rings). So a named timer that is the only
 * one running is stopped the way "cancel the timer" is ({@link Ringing#timer}); with more running, or none by that name,
 * Jarvis says so plainly and offers to open the Clock app's timers.
 */
final class TimerByName {
    private TimerByName() { }

    static final String JOB = "moto14:timerstop";

    private static final String NAME = "([a-z]+(?: [a-z]+)?)", THE = "(?:the |my |that |this )?", UNIT = "(seconds?|secs?|minutes?|mins?|hours?|hrs?)";
    private static final Pattern SET = Pattern.compile("^(?:please )?(?:set|start|put|make)(?: me)? (?:an? |the |my )?(\\d{1,3}) ?-?" + UNIT + " " + NAME + " timer(?: please)?$"
            + "|^(?:please )?(?:set|start|put)(?: me)? (?:an? )?timer (?:called|named) " + NAME + " (?:for|of) (\\d{1,3}) ?" + UNIT + "$");
    private static final String STOP_VERB = "(?:cancel|stop|end|delete|remove|clear|reset|kill|dismiss|turn off|switch off|shut off)";
    private static final String HINDI_OFF = "(?:(?:band|bandh|off|stop|cancel|delete|khatam|reset) (?:karo|kar do|kardo|kar dijiye|kar|chey|cheyi|cheyyi|cheyandi)|hatao|hata do|hatado|hata dijiye|band|bandh|stop|off|cancel|aapu|aapey|aapeyi|aapandi|teesey|teeseyi|tiseyi|teeseyandi)";
    private static final Pattern STOP = Pattern.compile("^(?:please )?(?:can you |could you )?" + STOP_VERB + " " + THE + NAME + " timer(?: please| now)?$"
            + "|^(?:please )?(?:turn|switch|shut) " + THE + NAME + " timer off(?: please| now)?$"
            + "|^(?:mera |meri |my |the |naa )?" + NAME + " (?:ka |ki |ke |wala |waala |wali )?timer (?:ko |ni )?" + HINDI_OFF + "(?: please| na)?$");
    private static final Pattern LEFT = Pattern.compile("^how much (?:longer|more time|more)(?: is (?:there|left))? (?:on|for|in) " + THE + NAME + " timer$"
            + "|^how long (?:until|till|before|is left on|is left for|left on|left for|more (?:on|for)) " + THE + NAME + " timer(?: (?:rings|goes off|is done|ends|finishes|will ring|will go off))?$"
            + "|^when (?:will|does|is) " + THE + NAME + " timer (?:ring|go off|end|finish|be done|done)$"
            + "|^is " + THE + NAME + " timer (?:done|finished|over)(?: yet)?$");
    /** Not a name: "cancel the running timer", "stop my kitchen timer", "the sleep timer" (music), "five minute timer". */
    private static final Pattern NOT_A_NAME = Pattern.compile("(?:.*\\b)?(?:the|my|a|an|this|that|all|every|both|each|any|running|current|last|first|second|new|other|old|countdown|count down|kitchen|cooking|sleep|music|video|screen"
            + "|alarm|reminder|it|one|minute|minutes|second|seconds|hour|hours|ka|ki|ke|wala|please|quick|short|two|three|four|five|six|seven|eight|nine|ten|twenty|thirty|fifteen)(?:\\b.*)?");

    /**
     * The command for a sentence about a named timer, or null. c: how it reads without this; only a sentence nothing else
     * understood (or a wrong "start a 5 minute tea timer" = open an app) is read here. t: small Latin letters.
     */
    static VoiceCommand parse(String t, VoiceCommand c) {
        if (t == null || c == null || t.length() > 70 || !t.contains("timer")) return null;
        boolean unknown = c.type == VoiceCommand.Type.UNKNOWN;
        if (!unknown && c.type != VoiceCommand.Type.OPEN_APP) return null;
        String s = Spoken.numbers(t).trim();
        Matcher m = SET.matcher(s);
        if (m.matches()) {
            String n = m.group(1) != null ? m.group(1) : m.group(5), unit = m.group(1) != null ? m.group(2) : m.group(6), name = m.group(1) != null ? m.group(3) : m.group(4);
            if (name(name) == null) return null;
            String[] timer = FunVoice.namedTimer("set a " + name + " timer for " + n + " " + unit);
            if (timer == null) return null;
            return timer[1].isEmpty() ? new VoiceCommand(VoiceCommand.Type.TIMER, timer[0], "") : new VoiceCommand(VoiceCommand.Type.INFO, "fun:timer:" + timer[0], timer[1]);
        }
        if (!unknown) return null;
        if ((m = STOP.matcher(s)).matches()) {
            String said = first(m), name = name(said);
            if (name == null && Pattern.matches("(?:the |my )?(?:kitchen|cooking|running|current|countdown|count down)", said)) return new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "timer"); // "stop the kitchen timer": the one timer
            return name == null ? null : new VoiceCommand(VoiceCommand.Type.INFO, JOB, name);
        }
        if ((m = LEFT.matcher(s)).matches()) { String name = name(first(m)); return new VoiceCommand(VoiceCommand.Type.INFO, "timer_left", name == null ? "" : name); }
        return null;
    }

    private static String first(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g);
        return null;
    }

    /** The timer's name, or null when it is no name. */
    static String name(String said) {
        if (said == null) return null;
        String n = Pattern.replaceFirst(said.trim(), " (?:ka|ki|ke|wala|waala|wali)$", "");
        return n.isEmpty() || NOT_A_NAME.matcher(n).matches() ? null : n;
    }

    // ---------- what to do ----------

    enum Kind { NONE, OVER, FINISHED, ONLY, MANY }

    /** What to do and, where Jarvis does nothing itself, what to say. */
    static final class Plan {
        final Kind kind;
        final String words;
        Plan(Kind kind, String words) { this.kind = kind; this.words = words; }
    }

    private static final String OPEN = " Shall I open the Clock app's timers?";

    /** log: Jarvis's command log, newest line first; now: the time. Plain Java (unit-tested). */
    static Plan plan(String log, LocalTime now, String name) {
        String named = log == null ? null : TimerLeft.only(log, name);
        if (named == null) return new Plan(Kind.NONE, "Boss, I didn't set a " + name + " timer, so I can't find it, and Android doesn't let me see the Clock app's own timers." + OPEN);
        int[] t = TimerLeft.lastTimer(named);
        if (t == null) return new Plan(Kind.OVER, "Boss, your " + name + " timer was already stopped.");
        int elapsed = Math.floorMod(now.toSecondOfDay() - t[0], 24 * 3600);
        if (elapsed >= t[1] + 60) return new Plan(Kind.FINISHED, "Boss, your " + name + " timer has already finished.");
        int running = running(log, now);
        if (running <= 1) return new Plan(Kind.ONLY, "");
        return new Plan(Kind.MANY, "Boss, you have " + running + " timers running, and Android doesn't let me stop one Clock timer by its name, so I haven't stopped any." + OPEN);
    }

    private static final Pattern LINE = Pattern.compile("^(\\d{1,2}):(\\d{2}) \".*\" -> (.*)$"), SET_LINE = Pattern.compile("^timer (\\d+) (hours?|minutes?|seconds)$");

    /** How many timers Jarvis set are still running: set, not finished, and not stopped after ("-> alarm timer"). */
    static int running(String log, LocalTime now) {
        int n = 0;
        if (log == null) return 0;
        for (String line : log.split("\n")) {
            Matcher m = LINE.matcher(line.trim());
            if (!m.matches()) continue;
            String result = m.group(3).trim();
            if (result.equals("alarm timer")) break; // "stop the timer" came after the older ones
            Matcher t = SET_LINE.matcher(result);
            if (!t.matches()) continue;
            int k = Integer.parseInt(t.group(1)), len = t.group(2).startsWith("hour") ? k * 3600 : t.group(2).startsWith("minute") ? k * 60 : k;
            int elapsed = Math.floorMod(now.toSecondOfDay() - (Integer.parseInt(m.group(1)) * 3600 + Integer.parseInt(m.group(2)) * 60), 24 * 3600);
            if (elapsed < len + 60) n++;
        }
        return n;
    }

    // ---------- doing it ----------

    /** "Cancel the tea timer". Main thread. */
    static void stop(WakeWordService s, String heard, String name, Runnable done) {
        if (Ringing.alarm(s)) { Ringing.timer(s, heard); return; } // it rings now: that one stops
        android.content.SharedPreferences p = WakeWordService.prefs(s);
        String today = java.time.LocalDate.now().toString(), log = p.getString(WakeWordService.KEY_COMMAND_LOG, ""), kept = p.getString(TimerLeft.KEY_KEPT, "");
        if (TimerLeft.timerLine(log) == null && kept.startsWith(today + "|")) log = log + "\n" + kept.substring(today.length() + 1); // the log keeps 50 lines
        Plan plan = plan(log, LocalTime.now(), name);
        if (plan.kind == Kind.ONLY) { Ringing.timer(s, heard); return; }
        s.remember(heard, "timer by name " + name + ": " + plan.kind.name().toLowerCase(java.util.Locale.ROOT));
        if (plan.kind == Kind.OVER || plan.kind == Kind.FINISHED) { s.say(plan.words, done); return; }
        s.say(plan.words, () -> s.listen(r -> {
            if (!Recipients.saidYes(r)) { s.say("Okay Boss, I didn't open it.", done); return; }
            AppOpener.open(s, new android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            s.say("Here are the Clock app's timers, Boss. Please stop the " + name + " timer there.", done);
        }));
    }
}
