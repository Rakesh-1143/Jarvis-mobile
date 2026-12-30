package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What stands in the box while the owner dictates, also when they change it by hand meanwhile. */
public class TypedTextTest {
    private static TypedText box(String before) { return new TypedText(before); }

    private long now = 1000;

    /** Puts the text into the box, as it is after a word, a moment after the one before. */
    private String put(TypedText t) { String s = t.text(); t.put(s, now += 400); return s; }

    @Test public void theWordsAppearAndThenStay() {
        TypedText t = box("");
        t.guess("Hello");
        assertEquals("Hello", put(t));
        t.guess("Hello how");
        assertEquals("Hello how", put(t));
        t.say("Hello, how are you?");
        assertEquals("Hello, how are you?", put(t));
        t.guess("I am");
        assertEquals("Hello, how are you? I am", put(t));
        t.guess(""); // it was only a noise
        assertEquals("Hello, how are you?", put(t));
    }

    @Test public void itGoesOnFromWhatWasThere() {
        TypedText t = box("Hi Ravi");
        t.say(", how are you?");
        t.say("\n");
        t.say("Call me.");
        assertEquals("Hi Ravi, how are you?\nCall me.", t.text());
        assertEquals("Hi there", TypedText.join("Hi ", "there"));
        assertEquals("Hi there", TypedText.join("Hi", "there"));
        assertEquals("there", TypedText.join("", "there"));
        assertEquals("Hi", TypedText.join("Hi", ""));
    }

    @Test public void takingItBack() {
        TypedText t = box("Hi Ravi");
        t.say("How are you?");
        t.say("I am late.");
        assertTrue(t.deleteWord());
        assertEquals("Hi Ravi How are you? I am", t.text());
        t.guess("so");
        assertTrue(t.deleteLast());
        assertEquals("Hi Ravi How are you?", t.text());
        assertTrue(t.deleteLast());
        assertFalse(t.deleteLast()); // what the owner had written themselves stays
        assertFalse(t.deleteWord());
        assertEquals("Hi Ravi", t.text());
        t.say("Bye");
        assertTrue(t.deleteWord());
        assertEquals("Hi Ravi", t.text());
        t.clear();
        assertEquals("", t.text());
        t.say("New.");
        assertEquals("New.", t.text());
    }

    @Test public void undo() {
        TypedText t = box("Hi Ravi");
        assertFalse(t.undo());
        t.say("How are you?");
        t.say("I am late.");
        t.clear(); // heard by mistake
        assertEquals("", t.text());
        assertTrue(t.undo());
        assertEquals("Hi Ravi How are you? I am late.", t.text());
        t.deleteWord();
        t.deleteLast();
        assertEquals("Hi Ravi How are you?", t.text());
        assertTrue(t.undo() && t.undo());
        assertEquals("Hi Ravi How are you? I am late.", t.text());
        assertTrue(t.undo());
        assertEquals("Hi Ravi How are you?", t.text());
        put(t);
        assertTrue(t.changed("Hi Ravi", now + 3000));
        assertFalse("what the owner changed is theirs", t.undo());
        assertEquals("Hi Ravi", t.text());
    }

    /** An app shows the newest text a moment later, or in its own way: that isn't the owner. */
    @Test public void theBoxIsBehind() {
        TypedText t = box("");
        t.guess("Hello");
        put(t);
        t.guess("Hello how are");
        put(t);
        assertFalse(t.changed("Hello", now + 100));
        assertFalse(t.changed("", now + 100));
        t.say("hello how are you");
        put(t);
        assertTrue(t.shows("Hello, how are you", now + 250));
        assertFalse(t.changed("Hello, how are you", now + 5000));
        assertEquals("hello how are you", t.text());
        assertFalse(t.shows("Hello, how are they", now + 250)); // other words: somebody changed it
        assertTrue(t.changed("Hello, how are they", now + 300));
    }

    /** An app that keeps no empty last line: the new line comes with the next words. */
    @Test public void theAppLeavesTheNewLineOut() {
        TypedText t = box("");
        t.say("Milk");
        t.say("\n");
        put(t);
        assertFalse(t.changed("Milk", now + 100));
        t.say("Eggs");
        assertEquals("Milk\nEggs", put(t));
        assertTrue(t.changed("Milk\nEggs!", now + 3000)); // later it is the owner's own mark
        t.say("Bread");
        assertEquals("Milk\nEggs! Bread", put(t));
    }

    /** Long after the next text was put, an old one is what the owner made of it. */
    @Test public void theOwnerTookAWordAway() {
        TypedText t = box("");
        t.say("Hello.");
        put(t);
        t.say("Again.");
        put(t);
        assertFalse(t.changed("Hello.", now + 500));
        assertTrue(t.changed("Hello.", now + 2000));
        t.say("Bye.");
        assertEquals("Hello. Bye.", put(t));
    }

    @Test public void theOwnerCorrectsAWord() {
        TypedText t = box("");
        t.say("Hello Ravy, how are you?");
        put(t);
        assertTrue(t.changed("Hello Ravi, how are you?", now + 100));
        t.say("Call me.");
        assertEquals("Hello Ravi, how are you? Call me.", put(t));
        t.guess("See you");
        put(t);
        assertTrue(t.changed("Hello Ravi! Call me. See you", now + 100)); // while words are still coming
        assertEquals("Hello Ravi! Call me. See you", t.text());
        t.say("See you soon.");
        assertEquals("Hello Ravi! Call me. See you soon.", put(t));
        assertTrue(t.deleteLast());
        assertEquals("Hello Ravi! Call me.", t.text());
        assertFalse(t.deleteLast());
    }

    /** A sentence that comes before the box is looked at again is never lost, whatever the owner did to the box. */
    @Test public void saidRightAfterTheOwnersChange() {
        TypedText t = box("");
        t.say("Hello.");
        put(t);
        t.say("Yes.");
        assertTrue(t.changed("Hello Ravi.", now + 3000));
        assertEquals("Hello Ravi. Yes.", put(t));
        t.guess("Are"); // the owner tapped Send, and this is the first word of the next message
        assertTrue(t.changed("", now + 3000));
        assertEquals("Are", put(t));
        t.say("Are you there?");
        put(t);
        t.say("Call me."); // the same, all at once
        assertTrue(t.changed("", now + 3000));
        assertEquals("Call me.", put(t));
    }

    @Test public void moreWordsWhileTheOwnerChangesIt() {
        TypedText t = box("");
        t.say("Hello Ravy.");
        t.say("\n");
        t.guess("How");
        put(t);
        t.guess("How are you");
        assertTrue(t.changed("Hello Ravi.\nHow", now + 100));
        assertEquals("Hello Ravi.\nHow are you", put(t));
        t.say("How are you?");
        assertTrue(t.changed("Hi Ravi.\nHow are you", now + 100)); // its end comes at the same moment
        assertEquals("Hi Ravi.\nHow are you?", put(t));
    }

    /** The owner taps another box: what is said from then on goes there, and nothing of what is in the first one. */
    @Test public void anotherBox() {
        TypedText t = box("");
        t.guess("Hyderabad");
        put(t);
        t.say("Hyderabad");
        put(t);
        t.say("Ravi");
        TypedText name = t.in("Mr");
        assertEquals("Mr Ravi", name.text());
        name.guess("Kumar");
        put(name);
        assertEquals("the word being said goes along", "Kumar", name.in("").text());
        name.say("Kumar.");
        put(name);
        name.guess("How");
        assertSame(name, name.in("Mr Ravi Kumar.")); // the app only made its box anew
        assertEquals("Mr Ravi Kumar. How", name.text());
        assertTrue(name.undo());
        assertEquals("Mr Ravi", name.text());
    }

    /** It took nothing: all of it is still to come. */
    @Test public void aBoxThatRefuses() {
        TypedText t = box("Hi");
        t.say("Ravi.");
        put(t);
        t.refused("Hi", now + 900);
        assertFalse(t.changed("Hi", now + 3000));
        assertEquals("Hi Ravi.", t.text());
        assertTrue(t.changed("Hello", now + 3000));
        assertEquals("Hello Ravi.", t.text());
    }

    /** The owner tapped Send themselves. */
    @Test public void theBoxWasEmptied() {
        TypedText t = box("");
        t.say("Hello.");
        put(t);
        assertTrue(t.changed("", now + 3000));
        now += 3000;
        t.guess("Are");
        put(t);
        t.guess("Are you");
        assertEquals("Are you", put(t));
        assertTrue(t.changed("", now + 700)); // in the middle of a sentence: its end would make no sense alone
        t.guess("Are you coming");
        assertEquals("", put(t));
        t.say("Are you coming today?");
        assertEquals("", put(t));
        t.guess("See");
        put(t);
        t.say("See you."); // its end came before the box was looked at
        assertTrue(t.changed("", now + 1500));
        assertEquals("", put(t));
        t.guess("Bye");
        assertEquals("Bye", put(t));
        t.keepGuess();
        t.guess("then");
        assertEquals("Bye then", put(t));
    }
}
