package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** HandyVoice: the shopping list in Hindi and Telugu, "light on karo", "pause the timer", "remind me every 2 hours". */
public class RoundTwelveListTest {
    private static void is(String said, String... want) { assertArrayEquals(said, want, HandyVoice.parse(said)); }

    @Test public void shoppingListInHindiAndTelugu() {
        is("list mein anda add karo", "LIST_ADD", "shopping", "anda");
        is("shopping list mein anda aur doodh add karo", "LIST_ADD", "shopping", "anda | doodh");
        is("anda aur bread shopping list mein daal do", "LIST_ADD", "shopping", "anda | bread");
        is("list lo paalu add cheyyi", "LIST_ADD", "shopping", "paalu");
        is("to do list mein bill pay add karo", "LIST_ADD", "to-do", "bill pay");
        is("list mein kya hai", "LIST_READ", "shopping", "");
        is("meri shopping list batao", "LIST_READ", "shopping", "");
        is("shopping list lo em undi", "LIST_READ", "shopping", "");
        is("list se anda hatao", "LIST_REMOVE", "", "anda");
        is("shopping list se anda nikal do", "LIST_REMOVE", "shopping", "anda");
        is("list nundi paalu teeseyi", "LIST_REMOVE", "", "paalu");
        is("shopping list clear karo", "LIST_CLEAR", "shopping", "");
        is("shopping list clear cheyyi", "LIST_CLEAR", "shopping", "");
    }

    @Test public void notAShoppingList() {
        assertNull(HandyVoice.parse("ravi ko contact list mein add karo"));
        assertNull(HandyVoice.parse("gaana play list mein daalo"));
        assertNull(HandyVoice.parse("playlist mein gaana add karo"));
        assertNull(HandyVoice.parse("add contact ravi"));
        assertNull(HandyVoice.parse("add an alarm for 7"));
    }

    @Test public void lightIsTheTorch() {
        is("light on karo", "TORCH", "on", "");
        is("light jalao", "TORCH", "on", "");
        is("phone ki light jalao", "TORCH", "on", "");
        is("light off karo", "TORCH", "off", "");
        is("light bujhao", "TORCH", "off", "");
        is("light band karo", "TORCH", "off", "");
        is("light veyyi", "TORCH", "on", "");
        is("light aapu", "TORCH", "off", "");
        for (String no : new String[]{"lights on karo", "night light on karo", "light mode on karo", "dark mode on karo", "light mode", "night light"})
            assertNull(no, HandyVoice.parse(no));
    }

    @Test public void timerPauseGetsAnHonestAnswer() {
        for (String s : new String[]{"pause the timer", "pause my timer", "resume the timer", "continue the timer", "timer pause karo", "timer resume karo", "timer ni pause cheyyi"})
            is(s, "INFO", "handy:timer_pause", "");
        assertNull(HandyVoice.parse("stop the timer"));
        assertNull(HandyVoice.parse("restart the timer"));
        assertTrue(HandyVoice.answer("handy:timer_pause", "").startsWith("I can't pause the Clock app's timer, Boss"));
    }

    @Test public void remindersEveryFewHours() {
        is("remind me to drink water every 2 hours", "INFO", "handy:every:2 hours", "drink water");
        is("remind me every 30 minutes to stretch", "INFO", "handy:every:30 minutes", "stretch");
        is("every 2 hours remind me to drink water", "INFO", "handy:every:2 hours", "drink water");
        is("remind me to drink water every hour", "INFO", "handy:every:1 hour", "drink water");
        is("har 2 ghante paani peene ki yaad dilana", "INFO", "handy:every:2 hours", "paani peene");
        is("prathi 2 gantalaku neellu taagadam gurtu cheyyi", "INFO", "handy:every:2 hours", "neellu taagadam");
        assertNull(HandyVoice.parse("remind me every day at 8 to take medicine"));
        assertNull(HandyVoice.parse("remind me every monday to pay rent"));
        assertNull(HandyVoice.parse("remind me to drink water every 0 hours"));
        assertEquals("Boss, I can't repeat a reminder every 2 hours yet. I can remind you once in 2 hours, or every day at a time you choose. Say: remind me in 2 hours to drink water.",
                HandyVoice.answer("handy:every:2 hours", "drink water"));
        assertEquals("Boss, I can't repeat a reminder every hour yet. I can remind you once in 1 hour, or every day at a time you choose. Say: remind me in 1 hour to stretch.",
                HandyVoice.answer("handy:every:1 hour", "stretch"));
    }

    @Test public void hookedIntoEveryday() throws Exception {
        String dir = "src/main/java/com/growthos/jarvis/";
        String base = Files.exists(Paths.get("android/app/" + dir)) ? "android/app/" + dir : dir;
        assertTrue(new String(Files.readAllBytes(Paths.get(base + "Everyday.java"))).contains("HandyVoice.parse(t)"));
        assertTrue(new String(Files.readAllBytes(Paths.get(base + "EverydayJobs.java"))).contains("HandyVoice.answer(c.target, c.message)"));
        assertArrayEquals(new String[]{"TORCH", "on", ""}, Everyday.parse("light jalao"));
    }
}
