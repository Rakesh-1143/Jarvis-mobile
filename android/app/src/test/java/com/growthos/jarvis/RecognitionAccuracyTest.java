package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Mishearings common with Indian accents: the wake name, and names spelled with x for ksh. */
public class RecognitionAccuracyTest {
    @Test public void wakeNameAsIndianAccentsAreWritten() {
        assertEquals("open camera", WakePhrase.command("hey jarwis open camera"));
        assertEquals("turn on the torch", WakePhrase.command("jaarvis turn on the torch"));
        assertEquals("what's the time", WakePhrase.command("ok jarvees, what's the time"));
        assertEquals("", WakePhrase.command("hey jarvice"));
    }

    @Test public void otherWordsAreStillNotTheWakeName() {
        assertNull(WakePhrase.command("play the service song"));
        assertNull(WakePhrase.command("message ravi i'm coming"));
    }

    @Test public void laxmiFindsLakshmi() {
        List<AppMatcher.App> people = new ArrayList<>();
        for (String n : Arrays.asList("Lakshmi Aunty", "Ravi Kumar", "Lucky")) people.add(new AppMatcher.App(n, "919876543210"));
        assertEquals("Lakshmi Aunty", AppMatcher.matchName("laxmi", people).label);
        assertEquals("Lucky", AppMatcher.matchName("lucky", people).label);
    }

    @Test public void soundKeysMergeXAndKs() {
        assertEquals(AppMatcher.sound("lakshmi"), AppMatcher.sound("laxmi"));
    }
}
