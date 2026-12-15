package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Device wordings the other rules missed. Volume: "turn down the volume", "bring the sound up", "volume 50",
 * "increase volume to 70", "volume to max", "unmute the phone". Torch: "put the torch on", "light on". Brightness: "turn the
 * brightness up". Apps: "go to youtube" (only for app names Jarvis knows, so "go to bed" is not an app).
 * Pure Java, unit-tested.
 */
final class SpokenDevice {
    private SpokenDevice() { }

    private static final String SOUND = "(?:the\\s+|my\\s+|phone\\s+|media\\s+)?(?:volume|sound)";
    private static final Pattern UP_DOWN = Pattern.compile("^(?:turn|bring|put|crank|push)\\s+(up|down)\\s+" + SOUND + "(?:\\s+(?:a bit|a little|a little bit|some|more))?$"
            + "|^(?:turn|bring|make|put)\\s+" + SOUND + "\\s+(up|down|louder|lower|softer|quieter)(?:\\s+(?:a bit|a little|a little bit|some|more))?$"
            + "|^(?:make it|a bit|a little|little)\\s+(louder|quieter|softer|lower)$"
            + "|^(increase|raise|decrease|reduce|lower)\\s+" + SOUND + "\\s+(?:by\\s+)?(?:a bit|a little|a little bit|a little more|some|slightly|more|one step)$");
    private static final Pattern LEVEL = Pattern.compile("^(?:(?:set|put|keep|make|change|turn|bring|increase|raise|decrease|reduce|lower)\\s+)?" + SOUND
            + "\\s+(?:to\\s+|at\\s+|on\\s+|level\\s+(?:to\\s+)?)?(\\d{1,3})\\s*(?:%|percent|per cent)?$");

    private static final Pattern TOP = Pattern.compile("^(?:(?:set|put|keep|make|turn|bring)\\s+)?" + SOUND + "\\s+(?:to|at|on)\\s+(?:the\\s+)?(max|maximum|full|highest|top|min|minimum|lowest|zero)$"
            + "|^(?:max|maximum|full)\\s+(?:volume|sound)$");

    private static final Pattern UNMUTE = Pattern.compile("^(?:unmute|un mute)\\s+(?:the\\s+|my\\s+)?(?:phone|mobile|sound|media|music)$");
    private static final Pattern TORCH = Pattern.compile("^(?:put|keep|turn|switch)\\s+(?:the\\s+|my\\s+)?(?:torch|flashlight|flash light|flash)\\s+(on|off)$"
            + "|^(?:the\\s+)?(?:phone\\s+)?(?:light|flash light)\\s+(on|off)$");
    private static final Pattern BRIGHT = Pattern.compile("^(?:turn|bring|put|make)\\s+(?:the\\s+|my\\s+)?(?:screen\\s+)?brightness\\s+(up|down|higher|lower)$");
    private static final Pattern GO_TO_APP = Pattern.compile("^(?:go|goto|switch)\\s+(?:to|into)\\s+(?:the\\s+|my\\s+)?(.+?)(?:\\s+(?:app|application))?$");

    /** VOLUME up/down or VOLUME_SET 0-100, or null. */
    static VoiceCommand parse(String t) {
        Matcher m = UP_DOWN.matcher(t);
        if (m.matches()) {
            String w = "down";
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) { w = m.group(g); break; }
            boolean up = w.equals("up") || w.equals("louder") || w.equals("increase") || w.equals("raise");
            return new VoiceCommand(VoiceCommand.Type.VOLUME, up ? "up" : "down");
        }
        if (UNMUTE.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.VOLUME, "unmute");
        if ((m = TORCH.matcher(t)).matches()) return new VoiceCommand(VoiceCommand.Type.TORCH, m.group(1) != null ? m.group(1) : m.group(2));
        if ((m = BRIGHT.matcher(t)).matches()) return new VoiceCommand(VoiceCommand.Type.BRIGHTNESS, m.group(1).matches("up|higher") ? "up" : "down");
        if ((m = GO_TO_APP.matcher(t)).matches() && AppMatcher.isKnownApp(m.group(1))) return new VoiceCommand(VoiceCommand.Type.OPEN_APP, m.group(1));
        m = TOP.matcher(t);
        if (m.matches()) {
            String w = m.group(1) == null ? "max" : m.group(1);
            return w.matches("min|minimum|lowest|zero") ? new VoiceCommand(VoiceCommand.Type.VOLUME_SET, "0") : new VoiceCommand(VoiceCommand.Type.VOLUME, "max");
        }
        m = LEVEL.matcher(t);
        if (m.matches()) {
            int n = Integer.parseInt(m.group(1));
            if (n <= 100) return new VoiceCommand(VoiceCommand.Type.VOLUME_SET, String.valueOf(n));
        }
        return null;
    }
}
