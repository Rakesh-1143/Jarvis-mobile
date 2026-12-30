package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Questions that older rules took for a job: "show me how to cook rice" opened an app called that, "how far is the moon" a map. */
public class KnowledgeRoutesTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target; }

    @Test public void aHowToIsNoAppAndNoSearch() {
        for (String t : new String[]{"show me how to cook rice", "show me how to turn on dark mode", "show me the recipe of biryani", "teach me how to make tea", "how to make tea", "what is photosynthesis"}) assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
        assertEquals("OPEN_APP|camera", said("open camera"));
        assertEquals("SEARCH|amazon", said("search shoes on amazon"));
    }

    @Test public void theMoonIsNotOnTheMap() {
        for (String t : new String[]{"how far is the moon", "how far is the sun from the earth", "how far is mars"}) assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
        assertEquals("MAP_SEARCH|dir:vijayawada", said("how far is vijayawada"));
    }

    @Test public void onlyThingsOnThePhoneArePointedAt() {
        assertEquals("turn on dark mode", GuideMode.goal("show me how to turn on dark mode"));
        for (String t : new String[]{"show me how to cook rice", "teach me how to make tea", "teach me spanish", "show me how to swim"}) assertNull(t, GuideMode.goal(t));
        assertNotNull(GuideMode.goal("show me how to send a photo on whatsapp"));
    }

    @Test public void howToGetSomethingIsNoPlace() {
        for (String t : new String[]{"how to get a driving licence", "how to get good marks", "how to go viral on instagram", "how do i get rid of ants"}) assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
        assertEquals("NAVIGATE|tirupati", said("how to get to tirupati"));
        assertEquals("NAVIGATE|charminar", said("how to go to charminar"));
        assertEquals("NAVIGATE|tirupati", said("how do i reach tirupati"));
        assertEquals("NAVIGATE|home", said("how do i get home"));
    }

    /** Asked about an app, not to be searched for in it. */
    @Test public void aQuestionAboutAnApp() {
        for (String t : new String[]{"how to get a job in google", "how to earn money on youtube", "what is new in youtube", "who earns the most on youtube", "is bahubali on netflix"}) assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
        assertEquals("SEARCH|youtube", said("how to make biryani on youtube"));
        assertEquals("SEARCH|youtube", said("biryani recipe in youtube"));
        assertEquals("SEARCH|youtube", said("search how to get rich on youtube"));
        assertEquals("SEARCH|amazon", said("how much is iphone 17 on amazon"));
    }

    @Test public void batteriesOfTheWorldAndThisOne() {
        for (String t : new String[]{"who invented the battery", "how does a battery work", "how to save battery", "car battery price", "what is a lithium battery"}) assertEquals(t, VoiceCommand.Type.UNKNOWN, VoiceCommand.parse(t).type);
        for (String t : new String[]{"battery", "how much battery is left", "what is the battery level", "how is my battery", "is my battery ok", "battery percentage"}) assertEquals(t, VoiceCommand.Type.BATTERY, VoiceCommand.parse(t).type);
    }

    @Test public void sumsAndBanks() {
        assertEquals("CALCULATE|", said("what is the square root of 144"));
        assertEquals("CALCULATE|", said("what is half of 350"));
        assertEquals("INFO|moto14:fest", said("are banks open tomorrow"));
        assertEquals("SEARCH|", said("is the pharmacy open now"));
        assertEquals("SEARCH|", said("stock market today"));
    }

    @Test public void daysThatMove() {
        assertEquals("INFO|moto14:fest", said("when is the next holiday"));
        assertEquals("INFO|moto14:moon", said("when is the next full moon"));
        assertEquals("INFO|moto14:moon", said("amavasya kab hai"));
        assertEquals("SEARCH|", said("when is the next long weekend"));
    }

    /** The second dictionary, for when the first one is down. */
    @Test public void wiktionary() {
        String json = "{\"en\":[{\"partOfSpeech\":\"Noun\",\"definitions\":[{\"definition\":\"\"},{\"definition\":\"A happy <a href=\\\"/wiki/chance\\\">chance</a>, or finding something good without looking for it.\"}]}]}";
        assertEquals("Boss, serendipity, noun, means: A happy chance, or finding something good without looking for it.", FreeAnswers.wiktionaryWords("serendipity", json));
        assertEquals("Boss, I could not find the word qwrt.", FreeAnswers.wiktionaryWords("qwrt", "{\"de\":[]}"));
        assertEquals("Boss, I could not find the word qwrt.", FreeAnswers.wiktionaryWords("qwrt", "Not found"));
    }
}
