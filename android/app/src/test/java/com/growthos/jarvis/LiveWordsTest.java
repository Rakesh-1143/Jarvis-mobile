package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Putting the live transcript together and writing it the way the phone's recognizer does. */
public class LiveWordsTest {
    @Test public void aGuessIsReplacedAndPartsAreJoined() {
        LiveWords w = new LiveWords();
        w.guess("Hey");
        w.guess("Hey Jarvis, call");
        assertEquals("Hey Jarvis call", w.text());
        w.finished("Hey Jarvis, call");
        w.guess("Am");
        assertEquals("Hey Jarvis call Am", w.text());
        w.finished("Amma.");
        assertEquals("Hey Jarvis call Amma", w.text());
        assertEquals(2, w.finals());
    }

    @Test public void wordsOfTheFinishedPartAreNotSaidTwice() {
        LiveWords w = new LiveWords();
        w.finished("Open YouTube.");
        w.guess("youtube and");
        assertEquals("Open YouTube and", w.text());
        w.guess("YouTube and search Arijit Singh");
        assertEquals("Open YouTube and search Arijit Singh", w.text());
        assertEquals("amma", LiveWords.withoutRepeat("call", "amma"));
        assertEquals("", LiveWords.withoutRepeat("open youtube", "open youtube"));
    }

    @Test public void marksGoButTimesPricesAndAddressesStay() {
        String[][] all = {
                {"Open YouTube.", "Open YouTube"},
                {"Hey Jarvis, what's the time?", "Hey Jarvis what's the time"},
                {"Set an alarm for 6:30 a.m.", "Set an alarm for 6:30 am"},
                {"Set an alarm for 6 P.M. tomorrow", "Set an alarm for 6 Pm tomorrow"},
                {"Set the volume to 3.5, please!", "Set the volume to 3.5 please"},
                {"Open amazon.in.", "Open amazon.in"},
                {"I spent ₹1,00,000 on rent.", "I spent ₹100000 on rent"},
                {"Turn on Wi-Fi", "Turn on Wi-Fi"},
                {"टॉर्च चालू करो।", "टॉर्च चालू करो"},
                {"[music] play a song — now…", "play a song now"},
                {"Message Amma: I’m late", "Message Amma I'm late"},
                {"I am here", "I am here"},
        };
        for (String[] c : all) assertEquals(c[1], LiveWords.clean(c[0]));
    }

    @Test public void thinkingSoundsAndStutterGoButAnswersStay() {
        String[][] all = {
                {"Um, open YouTube", "open YouTube"},
                {"Set a, uh, timer for five minutes", "Set a timer for five minutes"},
                {"Hmm.", "Hmm"},
                {"uh-huh", "uh-huh"},
                {"haan", "haan"},
                {"Open open the the torch", "Open the torch"},
                {"next next", "next next"},
                {"scroll scroll down", "scroll scroll down"},
                {"Call Amma. Call Amma.", "Call Amma Call Amma"},
                {"", ""},
        };
        for (String[] c : all) assertEquals(c[1], LiveWords.clean(c[0]));
        assertEquals("", LiveWords.clean(null));
    }
}
