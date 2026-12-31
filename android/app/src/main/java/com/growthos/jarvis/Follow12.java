package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Follow-ups said right after Jarvis did something, without the wake word, worked out on the phone:
 * "and the bluetooth too" / "bluetooth bhi" / "bluetooth kuda" after "turn on wifi" (same switch, same state),
 * "also turn off the torch" / "aur volume full" (a whole command after a leading "and/also/aur"),
 * "cancel that" / "cancel the alarm" / "woh cancel karo" after setting an alarm or a reminder, and
 * "phir se karo" / "dobara karo" / "ek baar aur" (do it again). Plain Java, unit-tested.
 */
final class Follow12 {
    private Follow12() { }

    private static String clean(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^(?:hey\\s+|ok\\s+|okay\\s+)?(?:jarvis|kalki)\\s+", "").replaceFirst("(?!" + VoicePatterns.BOSS_NAMED + " boss$)\\s+(?:please|boss|jarvis)$", "");
    }

    /** "and ...", "also ...", "aur ...", "and then ...", "inka ...": the words that join this to what was just done. */
    private static final Pattern LEAD = Pattern.compile("^(?:and also|and then|and|also|plus|then|aur phir|aur fir|aur|phir|fir|inka|mariyu)\\s+(.+)$");

    /**
     * The command after a leading "and/also/aur" ("also turn off the torch" → "turn off the torch"), or null when the rest
     * is no command Jarvis knows (the AI then reads the whole sentence). A call or message still asks as it does today.
     */
    static String afterLead(String text) {
        Matcher m = LEAD.matcher(clean(text));
        if (!m.matches()) return afterFiller(text);
        String rest = m.group(1).replaceFirst("\\s+(?:too|as well)$", "").trim();
        if (rest.isEmpty()) return null;
        VoiceCommand c = VoiceCommand.parse(rest);
        if (c.type != VoiceCommand.Type.UNKNOWN && !c.loose) return rest;
        if (AskMissing.bare(rest) != null || MultiTask.parts(rest).size() >= 2) return rest;
        return null;
    }

    /**
     * Several jobs said after a filler or a polite start ("yaar turn on wifi and bluetooth", "please turn on wifi and
     * bluetooth", "okay lock the phone and turn off torch"): the jobs without it, or null. One job with filler is already
     * read by the parser itself ({@link Reword3}).
     */
    static String afterFiller(String text) {
        String t = clean(text);
        String rest = VoicePatterns.stripRepeated(t, VoiceCommand.POLITE_START);
        String unfilled = Reword3.unfill(rest);
        if (unfilled != null) rest = VoicePatterns.stripRepeated(unfilled, VoiceCommand.POLITE_START);
        if (rest.isEmpty() || rest.equals(t)) return null;
        return MultiTask.parts(rest).size() >= 2 || VoiceCommand.steps(rest).size() >= 2 ? rest : null;
    }

    /**
     * "cancel that" only takes back what was done this recently. The last action is kept for 15 minutes, and a "cancel that"
     * heard much later (the TV, someone else in conversation mode) must not delete a reminder or an alarm set long ago.
     */
    static final long CANCEL_WINDOW_MS = 2 * 60_000L;

    /** What to run for a follow-up about the last action ("bluetooth too", "cancel that"), or null. */
    static java.util.List<VoiceCommand> next(VoiceCommand last, String text) { return next(last, text, 0); }

    /** The same, with how long ago (ms) the last action was done: "cancel that" counts only within {@link #CANCEL_WINDOW_MS}. */
    static java.util.List<VoiceCommand> next(VoiceCommand last, String text, long sinceLastMs) { return next(last, text, sinceLastMs, Long.MAX_VALUE); }

    /**
     * "bluetooth too" only this soon after the last action when heard without the wake word: the TV saying "and location too"
     * a few minutes later must not switch anything on.
     */
    static final long TOO_WINDOW_MS = 30_000L;

    /** The same; a "too" follow-up counts only within tooWindowMs of the last action ({@link #TOO_WINDOW_MS} in Conversation). */
    static java.util.List<VoiceCommand> next(VoiceCommand last, String text, long sinceLastMs, long tooWindowMs) {
        VoiceCommand c = sinceLastMs <= tooWindowMs ? too(last, text) : null;
        if (c == null && sinceLastMs <= CANCEL_WINDOW_MS) c = cancelThat(last, text);
        if (c == null) return null;
        java.util.List<VoiceCommand> out = new java.util.ArrayList<>();
        out.add(c);
        return out;
    }

    /** "and the bluetooth too", "bluetooth also", "same for bluetooth", "bluetooth bhi", "bluetooth kuda": the other thing. */
    private static final Pattern TOO = Pattern.compile("^(?:(?:and|also|aur|plus|inka)\\s+)*(?:(?:do the same|same|the same)\\s+(?:for|with)\\s+)?(?:the\\s+|my\\s+)?"
            + "([a-z][a-z ]{1,24}?)(?:\\s+(?:too|as well|also|bhi|kuda|kooda|ni kuda|ki kuda))?$");
    private static final Pattern MARK = Pattern.compile("^(?:and|also|aur|plus|inka)\\s.+|.+\\s(?:too|as well|also|bhi|kuda|kooda)$|^(?:do the same|same|the same)\\s+(?:for|with)\\s.+");
    private static final Set<VoiceCommand.Type> SWITCHES = EnumSet.of(VoiceCommand.Type.TOGGLE, VoiceCommand.Type.TORCH, VoiceCommand.Type.DND,
            VoiceCommand.Type.ROTATE);
    private static final Set<VoiceCommand.Type> LEVELS = EnumSet.of(VoiceCommand.Type.VOLUME, VoiceCommand.Type.BRIGHTNESS);

    /** The same action on another thing ("turn on wifi" then "and the bluetooth too" → bluetooth on), or null. */
    static VoiceCommand too(VoiceCommand last, String text) {
        if (last == null) return null;
        String t = clean(text);
        if (!MARK.matcher(t).matches()) return null;
        Matcher m = TOO.matcher(t);
        if (!m.matches()) return null;
        String thing = m.group(1).trim();
        if (thing.isEmpty() || thing.split(" ").length > 3) return null;
        if (SWITCHES.contains(last.type)) {
            String state = last.type == VoiceCommand.Type.TOGGLE ? last.message : last.target;
            if (!"on".equals(state) && !"off".equals(state)) return null;
            VoiceCommand c = VoiceCommand.parse("turn " + state + " " + thing);
            if (!SWITCHES.contains(c.type) || c.loose || !harmless(c)) return null;
            if (c.type == last.type && c.target.equals(last.target) && c.message.equals(last.message)) return null;
            return c;
        }
        if (LEVELS.contains(last.type) && ("up".equals(last.target) || "down".equals(last.target))) {
            VoiceCommand c = VoiceCommand.parse(thing + " " + last.target);
            if (!LEVELS.contains(c.type) || c.type == last.type || !last.target.equals(c.target)) return null;
            return c;
        }
        return null;
    }

    /**
     * Only these are switched by a "too" follow-up: wifi, bluetooth, torch, do not disturb (volume and brightness are levels).
     * Location, hotspot, mobile data, airplane mode and rotation need the whole command.
     */
    static boolean harmless(VoiceCommand c) {
        if (c == null) return false;
        if (c.type == VoiceCommand.Type.TORCH || c.type == VoiceCommand.Type.DND) return true;
        return c.type == VoiceCommand.Type.TOGGLE && ("wifi".equals(c.target) || "bluetooth".equals(c.target));
    }

    private static final Pattern CANCEL = Pattern.compile("^(?:no\\s+|actually\\s+|wait\\s+)?(?:cancel|delete|remove|scrap)\\s+(?:that|it|this|the\\s+(?:alarm|reminder)|that\\s+(?:alarm|reminder))$"
            + "|^(?:woh|wo|vo|ye|yeh|use|usko|adi|daanni|danni)\\s+(?:cancel|delete|hata)\\s+(?:karo|kar do|kardo|do|cheyyi|chey|chesey|chesei)$"
            + "|^(?:alarm|reminder)\\s+(?:cancel|hata)\\s+(?:karo|kar do|kardo|do|cheyyi|chey|chesey)$");

    /** "cancel that" right after an alarm or reminder was set: what takes it back, or null (then nothing special). */
    static VoiceCommand cancelThat(VoiceCommand last, String text) {
        if (last == null) return null;
        String t = clean(text);
        if (!CANCEL.matcher(t).matches()) return null;
        boolean saysAlarm = t.contains("alarm"), saysReminder = t.contains("reminder");
        switch (last.type) {
            case ALARM:
                if (saysReminder || last.target == null || !last.target.matches("\\d{2}:\\d{2}")) return null;
                return new VoiceCommand(VoiceCommand.Type.ALARM_CONTROL, "cancel:" + last.target);
            case REMINDER:
                if (saysAlarm || last.message == null || last.message.isEmpty()) return null;
                return new VoiceCommand(VoiceCommand.Type.REMINDER_DELETE, last.message, ThenThat.NEWEST);
            default:
                return saysAlarm || saysReminder ? null : VoiceCommand.inverse(last);
        }
    }

    private static final Pattern AGAIN = Pattern.compile("^(?:phir se|fir se|dobara|ek baar aur|ek aur baar|ek baar phir|ek baar fir)(?:\\s+(?:karo|kar do|kardo|chalao))?$");

    /** "phir se karo", "dobara karo", "ek baar aur": do the last thing again. A bare "phir se" / "dobara" may mean
     *  "say it again", so those words alone only count with "karo". */
    static boolean again(String text) {
        String t = clean(text);
        if (!AGAIN.matcher(t).matches()) return false;
        return t.startsWith("ek ") || t.endsWith("karo") || t.endsWith("kar do") || t.endsWith("kardo") || t.endsWith("chalao");
    }
}
