package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class LessonsTest {
    private static Lessons.Talk talk(String s) { return Lessons.talk(s); }

    private static List<String> one(String s) { return Collections.singletonList(s); }

    // ---------- hearing a correction ----------

    @Test public void hearsCorrectionsOfTheLastRequest() {
        Lessons.Talk t = talk("That was wrong, do it like this: open YouTube and play Believer");
        assertEquals(Lessons.Ask.CORRECT, t.ask);
        assertEquals("open youtube and play believer", t.right);
        assertEquals("open youtube and play believer", talk("no that's wrong you should open youtube and play believer").right);
        assertEquals("turn on the torch", talk("you did it wrong, the right way is turn on the torch").right);
        assertEquals("set an alarm for 6 am", talk("no, do it like this set an alarm for 6 am").right);
        assertEquals("open spotify", talk("next time do it like this open spotify").right);
        assertEquals("open spotify", talk("galat hai, open spotify").right);
        assertEquals("open spotify", talk("wrong, do it like this open spotify").right);
        assertEquals("", talk("wrong").right);
        // The mistake said, the right steps not yet: Jarvis asks for them.
        assertEquals("", talk("that was wrong").right);
        assertEquals(Lessons.Ask.CORRECT, talk("you made a mistake").ask);
    }

    @Test public void leavesAppNameCorrectionsAndOrdinaryTalkAlone() {
        assertNull(talk("wrong app"));
        assertNull(talk("no I meant Claude"));
        assertNull(talk("wrong one"));
        // A bare "wrong" before a noun is a complaint, not the right steps.
        assertNull(talk("wrong song"));
        assertNull(talk("wrong contact"));
        assertNull(talk("wrong number"));
        assertNull(talk("no"));
        assertNull(talk("open youtube"));
        assertNull(talk("remember that my wife is Priya"));
        assertNull(talk("what's the time"));
    }

    @Test public void hearsTeachingWithoutAMistake() {
        Lessons.Talk t = talk("Remember, when I say lights, turn on the torch");
        assertEquals(Lessons.Ask.TEACH, t.ask);
        assertEquals("lights", t.about);
        assertEquals("turn on the torch", t.right);
        t = talk("from now on when I say play music you should open spotify");
        assertEquals("play music", t.about);
        assertEquals("open spotify", t.right);
        t = talk("remember when i say my cab it means book an uber to the office");
        assertEquals("my cab", t.about);
        assertEquals("book an uber to the office", t.right);
        // No right steps said: asked next.
        t = talk("remember when i say chill");
        assertEquals(Lessons.Ask.TEACH, t.ask);
        assertEquals("chill", t.about);
        assertEquals("", t.right);
    }

    @Test public void hearsListForgetAndEdit() {
        assertEquals(Lessons.Ask.LIST, talk("list my lessons").ask);
        assertEquals(Lessons.Ask.LIST, talk("what have I taught you").ask);
        Lessons.Talk f = talk("forget lesson 2");
        assertEquals(Lessons.Ask.FORGET, f.ask);
        assertEquals("2", f.about);
        assertEquals("play music", talk("delete the lesson about play music").about);
        assertEquals("last", talk("forget that lesson").about);
        assertEquals(Lessons.Ask.FORGET_ALL, talk("forget all lessons").ask);
        assertEquals(Lessons.Ask.FORGET_ALL, talk("forget what I taught you").ask);
        Lessons.Talk e = talk("change lesson 3 to open gmail");
        assertEquals(Lessons.Ask.EDIT, e.ask);
        assertEquals("3", e.about);
        assertEquals("open gmail", e.right);
        e = talk("change the lesson about play music to open youtube music");
        assertEquals("play music", e.about);
        assertEquals("open youtube music", e.right);
    }

    // ---------- learning ----------

    @Test public void learnsStepsItCanReplayAndConfirmsInOneSentence() {
        Lessons.Book b = new Lessons.Book();
        Lessons.Taught t = b.teach("play some music", "opened Spotify", "open youtube and play believer", 1);
        assertNull(t.refused);
        assertTrue(t.lesson.replays());
        assertEquals(Arrays.asList("open youtube", "play believer"), t.lesson.steps);
        assertEquals("opened Spotify", t.lesson.wrong);
        assertEquals("Got it, Boss. When you say play some music, I'll open youtube, then play believer.", Lessons.confirm(t));
    }

    @Test public void aFullBookDropsAnOldLessonNotTheNewOne() {
        Lessons.Book b = new Lessons.Book();
        for (int i = 0; i < Lessons.MAX_LESSONS; i++) b.teach("say number " + i, "", "turn on the torch", i).lesson.used = 1;
        Lessons.Taught t = b.teach("lights please", "", "turn on the torch", 100);
        assertNull(t.refused);
        assertEquals(Lessons.MAX_LESSONS, b.lessons.size());
        assertTrue(b.lessons.contains(t.lesson));
    }

    @Test public void keepsWordsItCantReplayAsAMeaningForTheAi() {
        Lessons.Book b = new Lessons.Book();
        Lessons.Taught t = b.teach("my usual", "", "the cold coffee from the cafe near office", 1);
        assertNull(t.refused);
        assertFalse(t.lesson.replays());
        assertEquals("the cold coffee from the cafe near office", t.lesson.meaning);
        assertTrue(Lessons.confirm(t).contains("take it as: the cold coffee"));
    }

    @Test public void aNewLessonForTheSameWordsReplacesTheOld() {
        Lessons.Book b = new Lessons.Book();
        b.teach("play some music", "", "open spotify", 1);
        Lessons.Taught t = b.teach("Play some music please", "", "open youtube", 2);
        assertTrue(t.replaced);
        assertEquals(1, b.lessons.size());
        assertEquals(1, t.lesson.id);
        assertEquals(Arrays.asList("open youtube"), b.lessons.get(0).steps);
    }

    // ---------- guardrails ----------

    @Test public void neverLearnsPaymentsOrSecrets() {
        Lessons.Book b = new Lessons.Book();
        assertNotNull(b.teach("pay the milkman", "", "open phonepe and pay 500 to ravi", 1).refused);
        assertNotNull(b.teach("rent", "", "send money to the landlord with upi", 1).refused);
        assertNotNull(b.teach("my bank", "", "type my password", 1).refused);
        assertNotNull(b.teach("login", "", "the pin is 4567", 1).refused);
        assertTrue(b.lessons.isEmpty());
    }

    @Test public void neverChangesStopCancelOrAnswers() {
        Lessons.Book b = new Lessons.Book();
        assertNotNull(b.teach("yes", "", "open youtube", 1).refused);
        assertNotNull(b.teach("stop", "", "open youtube", 1).refused);
        assertNotNull(b.teach("cancel", "", "open youtube", 1).refused);
        assertNotNull(b.teach("please", "", "open youtube", 1).refused);
        assertTrue(b.lessons.isEmpty());
    }

    @Test public void riskyStepsStillAskFirst() {
        assertTrue(Lessons.needsYes(Arrays.asList("clear my notes")));
        assertTrue(Lessons.needsYes(Arrays.asList("open youtube", "lock the phone")));
        assertFalse(Lessons.needsYes(Arrays.asList("open youtube", "play believer")));
        assertFalse(Lessons.needsYes(Arrays.asList("turn on the torch")));
    }

    // ---------- using lessons ----------

    @Test public void sameWordsMatchSimilarWordsAskDifferentWordsDont() {
        Lessons.Book b = new Lessons.Book();
        b.teach("play some music", "", "open youtube and play believer", 1);
        b.teach("set alarm for office at 6", "", "set an alarm for 6 am", 1);
        Lessons.Match m = b.match(one("Jarvis, play some music please"));
        assertNotNull(m);
        assertEquals(Lessons.Fit.EXACT, m.fit);
        m = b.match(one("play some music in the car"));
        assertNotNull(m);
        assertEquals(Lessons.Fit.PARTIAL, m.fit);
        assertNull(b.match(one("play the news")));
        assertNull(b.match(one("what's the weather")));
        // Different numbers are a different request, never the lesson.
        assertNull(b.match(one("set alarm for office at 7")));
    }

    @Test public void onlyTheBestGuessMayHalfMatch() {
        Lessons.Book b = new Lessons.Book();
        b.teach("play some music", "", "open spotify", 1);
        // An exact hit in a later guess still counts; a half match only in the best guess.
        assertEquals(Lessons.Fit.EXACT, b.match(Arrays.asList("lay some music", "play some music")).fit);
        assertNull(b.match(Arrays.asList("what time is it", "play some music in the car")));
    }

    @Test public void findsLessonsByNumberWordsOrLast() {
        Lessons.Book b = new Lessons.Book();
        b.teach("play some music", "", "open spotify", 1);
        b.teach("lights", "", "turn on the torch", 2);
        assertEquals("play some music", b.find("1").when);
        assertEquals("play some music", b.find("one").when);
        assertEquals("lights", b.find("last").when);
        assertEquals("play some music", b.find("music").when);
        assertNull(b.find("9"));
        assertTrue(b.forget(b.find("lights")));
        assertEquals(1, b.lessons.size());
    }

    @Test public void editsWithTheSameChecks() {
        Lessons.Book b = new Lessons.Book();
        Lessons.Lesson l = b.teach("play some music", "", "open spotify", 1).lesson;
        Lessons.Taught t = b.edit(l, "open youtube music", 2);
        assertNull(t.refused);
        assertEquals(l.id, t.lesson.id);
        assertEquals(Arrays.asList("open youtube music"), b.lessons.get(0).steps);
        assertNotNull(b.edit(b.lessons.get(0), "pay with gpay", 3).refused);
    }

    @Test public void givesTheAiTheMostRelevantLessonsFirst() {
        Lessons.Book b = new Lessons.Book();
        b.teach("lights", "", "turn on the torch", 1);
        b.teach("play some music", "opened Spotify", "open youtube and play believer", 2);
        String p = b.forPrompt("play some music now");
        assertTrue(p, p.startsWith("- When the user says \"play some music\": do these steps in order: open youtube; play believer. (Wrong before: opened Spotify)"));
        assertTrue(p.contains("\"lights\""));
        assertEquals("", new Lessons.Book().forPrompt("anything"));
    }

    @Test public void savesAndLoadsAndSkipsBrokenLines() {
        Lessons.Book b = new Lessons.Book();
        b.teach("play some music", "opened Spotify", "open youtube and play believer", 5);
        b.teach("my usual", "", "the cold coffee from the cafe", 6);
        List<String> lines = new java.util.ArrayList<>(b.lines());
        lines.add("not json");
        Lessons.Book back = Lessons.Book.parse(lines);
        assertEquals(2, back.lessons.size());
        assertEquals(Arrays.asList("open youtube", "play believer"), back.lessons.get(0).steps);
        assertEquals("the cold coffee from the cafe", back.lessons.get(1).meaning);
        assertEquals(3, back.nextId);
    }

    @Test public void speaksTheLessonsWithNumbers() {
        Lessons.Book b = new Lessons.Book();
        assertEquals("", Lessons.speak(b));
        b.teach("lights", "", "turn on the torch", 1);
        String said = Lessons.speak(b);
        assertTrue(said, said.startsWith("You taught me 1 lesson. Lesson 1: when you say lights, I turn on the torch."));
    }

    @Test public void anExactMatchOnlyOnALowerGuessAsksFirst() {
        Lessons.Book b = new Lessons.Book();
        b.teach("play music", "", "open spotify", 1);
        Lessons.Match m = b.match(Arrays.asList("play news", "play music"));
        assertNotNull(m);
        assertEquals(Lessons.Fit.PARTIAL, m.fit);
        assertEquals(Lessons.Fit.EXACT, b.match(Arrays.asList("play music", "play news")).fit);
    }
}
