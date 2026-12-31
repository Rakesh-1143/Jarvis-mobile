package com.growthos.jarvis;

import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.SystemClock;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * To the exact second in the video or song that is on now, whatever the app: "skip 30 seconds", "2 minute aage karo", "go to
 * 5 minutes", "jump to the middle", "how much of this video is left", "play it at double speed". Jarvis asks the player itself,
 * through the phone's media controls (needs notification access). Before, "skip 30 seconds" was the player's own small step
 * whatever the number was, and the others were unknown. The words are plain Java (SeekTest).
 */
final class Seek {
    private Seek() { }

    private static final String THING = "(?:videos?|songs?|movie|film|cinema|music|audio|podcast|episode|clip|track|gaan[ae]|gan[ae]|paa?ta)";
    private static final String NOW = "(?:(?:the|this|that|my|is|ye|yeh|ee|aa)\\s+)*(?:youtube\\s+)?" + THING, KO = "(?:\\s+(?:ko|ni|nu|ki|ku|lo|mein|me|ka))?", IT = "(?:" + NOW + "|it|this|that)";
    private static final String UNIT = "(?:s|secs?|seconds?|sekan[a-z]*|m|mins?|minutes?|minat[a-z]*|nimish[a-z]*|hours?|hrs?|ghant[a-z]*|gant[a-z]*)";
    /** "30 seconds", "1 minute 20 seconds", "half a minute", "rendu nimishalu": {@link #secs} says whether it is a time at all. */
    private static final String SPAN = "((?:(?!(?:to|from|at|the|by|for|ahead|forward|back|next|last)\\b)[a-z]+\\s+|\\d+(?:\\.\\d)?\\s*){1,3}?" + UNIT + "(?:\\s+(?:and\\s+|aur\\s+)?\\d{1,2}\\s*" + UNIT + ")?)";
    private static final String CLOCK = "(\\d{1,2}:\\d{2}(?::\\d{2})?)", SPOT = "(?:" + CLOCK + "|" + SPAN + ")";
    private static final String ON = "(?:aage+y?|aagay|mundh?u\\s?k[ui]|forward|ahead)", BACK = "(?:peeche+|piche+|pichhe|venakk?i|venakk?u|venukaki|venakaki|back(?:wards?)?|rewind)";
    private static final String DO = "(?:\\s+(?:karo|kar\\s*do|karna|kariye|badhao|badha\\s*do|badhana|le\\s+jao|le\\s+chalo|jao|jarupu|jaruputhava|jarapandi|vellu|vellandi|pampu|t[ie]+sukellu|ch[ei]y*[iu]?|chey+andi|ches[ei]y*[iu]?))?";
    private static final String MORE = "(?:(?:thoda(?:\\s+sa)?|aur|inka|konchem|please)\\s+)?";

    private static final Pattern FORWARD = Pattern.compile("^(?:skip|(?:fast\\s+)?forward|jump|(?:go|move|skip|jump|take\\s+it|run)(?:\\s+" + IT + ")?\\s+(?:forward|ahead))(?:\\s+" + IT + ")?(?:\\s+(?:by|for|the\\s+next|another))?\\s+" + SPAN + "(?:\\s+(?:forward|ahead|more|further))?(?:\\s+(?:in|of|on)\\s+" + NOW + ")?$"
            + "|^" + SPAN + "\\s+(?:forward|ahead|skip)(?:\\s+(?:in|on)\\s+" + NOW + ")?" + DO + "$|^(?:" + NOW + KO + "\\s+)?" + MORE + SPAN + "\\s+" + ON + DO + "$|^(?:" + NOW + KO + "\\s+)?" + MORE + ON + DO + "\\s+" + SPAN + "$|^skip\\s+(?:karo|chey+i?)\\s+" + SPAN + "$");
    private static final Pattern REWIND = Pattern.compile("^(?:rewind|(?:go|move|skip|jump|take\\s+it|run)(?:\\s+" + IT + ")?\\s+back(?:wards?)?|back)(?:\\s+" + IT + ")?(?:\\s+(?:by|for|the\\s+last|another))?\\s+" + SPAN + "(?:\\s+(?:back|more|again))?(?:\\s+(?:in|of|on)\\s+" + NOW + ")?$"
            + "|^" + SPAN + "\\s+(?:back(?:wards?)?|rewind)(?:\\s+(?:in|on)\\s+" + NOW + ")?" + DO + "$|^(?:" + NOW + KO + "\\s+)?" + MORE + SPAN + "\\s+" + BACK + DO + "$|^(?:" + NOW + KO + "\\s+)?" + MORE + BACK + DO + "\\s+" + SPAN + "$");
    private static final String PLAY = "(?:chalao|chala\\s*do|play\\s+(?:karo|kar\\s*do|ch[ei]y*[iu]?|chey+andi)|start\\s+(?:karo|kar\\s*do|ch[ei]y*[iu]?|chey+andi)|shuru\\s+karo|bajao|laga\\s*do|lagao|pettu|pettandi|vellu|t[ie]+sukellu|jarupu|le\\s+jao|le\\s+chalo|jao|karo|kar\\s*do)";
    private static final Pattern TO = Pattern.compile("^(?:go|skip|jump|move|seek|(?:fast\\s+)?forward|rewind|take\\s+(?:me|" + IT + ")|(?:start|play|resume|continue)(?:\\s+" + IT + ")?)(?:\\s+" + IT + ")?(?:\\s+(?:forward|ahead|back))?\\s+(?:to|from|at)(?:\\s+the)?\\s+" + SPOT + "(?:\\s+(?:mark|point|position|onwards?))?(?:\\s+(?:in|of|on|into)\\s+" + NOW + ")?$"
            + "|^(?:" + NOW + KO + "\\s+)?" + SPOT + "\\s+(?:se|nunchi|nundi|daggara|daggariki|deggara)\\s+" + PLAY + "$|^" + NOW + KO + "\\s+" + SPOT + "(?:\\s+(?:pe|par|ko|ki|ku|mark\\s+pe)|(?<=k[iu]))\\s+" + PLAY + "$");
    private static final Pattern PLACE = Pattern.compile("^(?:go|skip|jump|move)(?:\\s+" + IT + ")?\\s+(?:to|until)\\s+(?:the\\s+)?(?:(middle|half|centre|center|half\\s*way(?:\\s+point)?)|end|last\\s+part)(?<of>\\s+(?:of|in)\\s+" + NOW + ")?$");

    private static final String LEFT = "(?:bach[aei]|baa?ki|reh\\s+gay[ai]|left)";
    private static final Pattern LENGTH = Pattern.compile("^(?:how\\s+(?:long|lengthy)\\s+is|what(?:'s|s|\\s+is)\\s+the\\s+(?:length|duration|run\\s*time)\\s+of|how\\s+many\\s+minutes\\s+is)\\s+" + NOW + "$|^" + NOW + "\\s+(?:length|duration|run\\s*time)(?:\\s+(?:kya|kitn[ai]|entha|enti)(?:\\s+hai)?)?$"
            + "|^" + NOW + "\\s+kitn[aei]\\s+(?:la[mn]b[ai]|bad[ai]|long|(?:der|time|minutes?|ghant[ea])\\s+k[ai])(?:\\s+(?:hai|h))?$|^" + NOW + "\\s+(?:entha|enni)\\s+(?:s[ei]+pu|time|length|long|pedda|pedhadi|podavu|nimishalu|minutes|gantalu|duration)(?:\\s+(?:untundi|undi|undhi|unnadi|unnayi))?$");
    private static final Pattern REST = Pattern.compile("^how\\s+(?:much|long|many\\s+minutes)(?:\\s+(?:time|more|longer))*(?:\\s+(?:is|are))?(?:\\s+(?:left|remaining|more))?(?:\\s+(?:in|of|on|for))?\\s+" + NOW + "(?:\\s+(?:is\\s+)?(?:left|remaining|have\\s+left|to\\s+go))?$"
            + "|^(?:when\\s+(?:does|will|is)|what\\s+time\\s+(?:does|will))\\s+" + NOW + "\\s+(?:end|finish|get\\s+over|be\\s+over|over|be\\s+done)$"
            + "|^" + NOW + KO + "\\s+(?:aur\\s+|abhi\\s+)?(?:kitn[aei]\\s+(?:(?:time|der|minutes?|samay)\\s+)?" + LEFT + "|kab\\s+(?:khatam|khatm|over)\\s+hog[ai])(?:\\s+hai|\\s+hain)?$|^(?:aur\\s+|abhi\\s+)?kitn[aei]\\s+(?:(?:time|der|minutes?|samay)\\s+)?" + LEFT + "(?:\\s+hai|\\s+hain)?\\s+" + NOW + KO + "$"
            + "|^" + NOW + KO + "\\s+(?:(?:inka|inkaa|enka)\\s+(?:entha|enni)(?:\\s+(?:s[ei]+pu|time|nimishalu|minutes))?|eppudu\\s+(?:aipo[a-z]*|ayipo[a-z]*|mugust[a-z]*))(?:\\s+(?:undi|undhi|unnadi|unnayi|migilindi|migili\\s+undi|baa?ki\\s+undi|left\\s+undi))?$"
            + "|^(?:inka|inkaa|enka)\\s+(?:entha|enni)(?:\\s+(?:s[ei]+pu|time|nimishalu|minutes))?\\s+(?:undi|undhi|unnayi|migilindi)\\s+" + NOW + KO + "$");
    private static final Pattern MISSING = Pattern.compile(".*\\b(?:left|remaining|more|longer|to go|when|what time|bach[aei]|baa?ki|gay[ai]|kab|inkaa?|enka|eppudu)\\b.*");

    private static final String TIMES = "(?<x>\\d(?:\\.\\d{1,2})?|\\d\\s+point\\s+\\d{1,2}|double|twice|normal|regular|half|triple)", SPEED = "(?:(?:the|" + NOW + ")\\s+)?(?:ki\\s+|ka\\s+)?(?:playback\\s+|video\\s+)?speed(?:\\s+(?:ko|ni|nu))?";
    private static final Pattern AT = Pattern.compile("^(?:(?:play|watch|run|put|set|change|make)(?:\\s+" + IT + ")?(?:\\s+(?:at|on|to|in|with))?(?:\\s+a)?\\s+)?" + TIMES + "\\s*(?:x|times|ex)?(?:\\s+(?:the\\s+)?speed)?(?:\\s+(?:mein|me|pe|par|lo))?(?:\\s+(?:chalao|play|pettu|set))?" + DO + "$"
            + "|^(?:(?:set|change|make|put)\\s+)?" + SPEED + "\\s+(?:(?:to|at|as|is)\\s+)?" + TIMES.replace("<x>", "<y>") + "\\s*(?:x|times|ex)?(?:\\s+(?:mein|me|pe|par|lo))?(?:\\s+(?:chalao|pettu|set))?" + DO + "$");
    private static final Pattern FASTER = Pattern.compile("^(?:speed\\s+up|play\\s+(?:faster|quicker)|(?:play|make|run)\\s+" + IT + "\\s+(?:faster|quicker)|increase\\s+" + SPEED + "(?:\\s+of)?)(?:\\s+" + IT + ")?$|^" + SPEED + "\\s+(?:badhao|badha\\s*do|increase" + DO + "|penchu|pencheyi|pencheyyi|penchandi|ekkuva\\s+ch[ei]y*[iu]?)(?:\\s+" + NOW + "\\s*(?:ki|ka)?)?$");
    private static final Pattern SLOWER = Pattern.compile("^(?:slow\\s+down|play\\s+slower|(?:play|make|run)\\s+" + IT + "\\s+slower|(?:decrease|reduce|lower)\\s+" + SPEED + "(?:\\s+of)?)(?:\\s+" + IT + ")?$|^" + SPEED + "\\s+(?:kam\\s+karo|kam\\s+kar\\s*do|slow" + DO + "|th?aggin?chu|th?aggin?chandi|th?akkuva\\s+ch[ei]y*[iu]?)(?:\\s+" + NOW + "\\s*(?:ki|ka)?)?$");
    private static final Pattern SLOW_MOTION = Pattern.compile("^(?:play|watch|show|put)(?:\\s+" + IT + ")?(?:\\s+in)?\\s+slow\\s*mo(?:tion)?$|^" + NOW + KO + "\\s+slow\\s*mo(?:tion)?(?:\\s+(?:mein|me|lo))?(?:\\s+(?:chalao|dikhao|pettu|chupinchu))?" + DO + "$");
    private static final Pattern SPOKEN_CLOCK = Pattern.compile("^(.*\\b(?:to|from|at)\\s+(?:the\\s+)?\\d{1,2})\\s+(\\d{2}(?:\\s+mark)?(?:\\s+(?:in|of|on)\\s+" + NOW + "|(?<=mark)))$");
    /** Only these can be one of the sentences: the patterns are tried for nothing else. */
    private static final Pattern MAYBE = Pattern.compile(".*(?:\\b" + UNIT + "\\b|\\d\\s*(?:" + UNIT + "|x)\\b|\\d[: ]\\d\\d|speed|slow|\\b(?:middle|half|cent(?:re|er)|end|last part|long|lengthy|length|duration|faster|quicker)\\b|\\b(?:time|der|sepu|seepu|la[mn]b[ai]|kitn[aei]|entha|enni|kab|eppudu|how much|when)\\b.*\\b" + THING + "\\b|\\b" + THING + "\\b.*\\b(?:time|der|sepu|seepu|la[mn]b[ai]|kitn[aei]|entha|enni|kab|eppudu)\\b).*");

    /**
     * MEDIA "seek:+30" (seconds from here), "seek:-30", "seek:=300" (from the start), "seek:%50" (of all), "length", "left",
     * "speed:1.5", "speed:+", "speed:-"; null for other words. t = small Latin letters, without "please".
     */
    static VoiceCommand parse(String t) {
        if (t == null || t.length() > 80 || !MAYBE.matcher(t).matches()) return null;
        Matcher m = SPOKEN_CLOCK.matcher(t); // "go to 5 30 in the video"
        if (m.matches()) t = m.group(1) + ":" + m.group(2);
        if ((m = FORWARD.matcher(t)).matches()) return by("+", first(m));
        if ((m = REWIND.matcher(t)).matches()) return by("-", first(m));
        if ((m = TO.matcher(t)).matches()) return by("=", first(m));
        if ((m = PLACE.matcher(t)).matches() && (m.group("of") != null || t.startsWith("skip"))) return of("seek:%" + (m.group(1) != null ? 50 : 97));
        if (LENGTH.matcher(t).matches()) return of("length");
        if (MISSING.matcher(t).matches() && REST.matcher(t).matches()) return of("left");
        if (SLOW_MOTION.matcher(t).matches()) return of("speed:0.5");
        if (FASTER.matcher(t).matches()) return t.equals("speed up") ? null : of("speed:+"); // "speed up" alone may be Jarvis's own voice
        if (SLOWER.matcher(t).matches()) return t.equals("slow down") ? null : of("speed:-");
        if (!(m = AT.matcher(t)).matches() || !t.matches(".*(?:speed|\\dx\\b|\\d x\\b).*")) return null;
        String x = m.group("x") != null ? m.group("x") : m.group("y");
        float to = x.matches("double|twice") ? 2f : x.equals("triple") ? 3f : x.equals("half") ? 0.5f : x.matches("normal|regular") ? 1f : Float.parseFloat(x.replaceFirst("\\s+point\\s+", "."));
        return to < 0.25f || to > 4f ? null : of("speed:" + times(to));
    }

    private static VoiceCommand of(String target) { return new VoiceCommand(VoiceCommand.Type.MEDIA, target); }

    private static VoiceCommand by(String how, String amount) {
        int n = secs(amount);
        return n < 0 || n == 0 && !how.equals("=") || n > 5 * 3600 ? null : of("seek:" + how + n);
    }

    private static final Pattern PART = Pattern.compile("(\\d{1,3})\\s*([a-z]+)(?:\\s+(?:and|aur))?\\s*");

    /** "5:30", "1 minute 20 seconds", "half a minute" in seconds, -1 when it is no time. */
    static int secs(String a) {
        if (a == null) return -1;
        if (a.indexOf(':') > 0) {
            int all = 0;
            for (String p : a.split(":")) all = all * 60 + Integer.parseInt(p);
            return all;
        }
        int all = 0, end = 0;
        for (Matcher m = PART.matcher(a); m.find() && m.start() == end; end = m.end()) {
            String u = m.group(2);
            all += Integer.parseInt(m.group(1)) * (u.startsWith("s") ? 1 : u.startsWith("m") || u.startsWith("n") ? 60 : 3600);
        }
        return end == a.length() ? all : AskUnclear.length(a.replaceFirst("^(?:oka|okka|ek)\\s+(?=nimisham|minute|ghanta|ganta|sec)", "1 ").replaceFirst("^(?:ara|aadha|aadhe)\\s+(?:nimisham|minute)$", "half a minute").replaceFirst("^1 nimisham$", "1 minute"));
    }

    /** "2", "1.5". */
    private static String times(float x) { return x == Math.round(x) ? String.valueOf(Math.round(x)) : String.valueOf(x); }

    private static String first(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g);
        return null;
    }

    /** Where to go: how = "+30", "-30", "=300", "%50"; at = now and all = the whole length in milliseconds (0 = not known). -1 when that is after the end. */
    static long target(String how, long at, long all) {
        int n = Integer.parseInt(how.substring(1));
        long to = how.charAt(0) == '%' ? all * n / 100 : n * 1000L * (how.charAt(0) == '-' ? -1 : 1) + (how.charAt(0) == '=' ? 0 : at);
        if (all > 0 && to >= all) return how.charAt(0) == '=' ? -1 : Math.max(0, all - 1000); // "skip 1 minute" just before the end: the end
        return Math.max(0, to);
    }

    /** The next of the usual speeds, up or down. */
    static float next(float now, boolean up) {
        float[] usual = {0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
        if (up) { for (float x : usual) if (x > now + 0.01f) return x; return Math.max(now, 2f); }
        for (int i = usual.length - 1; i >= 0; i--) if (usual[i] < now - 0.01f) return usual[i];
        return Math.min(now, 0.25f);
    }

    /** What Jarvis says about the length; left = the rest was asked for, clock = when it ends, or null. Times in milliseconds. */
    static String words(long all, long at, boolean left, String clock) {
        if (all <= 0) return "The player doesn't say how long it is, Boss.";
        String rest = FunVoice.duration(Math.max(0, all - at));
        return left ? rest + " left, Boss." + (clock != null && all - at > 20 * 60_000L ? " It ends at " + clock + "." : "") : "It's " + FunVoice.duration(all) + " long, Boss" + (at > 5000 ? ", and " + rest + " are left." : ".");
    }

    // ---------- on the phone (main thread) ----------

    /** Does it. False when it is another media command, or one the player's own small step must do. */
    static boolean run(WakeWordService s, String heard, VoiceCommand c) {
        String what = c.target;
        if (!what.matches("(?:seek|speed):.+|length|left")) return false;
        MediaController m = MediaKeys.one(s);
        PlaybackState st = m == null ? null : m.getPlaybackState();
        boolean small = what.matches("seek:[+-]\\d+");
        if (st == null || what.startsWith("seek:") && (st.getActions() & PlaybackState.ACTION_SEEK_TO) == 0) {
            if (small) { s.remember(heard, "media " + what + ": the player's own step"); s.main.postDelayed(() -> MediaKeys.send(s, what.charAt(5) == '-' ? "rewind" : "forward"), 300); s.endInteraction(); return true; }
            if (what.startsWith("speed:") && WhatsAppSender.running()) { onScreen(s, heard, what); return true; }
            String no = !JarvisNotifications.isOn(s) ? "Boss, please allow notification access under Basics to get started in Jarvis setup, then I can do that." : st == null ? "Boss, I don't see a video or a song playing." : "Boss, this app doesn't let me move in it.";
            s.remember(heard, "media " + what + ": " + (st == null ? "no player" : "the player can't"));
            s.say(no, s::endInteraction);
            return true;
        }
        long all = length(m);
        if (what.equals("length") || what.equals("left")) {
            long rest = all - at(st);
            s.remember(heard, "media " + what);
            s.say(words(all, at(st), what.equals("left"), MediaKeys.playing(m) ? new java.text.SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new java.util.Date(System.currentTimeMillis() + rest)) : null), s::endInteraction);
            return true;
        }
        if (what.startsWith("speed:")) {
            if (Build.VERSION.SDK_INT < 29 || (st.getActions() & PlaybackState.ACTION_SET_PLAYBACK_SPEED) == 0) { onScreen(s, heard, what); return true; }
            float now = st.getPlaybackSpeed() > 0 ? st.getPlaybackSpeed() : 1f, to = what.matches("speed:[+-]") ? next(now, what.endsWith("+")) : Float.parseFloat(what.substring(6));
            s.remember(heard, "speed " + times(to));
            s.main.postDelayed(() -> control(m, t -> { if (Build.VERSION.SDK_INT >= 29) t.setPlaybackSpeed(to); }), 300);
            s.say(to == 1f ? "Normal speed, Boss." : times(to) + " times the speed, Boss.", s::endInteraction);
            return true;
        }
        if (target(what.substring(5), at(st), all) < 0) { s.remember(heard, "media " + what + ": after the end"); s.say("It's only " + FunVoice.duration(all) + " long, Boss.", s::endInteraction); return true; }
        s.remember(heard, "media " + what);
        s.main.postDelayed(() -> move(m, what.substring(5)), 300); // once Jarvis has given the sound back
        s.endInteraction();
        return true;
    }

    /** The whole length in milliseconds, 0 when the player doesn't say it. */
    private static long length(MediaController m) {
        MediaMetadata about = m.getMetadata();
        return about == null ? 0 : Math.max(0, about.getLong(MediaMetadata.METADATA_KEY_DURATION));
    }

    /** "+30", "-30", "=300", "%50": from where the player is by now. */
    static void move(MediaController m, String how) {
        PlaybackState st = m.getPlaybackState();
        if (st == null) return;
        long to = target(how, at(st), length(m));
        control(m, t -> t.seekTo(Math.max(0, to)));
    }

    private static void control(MediaController m, java.util.function.Consumer<MediaController.TransportControls> what) {
        try { what.accept(m.getTransportControls()); } catch (RuntimeException e) { ErrorLog.ignored("Seek.control", e); } // the player has gone
    }

    /** Where the player is now: it only says where it was when something last changed. */
    private static long at(PlaybackState st) {
        boolean runs = st.getState() == PlaybackState.STATE_PLAYING && st.getLastPositionUpdateTime() > 0;
        return Math.max(0, st.getPosition() + (runs ? (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed()) : 0));
    }

    /** YouTube tells the phone nothing about speed: its own menu on the screen, a job for the AI. */
    private static void onScreen(WakeWordService s, String heard, String what) {
        String to = what.endsWith("+") ? "one step faster" : what.endsWith("-") ? "one step slower" : what.equals("speed:1") ? "to normal" : "to " + what.substring(6) + "x";
        s.commands.execute(heard, new VoiceCommand(VoiceCommand.Type.SCREEN_TASK, "", "set the playback speed of the video on the screen " + to), java.util.Collections.singletonList(heard), null, false);
    }
}
