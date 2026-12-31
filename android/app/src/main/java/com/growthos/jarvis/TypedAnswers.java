package com.growthos.jarvis;

import java.time.Instant;
import java.time.ZoneId;

/**
 * Answers typed chat the same way "Hey Jarvis" answers it, for the offline questions the web chat got wrong:
 * world clock ("what time is it in London"), unit conversions ("convert 10 km to miles") and dates
 * ("how many days until Christmas", "what day is 15 August"). Anything else returns null so the chat
 * carries on as before. Plain Java, unit-tested.
 */
final class TypedAnswers {
    private TypedAnswers() { }

    static String answer(String text, long now, ZoneId here) {
        if (text == null || text.trim().isEmpty() || text.length() > 200) return null;
        VoiceCommand c = VoiceCommand.parse(text);
        switch (c.type) {
            case WORLD_TIME: return WorldClock.say(c.target, Instant.ofEpochMilli(now), here);
            case INFO: return TimeApart.JOB.equals(c.target) ? TimeApart.answer(c.message, Instant.ofEpochMilli(now), here) : null;
            case CONVERT: return Convert.answer(c.target.split("\\|"));
            case DAY_OF: return Dates.dayOf(c.target, c.message, now);
            // "amma's birthday" needs what Jarvis was told (on-phone memory): leave that to voice.
            case DAYS_UNTIL: return c.target.isEmpty() ? null : Dates.untilSentence(c.target, c.message, now);
            default: return null;
        }
    }
}
