package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Second look at what {@link VoiceCommand#parse} made of a sentence, for wordings it got wrong (found by running
 * everyday English and Hinglish commands through the parser):
 * <ul>
 * <li>"ravi ko whatsapp pe hello bolo" sent the words "whatsapp pe hello"; now just "hello".</li>
 * <li>"media volume full", "set ring volume to max", "ringtone full karo" weren't understood.</li>
 * </ul>
 * Pure Java, unit-tested.
 */
final class Understand {
    private static final Pattern MSG_APP = Pattern.compile("^(?:on\\s+)?(?:whatsapp|sms|message|msg)\\s+(?:pe|par|pai|se|mein|me|lo|par se)\\s+(.+)$");
    private static final Pattern STREAM = Pattern.compile("^(?:please\\s+)?(?:set\\s+|make\\s+|turn\\s+)?(?:the\\s+|my\\s+)?(media|music|video|ring|ringer|ringtone|notification|notifications|alarm|call|in[- ]call)"
            + "(?:\\s+(?:volume|sound|tone))?(?:\\s+(?:to|at|ko))?\\s+(full|max|maximum|zero|0|mute|off|low|\\d{1,3})(?:\\s*(?:percent|%))?(?:\\s+(?:karo|kar do|kardo|cheyi|please))?$");

    private Understand() { }

    static VoiceCommand fix(String text, VoiceCommand c) {
        if (c == null || text == null) return c;
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        // A message that kept the app's name: "ravi ko whatsapp pe hello bolo".
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && c.message != null) {
            Matcher m = MSG_APP.matcher(c.message.trim().toLowerCase(Locale.ROOT));
            if (m.matches()) return new VoiceCommand(c.type, c.target, m.group(1).trim());
        }
        if (c.type == VoiceCommand.Type.UNKNOWN) {
            Matcher s = STREAM.matcher(t);
            if (s.matches()) return stream(s.group(1), s.group(2));
        }
        return c;
    }

    private static VoiceCommand stream(String which, String level) {
        String w = which.replace("-", " ");
        String v = level.matches("full|max|maximum") ? "100" : level.matches("zero|0|mute|off") ? "0" : level.equals("low") ? "20" : String.valueOf(Math.min(100, Integer.parseInt(level)));
        if (w.matches("media|music|video")) return v.equals("100") ? new VoiceCommand(VoiceCommand.Type.VOLUME, "max") : new VoiceCommand(VoiceCommand.Type.VOLUME_SET, v);
        String s = w.startsWith("ring") ? "ring" : w.startsWith("notification") ? "notification" : w.equals("alarm") ? "alarm" : "call";
        return new VoiceCommand(VoiceCommand.Type.STREAM_VOLUME, s + ":" + v);
    }

}
