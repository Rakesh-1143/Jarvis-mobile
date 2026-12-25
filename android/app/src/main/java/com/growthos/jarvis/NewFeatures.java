package com.growthos.jarvis;

import java.util.regex.Pattern;

/** "What's new in Jarvis", "what are your new features": the newest things to try, said as examples. */
final class NewFeatures {
    private NewFeatures() { }

    private static final Pattern ASK = Pattern.compile("^(?:what(?:'s| is)\\s+new\\s+in(?:\\s+(?:jarvis|the app|this app|this version))?|what(?:'s| is)\\s+new\\s+with\\s+(?:jarvis|the app|this app)|what(?:'s| are)\\s+(?:your|the)\\s+(?:new|latest)\\s+features"
            + "|(?:any\\s+|show me\\s+(?:the\\s+)?|tell me\\s+(?:the\\s+)?)?new features|what can you do now|what(?:'s| is) new in this update|(?:jarvis\\s+)?(?:mein|me)\\s+naya kya hai|kotha features enti|emi kotha)$");

    static final String WORDS = "Boss, here's what's new. Say: remind me every Monday and Thursday at 6 PM to go to the gym, remind me every 3 months to change the water filter, skip my gym reminder tomorrow, pause all my reminders for a week, which is cheaper, 500 grams for 60 or 1 kg for 110, write a calculator in HTML, then make the buttons blue, remind me on the 5th of every month to pay rent, remind me at 5 PM to call the bank until I do it, I changed the gas cylinder, when did I last change the gas cylinder, what's my gym streak, I lent Ravi 500, who owes me money, I took my BP tablet, did I take my medicine today, "
            + "I kept my passport in the top drawer, Ravi's birthday is on 5 March, whose birthday is next, tea or coffee you choose, remind me to drink water every hour, I drank a glass of water, move my 5 PM reminder to 6, "
            + "where is my Swiggy order, order groceries, how much data is left, take a selfie in 3 seconds, how many days until Diwali, wifi is not working, "
            + "turn on power touch, or text Dad at midnight happy birthday. Hindi and Telugu work too, like sabzi mangao or holi kab hai.";

    /** {"INFO", "moto14:newfeatures", ""}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        return t != null && t.length() <= 50 && ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:newfeatures", ""} : null;
    }
}
