package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small everyday voice features that need no internet and no new permission, in English, Hindi and Telugu:
 * a stopwatch kept by Jarvis itself ("start the stopwatch", "stopwatch kitna hua", "stopwatch aapu"),
 * a spoken countdown ("count down from 10", "10 se ulti ginti karo"), "what did I ask you last"
 * ("maine last kya bola", "nenu last em adiganu") and "pick a number between 1 and 10" without the word
 * "random" ("1 se 10 ke beech koi number batao").
 *
 * Whole-sentence rules only, used by {@link Everyday#parse}, so no sentence that already worked changes meaning.
 * Parsing and wording are plain Java (unit-tested in RoundTwelveFeaturesTest); {@link FunVoiceJobs} does the rest.
 */
final class FunVoice {
    private FunVoice() { }

    private static final String SW = "(?:stop ?watch|stopwatch)";
    private static final String HI_DO = "(?:karo|kar do|kardo|kar|kijiye|cheyyi|cheyi|chey|cheyandi)";
    private static final Pattern SW_START = Pattern.compile("^(?:start|begin|run|turn on|switch on)\\s+(?:the\\s+|a\\s+|my\\s+)?" + SW + "$"
            + "|^" + SW + "\\s+(?:start|on|chalu|shuru|begin)(?:\\s+" + HI_DO + ")?$|^" + SW + "\\s+(?:start|on|shuru)\\s+(?:cheyyi|cheyi|chey|cheyandi|pettu)$");
    private static final Pattern SW_STOP = Pattern.compile("^(?:stop|pause|end|turn off|switch off)\\s+(?:the\\s+|my\\s+)?" + SW + "$"
            + "|^" + SW + "\\s+(?:stop|off|band|bandh|roko|rok do|aapu|apu|aapandi|ఆపు)(?:\\s+" + HI_DO + ")?$");
    private static final Pattern SW_CHECK = Pattern.compile("^(?:check|read|show)\\s+(?:me\\s+)?(?:the\\s+|my\\s+)?" + SW + "(?:\\s+time)?$"
            + "|^(?:how much|how long|what)(?:\\s+time)?\\s+(?:is\\s+|has\\s+)?(?:on\\s+)?(?:the\\s+|my\\s+)?" + SW + "(?:\\s+(?:at|showing|say|been running|running))?$"
            + "|^how long has (?:the |my )?" + SW + " been running$|^what(?:'s| is) (?:the |my )?" + SW + "(?: time| at| showing)?$"
            + "|^" + SW + "\\s+(?:time|status|kitna hua|kitna hua hai|kitna time hua|kitne hue|kya hua|kitna|entha|entha ayyindi|enta ayyindi|entha time ayyindi)$");
    private static final Pattern SW_RESET = Pattern.compile("^(?:reset|clear|restart)\\s+(?:the\\s+|my\\s+)?" + SW + "$|^" + SW + "\\s+(?:reset|clear)(?:\\s+" + HI_DO + ")?$");

    /** "count down from 10", "start a countdown"; a bare "countdown" (a film, a TV show) starts nothing. */
    private static final Pattern COUNTDOWN = Pattern.compile("^(?:please\\s+)?(?:do|start) a count\\s*down(?:\\s+(?:from|starting from|starting at)\\s+(\\d{1,2}))?$"
            + "|^(?:please\\s+)?count\\s*down\\s+(?:from|starting from|starting at)\\s+(\\d{1,2})$"
            + "|^(?:(\\d{1,2})\\s+(?:se|say)\\s+)?ulti\\s+(?:ginti|gintee)(?:\\s+(?:karo|kar do|kardo|bolo|sunao|gino))?$"
            + "|^(\\d{1,2})\\s+(?:nundi|nunchi|se)\\s+(?:count\\s*down|countdown|reverse count)(?:\\s+(?:cheyyi|cheyi|chey|karo|kar do|cheppu))?$");

    private static final Pattern LAST_ASKED = Pattern.compile("^what (?:did|was it) i (?:ask|say|tell)(?: you)?(?: (?:last|last time|before|earlier|just now|a moment ago))$"
            + "|^what did i (?:last|just) ask(?: you)?$"
            + "|^(?:maine|mainey|mene|maine tumse|mene tumse)\\s+(?:abhi\\s+|last\\s+|pichli baar\\s+|pehle\\s+|abhi abhi\\s+)?(?:kya|kia)\\s+(?:bola|kaha|poocha|pucha|pucha tha|poocha tha|bola tha|kaha tha)(?:\\s+tha)?$"
            + "|^nenu\\s+(?:last\\s+|mundu\\s+|inthaku mundu\\s+|ippudu\\s+)?(?:em|emi|emiti|enti)\\s+(?:adiganu|annanu|cheppanu|adigaanu)$");

    private static final Pattern NUMBER = Pattern.compile("^(?:pick|choose|give me|tell me|say|think of|select)\\s+(?:me\\s+)?(?:a|any|one|some)\\s+number(?:\\s+(?:between|from)\\s+(-?\\d+)\\s+(?:and|to)\\s+(-?\\d+))?$"
            + "|^(-?\\d+)\\s+(?:se|say)\\s+(-?\\d+)\\s+(?:ke beech|tak|ke bich)\\s+(?:me\\s+|mein\\s+)?(?:koi|ek|ek koi)\\s+number\\s+(?:batao|bolo|chuno|do|bata do)$"
            + "|^(-?\\d+)\\s+(?:nundi|nunchi)\\s+(-?\\d+)\\s+(?:lopu|madhyalo|varaku)\\s+(?:oka|edaina|edo oka)\\s+number\\s+(?:cheppu|cheppandi|ivvu)$");

    private static final String LEN = "(\\d{1,3})\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?|ghante|ghanta|minute ka|minat|nimishala|nimishalu|nimisham|gantala|ganta)";
    private static final String LABEL = "([a-z][a-z ]{0,30}?)";
    /** A timer with a name: "set a 10 minute timer for rice", "set a timer for 10 minutes for the rice", "set a pasta timer for 8 minutes". */
    private static final Pattern NAMED_TIMER = Pattern.compile("^(?:set|start|put)\\s+(?:an?\\s+)?" + LEN + "\\s+timer\\s+(?:for|called|named)\\s+(?:the\\s+|my\\s+)?" + LABEL + "$"
            + "|^" + LEN + "\\s+timer\\s+(?:for|called|named)\\s+(?:the\\s+|my\\s+)?" + LABEL + "$"
            + "|^(?:set|start|put)\\s+(?:an?\\s+)?timer\\s+(?:for|of)\\s+" + LEN + "\\s+(?:for|called|named)\\s+(?:the\\s+|my\\s+)?" + LABEL + "$"
            + "|^(?:set|start|put)\\s+(?:an?\\s+|the\\s+|my\\s+)?" + LABEL + "\\s+timer\\s+(?:for|of)\\s+" + LEN + "()$"
            + "|^" + LABEL + "\\s+(?:ke liye|ka|ki|kosam|ki koraku)\\s+" + LEN + "\\s+(?:ka\\s+)?timer\\s+(?:lagao|laga do|lagado|set karo|rakho|pettu|petti|set cheyyi)()$");

    /**
     * Words that are no name for a timer: "set the timer for 10 minutes" (a plain timer, not one called "the"), "set a new /
     * quick / another / countdown timer", "for us / for you / for later", a sentence cut off after "for the".
     */
    private static final Pattern JUNK_LABEL = Pattern.compile("^(?:the|my|your|our|this|new|another|other|quick|short|simple|small|normal|regular"
            + "|first|second|third|next|one|count ?down|reverse|us|you|him|her|them|everyone|someone|somebody|now|later|today|tonight|please|some|ok|okay)$");

    /** {seconds, label} for a named timer ({seconds, ""} when the "name" is only a word like "new" or "the"), or null. */
    static String[] namedTimer(String t) {
        Matcher m = NAMED_TIMER.matcher(t);
        if (!m.matches()) return null;
        String n = null, unit = null, label = null;
        for (int g = 1; g <= m.groupCount(); g++) {
            String v = m.group(g);
            if (v == null) continue;
            if (n == null && v.matches("\\d+")) n = v;
            else if (n != null && unit == null) unit = v;
            else if (!v.isEmpty() && label == null && !v.matches("\\d+")) label = v;
        }
        if (n == null || unit == null || label == null) return null;
        label = label.trim();
        if (label.isEmpty() || label.split(" ").length > 4 || label.matches("(?:.*\\b)?(?:me|it|this|that|a|an|and|minutes?|seconds?|hours?|timer|alarm|reminder|ten|five|twenty|thirty)(?:\\b.*)?")) return null;
        int k = Integer.parseInt(n), secs = unit.matches("sec.*") ? k : unit.matches("h.*|ghant.*|gant.*") ? k * 3600 : k * 60;
        if (secs < 1 || secs > 24 * 3600) return null;
        // "set a new timer for 5 minutes", "set the timer for 10 minutes": a plain timer (label ""), not one named "new".
        return new String[]{String.valueOf(secs), JUNK_LABEL.matcher(label).matches() ? "" : label};
    }

    /** "10 minutes", "2 hours", "90 seconds": the wording the timer log uses, so "how much time is left" ({@link TimerLeft}) knows it. */
    static String length(int secs) {
        return secs % 3600 == 0 ? secs / 3600 + " hour" + (secs == 3600 ? "" : "s") : secs % 60 == 0 ? secs / 60 + " minute" + (secs == 60 ? "" : "s") : secs + " seconds";
    }

    /** {type, target, message} for {@link Everyday#parse}, or null. Targets start with "fun:". */
    static String[] parse(String t) {
        if (t == null) return null;
        String[] timer = namedTimer(t);
        if (timer != null) return timer[1].isEmpty() ? new String[]{"TIMER", timer[0], ""} : new String[]{"INFO", "fun:timer:" + timer[0], timer[1]};
        boolean sw = t.contains("watch"); // every stopwatch wording has "stopwatch" or "stop watch": skip the four big patterns otherwise
        if (sw && SW_START.matcher(t).matches()) return info("fun:sw:start");
        if (sw && SW_STOP.matcher(t).matches()) return info("fun:sw:stop");
        if (sw && SW_CHECK.matcher(t).matches()) return info("fun:sw:check");
        if (sw && SW_RESET.matcher(t).matches()) return info("fun:sw:reset");
        Matcher m = COUNTDOWN.matcher(t);
        if (m.matches()) {
            String n = null;
            for (int g = 1; g <= m.groupCount() && n == null; g++) n = m.group(g);
            int from = n == null ? 10 : Integer.parseInt(n);
            return from >= 2 && from <= 30 ? info("fun:countdown:" + from) : null;
        }
        if (LAST_ASKED.matcher(t).matches()) return info("fun:last_asked");
        m = NUMBER.matcher(t);
        if (m.matches()) {
            String a = null, b = null;
            for (int g = 1; g <= 5; g += 2) if (m.group(g) != null) { a = m.group(g); b = m.group(g + 1); }
            if (a == null) return info("fun:number:1-100");
            if (a.length() > 15 || b.length() > 15) return null; // too long to be a real range
            long x = Long.parseLong(a), y = Long.parseLong(b);
            if (x > y) { long z = x; x = y; y = z; }
            return y - x <= 1_000_000_000L ? info("fun:number:" + x + "-" + y) : null;
        }
        return null;
    }

    /** A named timer ("set a pasta timer for 15 minutes"): a misheard 15/50 would run the wrong length, so it is asked like a plain timer. */
    static boolean usesNumber(VoiceCommand c) {
        return c != null && c.type == VoiceCommand.Type.INFO && c.target != null && c.target.startsWith("fun:timer:");
    }

    private static String[] info(String target) { return new String[]{"INFO", target, ""}; }

    /** "10. 9. 8. … 1. Go!" (spoken with a pause after each number). */
    static String countdown(int from) {
        StringBuilder b = new StringBuilder();
        for (int i = from; i >= 1; i--) b.append(i).append(". ");
        return b.append("Go!").toString();
    }

    /** "1 hour, 2 minutes and 5 seconds", "45 seconds", "less than a second". */
    static String duration(long ms) {
        long s = Math.max(0, ms) / 1000, h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (s == 0) return "less than a second";
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (h > 0) parts.add(h + (h == 1 ? " hour" : " hours"));
        if (m > 0) parts.add(m + (m == 1 ? " minute" : " minutes"));
        if (sec > 0) parts.add(sec + (sec == 1 ? " second" : " seconds"));
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    }

    /**
     * The stopwatch: start = when it was started (0 = not running), stopped = the time it showed when it was stopped
     * (0 = none). Returns {what to say, new start, new stopped}.
     */
    static String[] stopwatch(String action, long start, long stopped, long now) {
        boolean running = start > 0 && start <= now;
        switch (action) {
            case "start":
                if (running) return new String[]{"Boss, the stopwatch is already running: " + duration(now - start) + " so far.", "" + start, "" + stopped};
                return new String[]{"Stopwatch started, Boss. Say stop the stopwatch when you're done.", "" + now, "0"};
            case "stop":
                if (running) { long e = now - start; return new String[]{"Stopwatch stopped at " + duration(e) + ", Boss.", "0", "" + Math.max(1, e)}; }
                return new String[]{stopped > 0 ? "Boss, the stopwatch isn't running. It last stopped at " + duration(stopped) + "."
                        : "Boss, the stopwatch isn't running. Say start the stopwatch.", "0", "" + stopped};
            case "reset":
                return new String[]{"Stopwatch reset, Boss.", "0", "0"};
            default:
                if (running) return new String[]{duration(now - start) + " so far on the stopwatch, Boss.", "" + start, "" + stopped};
                return new String[]{stopped > 0 ? "The stopwatch stopped at " + duration(stopped) + ", Boss."
                        : "Boss, the stopwatch isn't running. Say start the stopwatch.", "0", "" + stopped};
        }
    }

    private static final Pattern LOG_LINE = Pattern.compile("^(\\d{1,2}:\\d{2}) \"(.*)\" -> (.*)$");

    /**
     * What the user asked last, from Jarvis's command log (newest line first, written as {@code 10:32 "heard" -> result}),
     * skipping empty turns and earlier "what did I ask" questions.
     */
    static String lastAsked(String log) {
        if (log != null) {
            for (String line : log.split("\n")) {
                Matcher m = LOG_LINE.matcher(line.trim());
                if (!m.matches()) continue;
                String heard = m.group(2).trim();
                // Not the owner's words (the TV, another voice, Jarvis's own echo) and empty turns are no question of theirs.
                if (heard.isEmpty() || heard.equals("(nothing)") || m.group(3).startsWith("last asked") || m.group(3).startsWith("ignored")) continue;
                String[] p = parse(heard.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}0-9 ']", "").replaceAll("\\s+", " ").trim());
                if (p != null && p[1].equals("fun:last_asked")) continue;
                // "remember my ATM pin is 4321": the log keeps the words, but a password, PIN or code is never read out loud.
                if (Memory.secret(heard) || AgentRules.saysSecret(heard) || m.group(3).startsWith("refused to store"))
                    return "Boss, at " + m.group(1) + " you said something with a password, PIN or code in it, so I won't read it out.";
                return "Boss, at " + m.group(1) + " you said: " + heard + ".";
            }
        }
        return "Boss, I don't have anything you asked before this.";
    }
}
