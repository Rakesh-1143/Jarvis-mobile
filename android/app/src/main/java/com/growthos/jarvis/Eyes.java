package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Jarvis's eyes: "open your eyes", "look at this", "what am I holding". The owner points the camera at something and talks
 * with Jarvis about it. In real-time talk ({@link LiveTalk}) a picture goes along about once a second while they speak;
 * without it (another AI than Gemini, a used-up limit) each question is answered with one picture. The camera is on only
 * while its screen ({@link EyesActivity}) is in front. No picture is saved.
 */
final class Eyes {
    private Eyes() { }

    /** A picture older than this isn't what the owner shows now. */
    private static final long FRESH_MS = 3000;
    static final String PERMISSION = android.Manifest.permission.CAMERA;

    private static final String MODE = "(?:vision mode|camera vision|live (?:eyes?|vision|camera))", EYES = "(?:(?:your|the|jarvis|jarvis's) )*(?:eyes?|" + MODE + ")";
    private static final String CAMERA = "(?:(?:the|your|my|live|phone|phone's) )*camera";
    private static final String THING = "(?:this(?: thing| object)?|that|it|these|here|what i(?:'m| am) (?:showing|holding|pointing at)(?: you)?)";
    /** Words that can only mean the eyes or the camera. "Open the camera" is the phone's own camera app, as ever. */
    private static final Pattern OPEN_NAMED = Pattern.compile("^(?:open|use|turn on|start|switch on) " + EYES + "$|^" + MODE + "$"
            + "|^(?:look|see|watch|check|tell me)(?: at)? " + THING + " (?:with|through|in|using) " + CAMERA + "(?: and .+)?$|^use " + CAMERA + " (?:to|and) (?:look|see|check|tell me)(?: .+)?$"
            + "|^(?:look|see) (?:with|through|using|from) " + CAMERA + "$|^" + CAMERA + " (?:and look|and talk|vision|talk)$"
            + "|^(?:apni )?(?:aankh|aankhe|aankhen|ankhe|ankhen) (?:kholo|khol|khol do)$|^" + CAMERA + " (?:se|mein|me) (?:dekho|dekh|dekh ke batao)$"
            + "|^(?:nee |mee )?(?:kallu|kandlu) (?:teruvu|theruvu|terichi choodu|therichi choodu)$|^" + CAMERA + " (?:lo|tho|nunchi) (?:choodu|chudu|chusi cheppu|choosi cheppu)$");
    /** Words people also say to each other: they count when they are meant for Jarvis. */
    private static final Pattern OPEN_SHOWN = Pattern.compile("^look at (?:this|these)(?: thing| object)?(?: and (?:tell|say|explain) .+)?$|^look at what i(?:'m| am) (?:showing|holding|pointing at)(?: you)?$"
            + "|^(?:what(?:'s| is| are)?|can you see what(?:'s| is)?|tell me what(?:'s| is)?) (?:(?:i am|i'm|am i|this|it|that) )?(?:holding|showing you|pointing at|in my hands?|in front of (?:me|you|the camera))(?: now)?$"
            + "|^(?:i want to|i will|i'll|i wanna|let me|can i|may i) show (?:you|jarvis) something$|^(?:identify|recogni[sz]e) (?:this(?: thing| object)?|what i(?:'m| am) (?:holding|showing you))$"
            + "|^(?:ye|yeh|isko|ise|isse|idhar) (?:dekho|dekh|dekhna|dekho to|dekh ke batao)$|^(?:mere )?(?:haath|hath) (?:mein|me) kya hai$|^(?:mere )?saa?mne kya hai$"
            + "|^(?:idi|deenni|ikkada) (?:choodu|chudu|chusi cheppu|choosi cheppu)$|^(?:naa? )?(?:chethilo|chetilo) (?:emundi|em undi|unnadi enti|enti)$|^(?:naa? )?(?:mundu|edurugaa?) (?:emundi|em undi)$");
    private static final Pattern CLOSE_NAMED = Pattern.compile("^(?:close|shut|turn off|switch off|stop) " + EYES + "$|^(?:apni )?(?:aankh|aankhe|aankhen|ankhe|ankhen) (?:band karo|band kar do|bandh karo)$|^(?:nee |mee )?(?:kallu|kandlu) (?:moosuko|musuko|moosei|musei)$");
    /** Only while they are open: "close the camera" is the camera app at any other time. */
    private static final Pattern CLOSE_OPEN = Pattern.compile("^(?:stop|don't) look(?:ing)?(?: at (?:it|this|that|me))?(?: now)?$|^(?:close|turn off|stop|switch off) (?:it|this|" + CAMERA + ")$|^" + CAMERA + " (?:band karo|band kar do|off karo|aapu|aapey|off cheyyi|close cheyyi)$");

    /** For the other side of the live talk, which knows what the owner asked. */
    private static final String SEES = "The camera is open now, and what it sees comes with their next words. Then answer what they asked.";

    private static volatile boolean open;
    private static volatile byte[] picture;
    private static volatile long pictureAt;

    /**
     * TRUE to open them, FALSE to close them, null for other words. open = they are open now. meant = the words are for
     * Jarvis, not maybe the TV or other people. Plain Java, unit-tested.
     */
    static Boolean command(String heard, boolean open, boolean meant) {
        String t = heard == null || heard.length() > 120 ? "" : heard.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("[.!?,\u0964]+", " ").replaceAll("\\s+", " ").trim()
                .replaceAll("^(?:(?:please|jarvis|okay|ok|now|hey|and) )+", "").replaceAll("^(?:can|could|will|would) you (?:please )?(?=(?:open|look|see|close|stop|use|turn|identify|recogni[sz]e)\\b)", "").replaceAll("(?: (?:please|jarvis|boss|yaar|na))+$", "");
        if (CLOSE_NAMED.matcher(t).matches() || open && CLOSE_OPEN.matcher(t).matches()) return Boolean.FALSE;
        return OPEN_NAMED.matcher(t).matches() || meant && OPEN_SHOWN.matcher(t).matches() ? Boolean.TRUE : null;
    }

    /** The camera's screen is in front. */
    static boolean open() { return open; }

    /** Main thread. */
    static void opened(boolean now) {
        open = now;
        picture = null;
    }

    /** What the camera sees now. Any thread. */
    static void saw(byte[] jpeg) {
        pictureAt = SystemClock.elapsedRealtime();
        picture = open ? jpeg : null;
    }

    /** The newest picture, or null while the eyes are closed. Any thread. */
    static byte[] look() { return open && SystemClock.elapsedRealtime() - pictureAt < FRESH_MS ? picture : null; }

    /** A question while they are open and there is no real-time talk: it is about what the camera sees ("what is this", "read this for me"). */
    static boolean asked(VoiceCommand c, String text) {
        return open && !LiveTalk.running() && (c.type == VoiceCommand.Type.SCREEN_LOOK || c.type == VoiceCommand.Type.READ_SCREEN || LiveMode.asksScreen(true, c.type == VoiceCommand.Type.UNKNOWN, text));
    }

    /** Only a Gemini key is missing: no AI yet, or one that can't see. */
    static boolean needsKey(Context c) { return LiveEars.key(c).isEmpty() && (!GeminiClient.hasKey(c) || !AiRoute.seesImages(c)); }

    /** Why they can't work now, for people, or null. */
    static String problem(Context c) {
        if (!GeminiClient.hasKey(c) && LiveEars.key(c).isEmpty()) return "To see, I need an AI key. A Gemini key is free: add it in Jarvis setup under AI service and key.";
        if (!LiveTalk.usable(c) && !AiRoute.seesImages(c)) return "The AI you use can't see pictures. A Gemini key is free and can: add it in Jarvis setup under AI service and key.";
        return GeminiClient.online(c) ? null : "To see, I need the internet.";
    }

    /** Main thread. True when the words were about the eyes. */
    static boolean handle(WakeWordService s, String text) {
        Boolean want = command(text, open, LiveMode.isOn() || !s.sessionListen && (!s.softWake || s.softWakeHadName));
        if (want == null) return false;
        if (!want) {
            boolean was = open;
            s.remember(text, was ? "eyes closed" : "eyes were closed already");
            EyesActivity.close();
            s.say(was ? "Okay Boss, my eyes are closed." : "My eyes are closed, Boss.", s::endInteraction);
            return true;
        }
        if (open) EyesActivity.again();
        if (open && LiveTalk.running()) { LiveTalk.tell(SEES); s.say("I'm looking, Boss.", s::endInteraction); return true; }
        if (open) { answer(s, text); return true; }
        String no = s.phoneLocked() ? "Please unlock your phone first." : problem(s);
        s.remember(text, no == null ? "eyes open" : "eyes: not now, " + no);
        if (no != null) { s.say("Boss, " + Character.toLowerCase(no.charAt(0)) + no.substring(1), s::endInteraction); return true; }
        LiveTalk.tell(SEES);
        QuickAct.open(s, "Show me, Boss.", new Intent(s, EyesActivity.class));
        return true;
    }

    /** Without real-time talk: one question about what the camera sees now, answered by the AI in use. */
    static void answer(WakeWordService s, String question) {
        byte[] jpeg = look();
        if (jpeg == null) { s.say("I can't see anything yet, Boss. Please ask again.", () -> s.followUp(s.launcherApps())); return; }
        s.remember(question, "looked through the camera");
        s.updateNotification("Looking…", false);
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + 30_000);
        VoiceBus.state("Thinking");
        s.ensureMic();
        final int turn = s.turn;
        NetAnswer.ask(s, "jarvis-eyes", NetAnswer.AI_LIMIT_MS, () -> {
            String said = GeminiClient.see(s, question, jpeg);
            return said == null ? GeminiClient.problemText() : said;
        }, said -> { if (turn == s.turn) s.say(said == null ? GeminiClient.problemText(GeminiClient.Problem.TIMEOUT, AiProvider.currentProvider(s)) : said, () -> s.followUp(s.launcherApps())); });
    }
}
