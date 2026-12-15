package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.time.LocalDateTime;
import org.junit.Test;

/** "what time will it be in 3 hours", "add 500 rupees petrol expense", "countdown to new year", "is today a holiday". */
public class TimeLaterAndMoneyWordsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void later() {
        assertEquals("INFO|moto14:later|180", said("what time will it be in 3 hours"));
        assertEquals("INFO|moto14:later|45", said("what time will it be in 45 minutes"));
        assertEquals("INFO|moto14:later|150", said("time after 2 and a half hours"));
        assertEquals("INFO|moto14:later|180", said("3 ghante baad kitne baje honge"));
        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 22, 0);
        assertEquals("It'll be " + DailyBriefing.spokenTime(1, 0) + " tomorrow, Boss.", TimeLater.words(180, now));
        assertEquals("It'll be " + DailyBriefing.spokenTime(22, 45) + ", Boss.", TimeLater.words(45, now));
    }

    @Test public void moneyAndDates() {
        assertEquals("EXPENSE_ADD|500|petrol", said("add 500 rupees petrol expense"));
        assertEquals("EXPENSE_ADD|300|auto", said("add expense of 300 for auto"));
        assertEquals("DAYS_UNTIL|01-01|New Year's Day", said("countdown to new year"));
        assertEquals("SEARCH||is today a holiday", said("is today a holiday"));
        assertEquals("SEARCH||next long weekend", said("next long weekend"));
    }
}
