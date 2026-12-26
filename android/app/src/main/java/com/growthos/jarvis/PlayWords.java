package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Asking for a song or a video in other words than "play believer on YouTube": "open YouTube and play believer", "youtube pe
 * believer chalao", "YouTube lo believer play chey", "search believer on YouTube and play it", "let me watch cricket
 * highlights". Jarvis only showed the results for these, or searched for "believer and play it"; now the first one starts.
 * A plain search ("search believer on YouTube", "YouTube lo believer chupinchu") still shows the results.
 * Plain Java (PlayWordsTest).
 */
final class PlayWords {
    private PlayWords() { }

    private static final String APP = "(youtube(?:\\s+music)?|yt(?:\\s+music)?|spotify|gaana|jio\\s?saavn|saavn|wynk(?:\\s+music)?|amazon\\s+music)(?:\\s+app)?";
    private static final String OPEN = "(?:open|launch|start|go\\s+to)\\s+(?:the\\s+|my\\s+)?", AND = "\\s*(?:and\\s+then|and|then|aur|phir)?\\s+", ON = "\\s+(?:on|in|from)\\s+";
    private static final String PLAY = "(?:play|put\\s+on|start(?:\\s+playing)?|watch|listen\\s+to|hear|run)";
    private static final String SEARCH = "(?:search|look|find)(?:\\s+(?:for|up))?";
    /** "... and play it": the first of what was found. ("And play the second one" is a step of its own, after the results are there.) */
    private static final String AND_PLAY_IT = "\\s+(?:and\\s+then|and|then|aur|phir)\\s+(?:play|start|open|watch)\\s+(?:it|that|this)";
    /** Play, start, put on, let me hear: at the end, as in Hindi and Telugu. */
    private static final String CHALAO = "(?:chala+o|chala\\s*do|chala+i?y+e|chalana|laga+o|laga\\s*do|lagai?y+e|lagana|baja+o|baja\\s*do|bajai?y+e|bajana|suna+o|suna\\s*do|sunai?y+e"
            + "|play\\s+(?:karo|kar\\s*do|karna|kariye|kijiye|kar|ch[ei]y*[iu]?|chey+andi|ches[ei]y*[iu]?|chesi\\s+pettu|cheyava|chestava)|pett?u|pett?andi|pettava|vinipinchu|vinipinchandi|v[ei]y+[iu]|vey|veyandi)";
    private static final String OPENED = "(?:open\\s+(?:karke|kar\\s+ke|karo|kar\\s*do|kar|chesi|ch[ei]y*[iu]?)|khol\\s*(?:karke|kar|ke|do)|kholo|terichi)";

    /** Each names the app and what to play; the group numbers follow. */
    private static final Pattern[] FORMS = {
            Pattern.compile("^" + OPEN + APP + AND + PLAY + "\\s+(?:me\\s+)?(.+)$"),
            Pattern.compile("^" + OPEN + APP + AND + SEARCH + "\\s+(.+?)" + AND_PLAY_IT + "$"),
            Pattern.compile("^" + APP + "\\s+" + OPENED + "\\s*(?:aur|and|phir|usme|usmein|andulo|dantlo)?\\s+(.+?)\\s+" + CHALAO + "$"),
            Pattern.compile("^" + SEARCH + "\\s+(.+?)" + ON + APP + AND_PLAY_IT + "$"),
            Pattern.compile("^(.+?)\\s+" + APP + "\\s+(?:lo|la|pe|par|me|mein)\\s+" + CHALAO + "$"),
            Pattern.compile("^(?:put|start|hear|see(?!\\s+my\\b))\\s+(.+?)" + ON + APP + "$")};
    private static final int WHAT_FIRST = 3;
    /** No app named: YouTube, as for "play believer". */
    private static final Pattern FIND_AND_PLAY = Pattern.compile("^" + SEARCH + "\\s+(.+?)" + AND_PLAY_IT + "$"), ONE_JOB = Pattern.compile("^(?:.*\\s)?" + SEARCH + "\\s+.+" + AND_PLAY_IT + "(?:\\s+(?:please|now|for\\s+me))*$");
    private static final Pattern WATCH = Pattern.compile("^(?:let\\s+me|let'?s|let\\s+us|let\\s+s|wanna|i\\s+wanna)\\s+(?:watch|listen\\s+to|hear)\\s+(?:some\\s+)?(.+)$");
    /** "Gaana mat chalao": don't play. */
    private static final Pattern DONT = Pattern.compile("^(?:.*\\s)?mat\\s+" + CHALAO + "$"), DONT_PLAY = Pattern.compile("^(?:(?:koi|abhi|ab|ye|yeh)\\s+)*(?:gaana|gaane|gana|gane|music|songs?|videos?)\\s+(?:abhi\\s+)?mat\\s+" + CHALAO + "$");
    /** Points at something on the screen, or names nothing to look for. */
    private static final Pattern NOTHING = Pattern.compile("(?:the\\s+|a\\s+|an\\s+|some\\s+|any\\s+)*(?:(?:first|second|third|fourth|fifth|last|next|previous|top|other|same|it|that|this|them|one|\\d+(?:st|nd|rd|th))\\b.*|videos?|song"
            + "|(?:youtube\\s+)?(?:shorts?|reels?)(?:\\s+videos?)?|subtitles?|captions?|full\\s*screen|dark\\s+(?:mode|theme)|auto\\s*play|notifications?|live)");
    /** "Play the next song on Spotify": the next one, not a search for "the next song". */
    private static final Pattern NEXT_ONE = Pattern.compile("^(?:play|start)\\s+(?:the\\s+|my\\s+)?(next|previous|last)\\s+(?:video|song|one|track)" + ON + APP + "$");

    private static final Pattern POLITE = Pattern.compile("^(?:(?:hey|hi|ok|okay)\\s+)?(?:(?:jarvis|kalki)\\s+)?(?:(?:please|can\\s+you|could\\s+you|will\\s+you|would\\s+you|just|kindly|boss|i\\s+want\\s+(?:you\\s+)?to|i\\s+would\\s+like\\s+to|i\\s+d\\s+like\\s+to|i\\s+need\\s+to)\\s+)*");
    private static final Pattern POLITE_END = Pattern.compile("(?:\\s+(?:please|now|for\\s+me|na|yaar|bhai|boss|jarvis|kalki|ra|andi))+$");
    private static final Pattern PLAY_FIRST = Pattern.compile("^(?:play|put\\s+on|listen\\s+to|start\\s+playing|watch|hear)\\b.*");
    private static final Pattern PLAY_LAST = Pattern.compile("^.+\\s" + CHALAO + "(?:\\s+(?:on\\s+|in\\s+)?(?:youtube|yt|spotify)(?:\\s+(?:pe|par|lo|me|mein))?)?$|^.*\\b(?:song|songs|paata|paatalu|patalu|video)\\s+chupinchu$");

    /** The search whose first result is to be played, or null: "open youtube and play believer". t = the words in small Latin letters, without "please". */
    static VoiceCommand command(String t) {
        if (t == null || t.length() > 120) return null;
        String w = t.replace("you tube", "youtube");
        if (DONT.matcher(w).matches()) return DONT_PLAY.matcher(w).matches() ? new VoiceCommand(VoiceCommand.Type.MEDIA, "pause") : null;
        VoiceCommand on = VideoWords.command(w);
        if (on != null) return on;
        Matcher next = NEXT_ONE.matcher(w);
        if (next.matches()) return new VoiceCommand(VoiceCommand.Type.MEDIA, next.group(1).equals("next") ? "next" : "previous");
        for (int i = 0; i < FORMS.length; i++) {
            Matcher m = FORMS[i].matcher(w);
            if (m.matches()) return play(m.group(i < WHAT_FIRST ? 1 : 2), m.group(i < WHAT_FIRST ? 2 : 1));
        }
        Matcher m = FIND_AND_PLAY.matcher(w);
        if (m.matches()) return play("youtube", m.group(1));
        m = WATCH.matcher(w);
        if (!m.matches()) return null;
        String what = m.group(1);
        if (SearchPlace.isApp(what, "in")) return new VoiceCommand(VoiceCommand.Type.OPEN_APP, what); // "let me watch Netflix"
        return what.matches("(?:songs?|music|gaan[ae])") ? new VoiceCommand(VoiceCommand.Type.MEDIA, "play") : play("youtube", what);
    }

    /** "Open YouTube, search believer and play it": one job, not a search and then "play it" (which plays whatever was paused). */
    static boolean oneJob(String t) { return t != null && ONE_JOB.matcher(t.replace(",", " ")).matches(); }

    private static final Pattern PLAYS_RESULT = Pattern.compile("^(?:" + OPEN + APP + AND + SEARCH + "\\s+.+|" + SEARCH + "\\s+.+" + ON + APP + ")\\s+(?:and\\s+then|and|then|aur|phir)\\s+(?:play|start|watch)\\s+(?:the\\s+)?"
            + "(?:first|second|third|fourth|fifth|sixth|1st|2nd|3rd|4th|5th|6th|top)\\s+(?:one|video|song|track|result)$");

    /** "Open YouTube, search lofi and play the second one": two steps the phone does itself (a search, then that result), no job for the screen agent. */
    static boolean playsResult(String heard) {
        if (heard == null) return false;
        String t = POLITE.matcher(VoicePatterns.plain(heard).replace("you tube", "youtube")).replaceFirst("");
        return PLAYS_RESULT.matcher(POLITE_END.matcher(t).replaceFirst("")).matches();
    }

    private static VoiceCommand play(String app, String what) {
        String q = what.trim().replaceFirst("^(?:for|up|me)\\s+", "").replaceFirst("^(?:something|anything)$", "songs").replaceFirst("^some\\s+(?=music$|songs$)", "");
        return q.isEmpty() || NOTHING.matcher(q).matches() ? null : VoiceCommand.search(app.replaceFirst("^yt\\b", "youtube"), q);
    }

    /** True when the words of a search ask to play what is found, not only to show it. */
    static boolean wanted(String heard) {
        if (heard == null) return false;
        String t = HindiScript.has(heard) ? HindiScript.latin(heard) : TeluguScript.has(heard) ? TeluguScript.latin(heard) : heard;
        t = POLITE_END.matcher(POLITE.matcher(VoicePatterns.plain(t)).replaceFirst("")).replaceFirst("");
        return !DONT.matcher(t).matches() && (PLAY_FIRST.matcher(t).matches() || PLAY_LAST.matcher(t).matches() || command(t) != null);
    }
}
