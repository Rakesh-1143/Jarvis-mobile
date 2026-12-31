package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDate;
import org.junit.Test;

/** Reminder days and repeats said in words the other rules didn't know. */
public class RemindWordsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24); // a Thursday

    private static void known(String said, String means) { assertEquals(said, means, RemindWords.known(said, TODAY)); }

    @Test public void weekend() {
        known("remind me this weekend to clean the car", "remind me on saturday to clean the car");
        known("remind me on the weekend to clean the car", "remind me on saturday to clean the car");
        known("remind me next weekend to clean the car", "remind me on 2 january to clean the car");
        known("remind me every weekend to clean the room", "remind me every weekend to clean the room");
        known("is weekend ko gaadi dhona yaad dilana", "saturday ko gaadi dhona yaad dilana");
        assertEquals("remind me tomorrow to clean the car", RemindWords.known("remind me this weekend to clean the car", LocalDate.of(2026, 12, 26))); // said on Saturday: Sunday
    }

    @Test public void partsOfTheDay() {
        known("remind me weekday mornings to walk", "remind me every weekday at 8 am to walk");
        known("remind me sunday evenings to call amma", "remind me every sunday at 6 pm to call amma");
        known("remind me in the mornings to drink water", "remind me every morning to drink water");
    }

    @Test public void everyDayWithoutATime() {
        known("roz dawai yaad dilana", "remind me every day to dawai");
        known("naku mandulu roju gurthu chey", "remind me every day to mandulu");
        known("roz subah dawai yaad dilana", "remind me every day at 8 am to dawai");
        known("roju ratri mandulu gurthu chey", "remind me every day at 9 pm to mandulu");
        for (String s : new String[]{"kal dawai yaad dilana", "har somvar gym yaad dilana", "roz 8 baje dawai yaad dilana", "remind me at 5 to call ravi"}) known(s, s);
        assertEquals("daily 09:00|dawai", VoiceCommand.parse("roz dawai yaad dilana").target + "|" + VoiceCommand.parse("roz dawai yaad dilana").message);
        assertEquals("daily 08:00", VoiceCommand.parse("roju udayam mandulu gurthu chey").target);
    }

    @Test public void theDaysOfTheMeeting() {
        VoiceCommand c = RemindWords.read("remind me at 5 pm about the monday and thursday meeting", TODAY, s -> VoiceCommand.parse(s));
        assertEquals("REMINDER 17:00 the monday and thursday meeting", c.type + " " + c.target + " " + c.message);
        assertNull(RemindWords.read("remind me on monday and thursday to call ravi", TODAY, s -> VoiceCommand.parse(s)));
        assertNull(RemindWords.read("open the camera", TODAY, s -> VoiceCommand.parse(s)));
    }
}
