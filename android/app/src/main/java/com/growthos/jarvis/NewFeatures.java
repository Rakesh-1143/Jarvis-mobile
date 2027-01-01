package com.growthos.jarvis;

/** "What's new in Jarvis", "what are your new features": the newest things to try, said as examples. */
final class NewFeatures {
    private NewFeatures() { }

    private static final Pattern ASK = Pattern.compile("^(?:what(?:'s| is)\\s+new\\s+in(?:\\s+(?:jarvis|the app|this app|this version))?|what(?:'s| is)\\s+new\\s+with\\s+(?:jarvis|the app|this app)|what(?:'s| are)\\s+(?:your|the)\\s+(?:new|latest)\\s+features"
            + "|(?:any\\s+|show me\\s+(?:the\\s+)?|tell me\\s+(?:the\\s+)?)?new features|what can you do now|what(?:'s| is) new in this update|(?:jarvis\\s+)?(?:mein|me)\\s+naya kya hai|kotha features enti|emi kotha)$");

    static final String WORDS = "Boss, here's what's new. You can say words in any order, ask for two or three things in one sentence, and just go on after an answer, like and tomorrow, or make it 7:30. "
            + "Questions: say search and what you want to know. Ask what's my plan for today. "
            + "Google Sheets: say fill the sheet. "
            + "Voices: say change your voice, or talk in my voice. "
            + "Alarms: say wake me up at 6 every Monday, or postpone my alarm. "
            + "Reminders: remind me to take medicine at 8 AM and 8 PM. "
            + "Calendar: ask am I free tomorrow at 5, or say cancel my meeting on Friday. "
            + "Weather: ask will it rain on Sunday, or weather for the next 3 days. "
            + "Videos and songs: say skip 30 seconds, or go to 5 minutes. "
            + "Also try: read the comments, send this link to Ravi, or stop navigation. "
            + "Hindi and Telugu work too, like repu alarm cancel chey.";

    /** {"INFO", "moto14:newfeatures", ""}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        return t != null && t.length() <= 50 && ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:newfeatures", ""} : null;
    }
}
