package com.growthos.jarvis;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The video or song that is on now: "close this video", "video ko play karo", "video aapeyyi", "thoda aage karo".
 * Some were a search ("video ko") or an app to close ("video"); others needed the online AI. Plain Java (VideoWordsTest).
 */
final class VideoWords {
    private VideoWords() { }

    private static final String THE = "(?:(?:the|this|that|my|is|ye|yeh|ee|aa)\\s+)*(?:youtube\\s+)?";
    private static final String VIDEO = THE + "(?:videos?|movie|film|cinema|clip|player|episode|reels?|shorts?)", SONG = THE + "(?:songs?|music|audio|gaan[ae]|gan[ae]|paata|pata)";
    private static final String KO = "(?:\\s+(?:ko|ni|nu|ki))?", NOW = "(?:" + VIDEO + "|" + SONG + ")" + KO;
    /** "Do it" in Hindi and Telugu, after an English word. */
    private static final String DO = "\\s+(?:karo|kar\\s*do|karna|kariye|kar\\s+dijiye|kijiye|ch[ei]y*[iu]?|chey+andi|ches[ei]y*[iu]?)";
    private static final String MOVE = "(?:" + DO + "|\\s+(?:badhao|badha\\s+do|le\\s+jao|jao|jarupu|jaruputhava|vellu|pampu|teesukellu|tisukellu))";

    private static final Pattern MUTE = Pattern.compile("^(?:mute|unmute)\\s+(?:" + VIDEO + "|(?:the\\s+)?(?:youtube|tv))$");
    private static final Pattern SMALLER = Pattern.compile("^minimi[sz]e\\s+" + VIDEO + "$|^" + VIDEO + KO + "\\s+(?:minimi[sz]e|chh?ota|chinnaga)" + DO + "$");
    private static final Pattern CLOSE = Pattern.compile("^(?:close|exit|leave|quit|get\\s+out\\s+of|come\\s+out\\s+of)\\s+" + VIDEO + "$"), CLOSE_SONG = Pattern.compile("^(?:close|exit|quit|mute)\\s+" + SONG + "$");
    private static final Pattern PAUSE = Pattern.compile("^" + NOW + "\\s+(?:(?:pause|stop|bandh?)" + DO + "|rok\\s*do|roko|ruka\\s*do|a+pu|a+pandi|a+pe\\s?y*[iu]?|a+pesey+[iu]?|nilupu)$");
    private static final Pattern PLAY = Pattern.compile("^" + NOW + "\\s+(?:malli\\s+|wapas\\s+|phir\\s+se\\s+|again\\s+)?(?:play|resume|start|chalu|shuru)" + DO + "$");
    /** "Video play cheyi": the one in the list on the screen, a rule of its own. */
    private static final Pattern THAT_ONE = Pattern.compile("^" + VIDEO + "\\s+(?:play|start|chalu|shuru)" + DO + "$");
    private static final Pattern MOVED = Pattern.compile("^(?:(?<now>" + NOW + ")\\s+)?(?:(?:thoda(?:\\s+sa)?|konchem|aur|inka)\\s+)?(?:(?<n>\\d{1,3})\\s*(?<unit>seconds?|secs?|minutes?|mins?)\\s+)?(?:(?<on>aage+y?|aagay|mundh?u\\s?ku|forward)|peeche+|piche+|venakk?[iu]|venakaku|rewind)" + MOVE + "?$");
    /** "Venakki vellu", "peeche jao": the screen before this one. "Forward karo": a message, in WhatsApp. */
    private static final Pattern NOT_THE_VIDEO = Pattern.compile(".*\\s(?:jao|vellu)$|.*\\b(?:forward|rewind)\\b.*");
    private static final Pattern CAPTIONS = Pattern.compile("^(?:subtitles?|captions?)\\s+(?:(?:on|off|chalu|bandh?)(?:" + DO + ")?|pettu|dikhao|chupinchu|lagao|hatao|teesey+[iu]?)$");
    private static final Pattern SUBSCRIBE = Pattern.compile("^(?:(?:is|ye|yeh|ee)\\s+)?channel" + KO + "\\s+subscribe" + DO + "$");

    /** t = the words in small Latin letters, without "please"; null when they are not about what is on now. */
    static VoiceCommand command(String t) {
        if (MUTE.matcher(t).matches()) return VoiceCommand.tap(t.startsWith("un") ? "unmute" : "mute"); // see sound()
        if (SMALLER.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.BACK, ""); // a player goes small, or away
        if (CLOSE_SONG.matcher(t).matches() || PAUSE.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MEDIA, "pause");
        if (PLAY.matcher(t).matches() && !THAT_ONE.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.MEDIA, "play");
        if (CAPTIONS.matcher(t).matches()) return VoiceCommand.tap("subtitles");
        if (SUBSCRIBE.matcher(t).matches()) return VoiceCommand.tap("subscribe");
        Matcher m = MOVED.matcher(t);
        if (!m.matches() || t.indexOf(' ') < 0) return null; // "aage" alone is no request
        if (m.group("now") == null && m.group("n") == null && NOT_THE_VIDEO.matcher(t).matches()) return null;
        String way = m.group("on") != null ? "forward" : "rewind";
        return VoiceCommand.parse(m.group("n") == null ? way : way + " " + m.group("n") + " " + m.group("unit"));
    }

    /** "Mute this video" presses the app's own mute button. Where it has none, the phone's sound goes off (or on): that command, or null for other words. */
    static VoiceCommand sound(String heard) {
        String t = VoicePatterns.plain(heard);
        return MUTE.matcher(t).matches() ? new VoiceCommand(VoiceCommand.Type.VOLUME, t.startsWith("un") ? "unmute" : "mute") : null;
    }

    /** "Close the video": it stops, and its page goes. No app is called "video". */
    static List<String> closing(String t) { return t != null && CLOSE.matcher(t.trim()).matches() ? Arrays.asList("pause the video", "go back") : null; }
}
