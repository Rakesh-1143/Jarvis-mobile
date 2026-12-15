package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Take a selfie in 3 seconds", "take a photo after 10 seconds", "selfie with timer": the camera opens and, with Jarvis
 * control on, the shutter is pressed after that many seconds so you can get in the picture. Without control the camera
 * opens with the timer asked for (camera apps that honour it start it themselves).
 */
final class TimedPhoto {
    private TimedPhoto() { }

    private static final String NUM = "(\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|fifteen|twenty|thirty)";
    private static final Pattern ASK = Pattern.compile("^(?:please\\s+)?(?:take|click|capture|snap|shoot)\\s+(?:a\\s+|my\\s+|the\\s+|one\\s+)?(photo|picture|pic|selfie|snap|group photo)\\s+(?:in|after)\\s+" + NUM + "\\s*(?:seconds?|secs?)$"
            + "|^(?:take\\s+(?:a\\s+)?)?(photo|picture|selfie)\\s+with\\s+(?:a\\s+)?(?:" + NUM + "\\s*(?:seconds?|secs?)\\s+)?timer$"
            + "|^(?:" + NUM + "\\s*(?:seconds?|secs?)\\s+(?:mein|me|lo)\\s+)(photo|selfie|pic)\\s+(?:lo|le lo|kheencho|khicho|teeyi|tiyyi)$"
            + "|^(photo|selfie|pic)\\s+(?:lo|le lo|kheencho|khicho|teeyi|tiyyi)\\s+(?:in|after)\\s+" + NUM + "\\s*(?:seconds?|secs?)$");
    private static final String[] WORDS = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};

    /** "open the front camera", "switch to the selfie camera": the camera opens facing you and nothing is pressed. */
    private static final Pattern FRONT = Pattern.compile("^(?:open|switch to|turn on|start|use|flip to|change to)\\s+(?:the\\s+)?(?:front|selfie)\\s+(?:camera|cam)$|^(?:flip|switch|turn) (?:the )?camera(?: around)?$|^selfie (?:camera|mode)$");

    /** {"INFO", "moto14:timedphoto", "selfie|3" or "photo|10"; "selfie|0" only opens the front camera}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t != null && t.length() < 40 && FRONT.matcher(t).matches()) return new String[]{"INFO", "moto14:timedphoto", "selfie|0"};
        if (t == null || t.length() > 60 || !(t.contains("second") || t.contains("sec") || t.contains("timer"))) return null;
        Matcher m = ASK.matcher(t);
        if (!m.matches()) return null;
        String kind = first(m, 1, 3, 6, 7), n = first(m, 2, 4, 5, 8);
        int secs = n == null ? 3 : number(n);
        if (secs < 1 || secs > 30) return null;
        return new String[]{"INFO", "moto14:timedphoto", (kind.equals("selfie") ? "selfie" : "photo") + "|" + secs};
    }

    private static String first(Matcher m, int... groups) { for (int g : groups) if (m.group(g) != null) return m.group(g); return null; }

    static int number(String n) {
        if (Character.isDigit(n.charAt(0))) return Integer.parseInt(n);
        for (int i = 0; i < WORDS.length; i++) if (WORDS[i].equals(n)) return i + 1;
        return n.equals("fifteen") ? 15 : n.equals("twenty") ? 20 : n.equals("thirty") ? 30 : -1;
    }

    /** Runs "moto14:timedphoto" on the main thread. */
    static void run(WakeWordService s, String heard, String what, Runnable done) {
        String[] p = what.split("\\|");
        final boolean selfie = p[0].equals("selfie");
        final int secs = Integer.parseInt(p[1]);
        if (secs == 0) { // just open the camera facing you
            s.remember(heard, "front camera");
            s.say("Opening the front camera, Boss.", () -> { AppOpener.open(s, PhoneActions.camera(true)); done.run(); });
            return;
        }
        final boolean press = WhatsAppSender.running();
        s.remember(heard, (selfie ? "selfie" : "photo") + " in " + secs + " s");
        android.content.Intent cam = PhoneActions.camera(selfie).putExtra("android.intent.extra.TIMER_DURATION_SECONDS", secs);
        s.say(words(secs, press), () -> {
            AppOpener.open(s, cam);
            if (press) s.main.postDelayed(() -> {
                String t = WhatsAppSender.tap("shutter");
                if (t == null) t = WhatsAppSender.tap("take photo");
                if (t == null) t = WhatsAppSender.tap("capture");
                s.remember(heard, t == null ? "timed photo: shutter not found" : "timed photo taken");
            }, 3500L + secs * 1000L);
            done.run();
        });
    }

    /** Plain Java (unit-tested). */
    static String words(int secs, boolean press) {
        return press ? "Get ready, Boss. Taking it " + secs + " second" + (secs == 1 ? "" : "s") + " after the camera opens."
                : "Opening the camera with a " + secs + " second timer, Boss. Tap the shutter if it doesn't start by itself.";
    }
}
