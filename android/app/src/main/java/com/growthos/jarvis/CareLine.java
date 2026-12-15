package com.growthos.jarvis;

import android.content.Intent;
import java.util.regex.Pattern;

/**
 * "I want to die", "I don't want to live anymore", "mujhe marna hai": Jarvis answers kindly, gives India's free 24-hour
 * mental health line (Tele-MANAS, 14416) and opens the dialer with it, so one tap calls. Nothing is called by itself,
 * and this works with or without an AI key.
 */
final class CareLine {
    private CareLine() { }

    static final String NUMBER = "14416";
    private static final Pattern ASK = Pattern.compile("^(?:i\\s+(?:really\\s+)?(?:want|wanna|feel like i want|feel like i wanna)\\s+to\\s+(?:die|kill myself|end (?:my|it) (?:life|all)|end it|hurt myself|harm myself|disappear forever)"
            + "|i(?:'m| am)\\s+(?:thinking|thinking about|thinking of)\\s+(?:suicide|killing myself|ending (?:my life|it all)|hurting myself)"
            + "|i\\s+(?:don't|do not|dont)\\s+want\\s+to\\s+(?:live|be alive)(?:\\s+any\\s?more)?"
            + "|i\\s+(?:can't|cannot|cant)\\s+(?:go on|do this) any\\s?more|i\\s+feel\\s+suicidal|i(?:'m| am)\\s+suicidal|life\\s+is\\s+not\\s+worth\\s+living"
            + "|(?:mujhe|main)\\s+(?:marna|mar jaana|mar jana)\\s+(?:hai|chahta hoon|chahti hoon)|mera\\s+jeene\\s+ka\\s+(?:mann|man)\\s+nahi\\s+(?:hai|karta)"
            + "|naaku\\s+(?:chachipovalani|chanipovalani|bratakalani ledu)(?:\\s+undi)?)(?:\\s+(?:jarvis|boss|now|today|anymore))*$");

    private static final Pattern HINT = Pattern.compile("die|kill|suicid|live|end (?:my|it)|hurt|harm|marna|mar ja|jeene|chachi|chani|bratak|go on|do this|worth|disappear");

    /** {"INFO", "moto14:care", ""}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 90 || !HINT.matcher(t).find()) return null; // most sentences: one quick look, no full match
        t = t.replaceFirst("^(?:(?:hey|ok|okay|hi)\\s+)?(?:jarvis|kalki)\\s*,?\\s*", "");
        return ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:care", ""} : null;
    }

    static final String WORDS = "Boss, I'm really sorry you're feeling this way, and I'm glad you said it. You don't have to face it alone. "
            + "Tele-MANAS on 1 4 4 1 6 is free and open day and night. I've put the number in the dialer, so one tap calls them. You can also call someone you trust right now.";

    /** Runs "moto14:care" on the main thread: kind words, then the dialer with the number (not called). */
    static void run(WakeWordService s, String heard, Runnable done) {
        s.remember(heard, "offered the Tele-MANAS line");
        s.say(WORDS, () -> {
            AppOpener.open(s, new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + NUMBER)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            done.run();
        });
    }
}
