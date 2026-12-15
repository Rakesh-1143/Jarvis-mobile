package com.growthos.jarvis;

import java.util.regex.Pattern;

/** "What's new in Jarvis", "what are your new features": the newest things to try, said as examples. */
final class NewFeatures {
    private NewFeatures() { }

    private static final Pattern ASK = Pattern.compile("^(?:what(?:'s| is)\\s+new\\s+in(?:\\s+(?:jarvis|the app|this app|this version))?|what(?:'s| is)\\s+new\\s+with\\s+(?:jarvis|the app|this app)|what(?:'s| are)\\s+(?:your|the)\\s+(?:new|latest)\\s+features"
            + "|(?:any\\s+|show me\\s+(?:the\\s+)?|tell me\\s+(?:the\\s+)?)?new features|what can you do now|what(?:'s| is) new in this update|(?:jarvis\\s+)?(?:mein|me)\\s+naya kya hai|kotha features enti|emi kotha)$");

    static final String WORDS = "Boss, here's what's new. Say: take a selfie in 3 seconds, maggi timer, when is sunset, air quality, weather this weekend, "
            + "how many days until Diwali, order biryani, wifi is not working, help me focus, silence unknown callers, turn on power touch, "
            + "translate thank you to Hindi, or text Dad at midnight happy birthday. Hindi and Telugu work too, like holi kab hai.";

    /** {"INFO", "moto14:newfeatures", ""}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        return t != null && t.length() <= 50 && ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:newfeatures", ""} : null;
    }
}
