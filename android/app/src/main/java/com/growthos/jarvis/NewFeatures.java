package com.growthos.jarvis;

import java.util.regex.Pattern;

/** "What's new in Jarvis", "what are your new features": the newest things to try, said as examples. */
final class NewFeatures {
    private NewFeatures() { }

    private static final Pattern ASK = Pattern.compile("^(?:what(?:'s| is)\\s+new\\s+in(?:\\s+(?:jarvis|the app|this app|this version))?|what(?:'s| is)\\s+new\\s+with\\s+(?:jarvis|the app|this app)|what(?:'s| are)\\s+(?:your|the)\\s+(?:new|latest)\\s+features"
            + "|(?:any\\s+|show me\\s+(?:the\\s+)?|tell me\\s+(?:the\\s+)?)?new features|what can you do now|what(?:'s| is) new in this update|(?:jarvis\\s+)?(?:mein|me)\\s+naya kya hai|kotha features enti|emi kotha)$");

    static final String WORDS = "Boss, here's what's new. I have a new look, and I know much more. Ask: who won the match yesterday, how to make biryani, opposite of brave, when is the next full moon, or how do I change your voice. "
            + "Thousands of facts work without internet. Say: open your eyes, and ask me about what you show the camera. Say: start typing, and your words go into any text box. "
            + "Say: start live mode, to talk freely, or translate live between Telugu and Hindi. Those two need a free Gemini key. "
            + "You can also say: remind me every Monday and Thursday at 6 PM to go to the gym, I kept my passport in the top drawer, where is my Swiggy order, or text Dad at midnight happy birthday. "
            + "Hindi and Telugu work too, like holi kab hai.";

    /** {"INFO", "moto14:newfeatures", ""}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        return t != null && t.length() <= 50 && ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:newfeatures", ""} : null;
    }
}
