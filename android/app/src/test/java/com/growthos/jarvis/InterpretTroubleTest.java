package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** The live translator when Google is late, silent, stuck or away, and when it is only a noise. */
public class InterpretTroubleTest extends InterpretRoom {
    @Test public void aSentenceSaidWhileItConnectsIsntLost() throws Exception {
        connects = 45;
        begin(false);
        int end = say("speech_time", TELUGU);
        run(end + 130);
        assertEquals(Arrays.asList(ONE), phone.shown);
        speaker.said("once", 800);
    }

    @Test public void aLostConnectionHearsTheSentenceAgain() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_youtube", TELUGU);
        run(now + 14);
        line(Interpret.OTHER).later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        run(end + 110);
        assertEquals("one new connection", 3, google.size());
        assertEquals("it hears the sentence from its beginning", line(Interpret.OWNER).voiced(), line(Interpret.OTHER).voiced());
        assertEquals(ONE, phone.shown.get(0));
        speaker.said("once", 800);
        assertNull(talk.why());
    }

    /** Connections that hear everything and translate nothing: after 5 s the voice model hears the sentence, too. */
    @Test public void theVoiceModelTakesOverWhenNothingIsTranslated() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + Interpret.DOUBT);
        assertEquals("the words as they were spoken show meanwhile", TELUGU, phone.owner);
        assertEquals(Interpret.State.TRANSLATING, phone.state());
        assertEquals(2, google.size());
        run(now + 10);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertFalse("the others can still be quicker", google.get(0).closed || google.get(1).closed);
        run(now + 90);
        assertEquals(Arrays.asList(LiveHearing.Why.SILENT), phone.failed);
        assertTrue("now it is alone", google.get(0).closed && google.get(1).closed);
        assertTrue("less than eight seconds after they began to speak: " + speaker.began, speaker.began < 12 + 100);
        assertEquals("the sentence is translated after all", Arrays.asList(ONE), phone.shown);
        assertTrue(talk.one());
        speaker.said("and said", 800);
        assertEquals("the change doesn't show", Arrays.asList(Interpret.State.CONNECTING, Interpret.State.LISTENING, Interpret.State.HEARING, Interpret.State.TRANSLATING, Interpret.State.SPEAKING, Interpret.State.LISTENING), phone.states);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals("it goes on with it", 3, google.size());
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        assertFalse(ended);
    }

    /** The phone is put on the table, and half a minute later the first one speaks. */
    @Test public void aKnockLongBeforeTheFirstWord() throws Exception {
        begin(false);
        run(20);
        voices.add(new Object[]{now + 1, Arrays.copyOfRange(VoiceLevelTest.clip("speech_youtube"), 6 * CHUNK, 9 * CHUNK), ""});
        run(now + 400);
        assertTrue("it went out", line(Interpret.OTHER).voiced() > 0);
        run(say("speech_time", TELUGU) + 90);
        assertEquals(2, google.size());
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** Connections that don't even hear: also for someone who says it again and again. */
    @Test public void theVoiceModelTakesOverWhenNothingIsHeard() throws Exception {
        deafs = 2;
        begin(false);
        run(12);
        say("speech_youtube", TELUGU);
        run(now + Interpret.DOUBT);
        assertEquals(2, google.size());
        assertEquals(Interpret.State.TRANSLATING, phone.state());
        run(now + 110);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** They translate one sentence, and then they don't hear any more, though their silence still comes. */
    @Test public void theVoiceModelTakesOverInTheMiddleOfATalk() throws Exception {
        begin(false);
        run(12);
        run(say("speech_time", TELUGU) + 90);
        for (Google g : google) g.deaf = true;
        lag = 35;
        int end = say("speech_amma", HINDI);
        run(now + 85);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertEquals("they see that it works on it", Interpret.State.TRANSLATING, phone.state());
        run(end + 150);
        assertEquals("nothing is lost", Arrays.asList(ONE, ONE), phone.shown);
        assertTrue(talk.one());
        speaker.said("both", 1600);
    }

    /** They don't hear any more, and the voice model hears it but translates nothing: a new one does. */
    @Test public void theVoiceModelHearsItAndIsSilent() throws Exception {
        begin(false);
        run(12);
        run(say("speech_time", TELUGU) + 90);
        for (Google g : google) g.deaf = true;
        mutes = 1;
        run(say("speech_youtube", HINDI)); // a long sentence
        run(say("speech_time", HINDI) + 200);
        assertEquals(4, google.size());
        assertTrue(google.get(2).closed);
        assertEquals(2, phone.shown.size());
        assertTrue(phone.shown.get(1), phone.shown.get(1).startsWith(TELUGU) && phone.shown.get(1).endsWith(HINDI));
    }

    /** They say more while it is being asked. */
    @Test public void theVoiceModelIsToldOfEveryPause() throws Exception {
        deafs = 2;
        begin(false);
        mutes = 1;
        run(12);
        run(say("speech_amma", HINDI) + 80);
        assertEquals("that they paused, and once more", 2, google.get(2).finished);
        run(say("speech_hello", HINDI) + 20);
        assertEquals("that they paused again", 3, google.get(2).finished);
    }

    /** Nothing comes from them any more, not even silence, and the voice model can't be had at once. */
    @Test public void stuckAndAlone() throws Exception {
        for (boolean again : new boolean[]{false, true}) {
            google.clear();
            phone.shown.clear();
            begin(false);
            run(now + 12);
            run(say("speech_time", TELUGU) + 90);
            for (Google g : google) g.stuck = true;
            refuse.add(LiveHearing.Why.DROPPED);
            int from = now;
            if (again) while (google.size() < 4 && now < from + 400) run(say("speech_time", TELUGU) + 30);
            run(say("speech_time", TELUGU) + Interpret.STUCK + 100);
            assertEquals("asked, and then it takes over", 4, google.size());
            assertTrue("after " + (google.get(3).since - from), google.get(3).since < from + 2 * Interpret.STUCK + 60);
            assertTrue(phone.shown.get(1), phone.shown.get(1).startsWith(ONE));
        }
    }

    /** Nobody hears a word in it, the voice model either: a noise. The two go on, and it isn't asked about every noise. */
    @Test public void theVoiceModelTellsANoise() throws Exception {
        begin(false);
        run(12);
        int[] asked = {1, 1, 2, 2, 2, 3, 3, 3, 4}; // with the first one, and then with every second and third one
        for (int i = 0; i < asked.length; i++) {
            say("speech_youtube", "");
            run(now + Interpret.LATE - 5);
            assertEquals("their first words may come late: they hear on", i, google.get(0).finished);
            if (i == 0) assertEquals("nobody waits for a translation", Interpret.State.LISTENING, phone.state());
            run(now + 100);
            assertEquals("noise " + i, 2 + asked[i], google.size());
            assertTrue(google.get(1 + asked[i]).closed);
        }
        assertFalse(google.get(0).closed || google.get(1).closed);
        assertTrue(phone.failed.isEmpty() && phone.shown.isEmpty());
        run(say("speech_time", TELUGU) + 90);
        assertEquals(Arrays.asList(ONE), phone.shown);
        assertEquals(6, google.size());
        // whoever isn't heard after all that and says it again and again is heard by the voice model
        for (Google g : google) g.deaf = true;
        for (int i = 0; i < 9 && phone.shown.size() < 2; i++) run(say("speech_hello", TELUGU) + 30);
        assertEquals(Interpret.BOTH, google.get(6).into);
        assertEquals(7, google.size());
        assertTrue(phone.shown.get(1), phone.shown.get(1).startsWith(ONE));
    }

    /** The voice model says something to a noise. Nobody hears that. */
    @Test public void whatIsSaidToANoise() throws Exception {
        begin(false);
        run(12);
        say("speech_youtube", "");
        run(now + 75);
        line(Interpret.BOTH).later(20, Interpret.News.said("Sorry, I didn't catch that."));
        line(Interpret.BOTH).later(20, Interpret.News.sound(tone(480)));
        run(now + 200);
        assertEquals(0, speaker.all);
        assertTrue(google.get(2).closed && phone.failed.isEmpty());
        assertEquals(Interpret.State.LISTENING, phone.state());
    }

    /** The translation comes while the voice model is being asked: it isn't needed, and nothing is said twice. */
    @Test public void theQuickerOneIsHeard() throws Exception {
        lag = 66;
        words = 15;
        begin(false);
        run(12);
        for (int i = 0; i < 2; i++) {
            int end = say("speech_time", TELUGU);
            run(now + lag + 9);
            assertEquals("each time it is asked", 3 + i, google.size());
            run(end + 120);
            assertTrue(google.get(2 + i).closed);
        }
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        assertFalse("the two go on", google.get(0).closed || google.get(1).closed);
        assertTrue(phone.failed.isEmpty());
        speaker.said("once each", 1600);
    }

    /** It can't be had: the two connections still have their time, and it isn't asked for again and again. */
    @Test public void theVoiceModelCantBeAsked() throws Exception {
        lag = 90;
        begin(false);
        run(12);
        refuse.add(LiveHearing.Why.LIMIT);
        run(say("speech_time", TELUGU) + 130);
        assertEquals("asked once", 3, google.size());
        assertTrue(google.get(2).closed);
        assertEquals(Arrays.asList(LiveHearing.Why.LIMIT), phone.failed);
        assertEquals("the late translation is heard", Arrays.asList(ONE), phone.shown);
        speaker.said("once", 800);
        // refused as it was made first, and made in another way
        lag = 15;
        phone.ways = 1;
        refuse.add(LiveHearing.Why.REFUSED);
        for (Google g : google) g.mute = true;
        run(say("speech_time", TELUGU) + 130);
        assertEquals(Arrays.asList(LiveHearing.Why.LIMIT, LiveHearing.Why.REFUSED, LiveHearing.Why.SILENT), phone.failed);
        assertEquals(5, google.size());
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
    }

    /** A bit of sound without words is no translation. Who speaks after it begins anew, and so does the voice model. */
    @Test public void theVoiceModelIsAskedAnew() throws Exception {
        mutes = 3;
        begin(false);
        run(12);
        say("speech_time", TELUGU);
        run(now + 14);
        line(Interpret.OTHER).driven(1, Interpret.News.sound(tone(480)));
        run(now + 62);
        assertEquals(3, google.size());
        run(say("speech_hello", TELUGU) + 130);
        assertEquals(4, google.size());
        assertTrue("nothing is left open", google.get(0).closed && google.get(1).closed && google.get(2).closed);
        assertEquals(Arrays.asList(TELUGU + " | " + TELUGU, ONE), phone.shown);
    }

    /** "Stop translating" while the two connections hear nothing. */
    @Test public void theVoiceModelHearsStop() throws Exception {
        deafs = 2;
        begin(false);
        run(12);
        run(say("speech_time", "stop translating") + 90);
        assertTrue(ended && talk.stopped());
        for (Google g : google) assertTrue(g.closed);
        assertEquals(3, google.size());
    }

    /** Someone speaks in a noisy street. What came before the words doesn't count as waiting. */
    @Test public void aNoiseBeforeTheWords() throws Exception {
        begin(false);
        run(12);
        run(say("speech_time", TELUGU) + 90);
        run(say("speech_youtube", "") + 200);
        assertEquals("the voice model was asked about it", 3, google.size());
        lag = 40;
        for (int i = 0; i < 3; i++) run(say("speech_youtube", ""));
        run(say("speech_time", TELUGU) + 90);
        assertEquals("the translation came in time", 3, google.size());
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        // more noise than is kept, and then words that nobody translates
        for (int i = 0; i < 25; i++) run(say("speech_youtube", ""));
        for (Google g : google) g.mute = true;
        run(say("speech_time", TELUGU) + 260);
        assertTrue("the one that was asked about the noise, and a new one", google.size() == 5 && google.get(3).closed);
        assertTrue(phone.shown.get(2), phone.shown.get(2).startsWith(ONE));
    }

    @Test public void sayingItAgainHelpsWhenNothingIsHeard() throws Exception {
        deafs = 2;
        begin(false);
        run(12);
        for (int i = 0; i < 9 && phone.shown.isEmpty(); i++) run(say("speech_time", TELUGU) + 50);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertTrue("after " + google.get(2).since, google.get(2).since < 12 + Interpret.LATE + Interpret.STUCK + 40);
        assertTrue(phone.shown.get(0), phone.shown.get(0).contains(HINDI));
    }

    /** On a bad day nothing comes for up to a minute, not even the silence. That is no noise in the room. */
    @Test public void aServiceThatIsStuckIsReplaced() throws Exception {
        begin(false);
        run(12);
        run(say("speech_time", TELUGU) + 90);
        for (Google g : google) g.stuck = true;
        int end = say("speech_youtube", TELUGU);
        run(end + Interpret.STUCK + 90);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
    }

    /** "I want to go to the cinema" came back as "I want to go to the", in English. */
    @Test public void wordsSaidBackAreNoTranslation() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 14);
        line(Interpret.OTHER).later(1, Interpret.News.said("మీరు ఎలా"));
        line(Interpret.OTHER).later(1, Interpret.News.sound(tone(480)));
        run(end + 30);
        assertEquals("not said", 0, speaker.all);
        assertEquals(TELUGU, phone.other);
        run(end + 130);
        assertEquals("the voice model translates it", Arrays.asList(ONE), phone.shown);
        speaker.said("once", 800);
        assertTrue(Interpret.sameWords("Oh, yes.", "Oh yes") && Interpret.sameWords("I want to go to the", "I want to go to the cinema."));
        assertFalse("one word can be the same", Interpret.sameWords("Okay.", "Okay") || Interpret.sameWords("Ravi", "Ravi is here"));
        assertFalse(Interpret.sameWords("Yes, tomorrow", "Yes, kal"));
        assertFalse(Interpret.sameWords("", "I am here") || Interpret.sameWords("... !", "I am here"));
    }

    /** The first translation of a new connection can come late; that is no reason to give it up. */
    @Test public void aNewConnectionMayTakeLonger() throws Exception {
        lag = 110;
        begin(false);
        run(20);
        run(say("speech_hello", TELUGU) + 190);
        assertTrue("nothing was made anew", google.size() == 3 && google.get(2).closed && phone.failed.isEmpty());
        assertEquals(java.util.Collections.singletonList(ONE), phone.shown);
        speaker.said("the translation", 800);
        // and when even the words come late
        words = 100;
        lag = 120;
        line(Interpret.OTHER).news.add(new Object[]{now, 0, Interpret.News.lost(LiveHearing.Why.DROPPED)});
        line(Interpret.OWNER).news.add(new Object[]{now, 0, Interpret.News.lost(LiveHearing.Why.DROPPED)});
        int end = say("speech_hello", TELUGU);
        run(now + 95);
        assertEquals("it goes on hearing until then", 0, line(Interpret.OTHER).finished);
        run(end + 190);
        assertTrue("only the two that were lost", google.size() == 6 && google.get(5).closed);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        phone.failed.clear();
        // from now on it has to be as quick as any other
        for (Google g : google) g.mute = true;
        mutes = 1;
        lag = 15;
        words = -1;
        run(say("speech_hello", TELUGU) + Interpret.STUCK + 20);
        assertEquals(1, phone.failed.size());
    }

    /** Who gets no answer says it again after a few seconds. That doesn't begin the wait anew. */
    @Test public void sayingItAgainAndAgainHelps() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        for (int i = 0; i < 9 && phone.shown.isEmpty(); i++) run(say("speech_time", TELUGU) + 50);
        assertEquals("one new connection", 3, google.size());
        assertTrue("after " + google.get(2).since, google.get(2).since < 12 + Interpret.LATE + Interpret.STUCK + 40);
        assertTrue(phone.shown.get(0), phone.shown.get(0).startsWith(TELUGU) && phone.shown.get(0).contains(HINDI));
        assertTrue("and said", speaker.all >= 800 * 48);
    }

    /** One sentence that gets no translation, such as half a word and a laugh, doesn't end the talk. */
    @Test public void theVoiceModelMayLeaveASentenceOut() throws Exception {
        mutes = 2;
        begin(true);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 330);
        assertEquals("tried twice", 2, google.size());
        assertTrue("seven seconds after the voice: " + (google.get(1).since - end), google.get(1).since - end <= Interpret.STUCK + 5);
        assertEquals("shown as it was spoken", Arrays.asList(TELUGU + " | " + TELUGU), phone.shown);
        assertEquals(Interpret.State.LISTENING, phone.state());
        line(Interpret.BOTH).mute = false;
        run(say("speech_amma", HINDI) + 90);
        assertEquals(Arrays.asList(TELUGU + " | " + TELUGU, ONE), phone.shown);
        assertEquals(2, google.size());
        line(Interpret.BOTH).mute = true;
        run(say("speech_time", TELUGU) + 200);
        assertEquals("the next time it is tried twice again", 3, google.size());
        assertEquals(ONE, phone.shown.get(2));
        assertFalse(ended);
    }

    @Test public void itSaysSoWhenNothingIsEverTranslated() throws Exception {
        mutes = 100;
        begin(false);
        run(12);
        run(say("speech_time", TELUGU) + 700);
        assertFalse("there may have been nothing to translate", ended);
        say("speech_amma", HINDI);
        run(now + 200);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.SILENT, talk.why());
    }

    /** Claps, traffic and music are no words, and "Ravi" is Ravi in every language. */
    @Test public void noiseAndNamesDontCountAsMute() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 90);
        for (String noise : new String[]{"", "", "రవి", "", "రవి"}) { mutes = 1; for (Google g : google) g.mute = true; end = say("speech_youtube", noise); run(end + 220); }
        assertEquals("the name is shown to both", Arrays.asList(ONE, "రవి | రవి", "రవి | రవి"), phone.shown);
        long sent = line(Interpret.OTHER).got.size();
        run(now + 30);
        assertEquals("and no silence goes out for it any more", sent, line(Interpret.OTHER).got.size());
        for (int i = 0; i < 7; i++) run(say("speech_youtube", "")); // a noisy road
        assertTrue("no new connections but one that is asked", google.size() == 3 || google.size() == 4);
        int made = google.size();
        assertFalse(ended);
        run(now + 90);
        assertEquals(Interpret.State.LISTENING, phone.state());
        for (Google g : google) g.mute = false;
        run(say("speech_time", TELUGU) + 90);
        assertEquals("the next sentence has all the time it needs", made, google.size());
        assertEquals(ONE, phone.shown.get(3));
    }

    @Test public void oneConnectionDoesBothWhenTwoAreRefused() throws Exception {
        refuse.add(LiveHearing.Why.LIMIT);
        begin(false);
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertTrue("the others are closed", google.get(0).closed && google.get(1).closed);
        assertEquals("told that the speaker paused", 1, google.get(2).finished);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals("each translation on the side it is for", Arrays.asList(ONE, ONE), phone.shown);
        speaker.said("both", 1600);
        assertFalse(ended);
    }

    /** The one that matters is being connected again. The other one is silent because it has nothing to translate. */
    @Test public void onlyTheOneThatShouldTranslateIsWatched() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 14);
        connects = 65;
        line(Interpret.OTHER).later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        run(end + 130);
        assertEquals("the voice model isn't asked", 3, google.size());
        assertEquals(Arrays.asList(ONE), phone.shown);
        assertEquals(Arrays.asList(LiveHearing.Why.DROPPED), phone.failed);
    }

    /** Google takes the two away in the middle of a sentence. */
    @Test public void theChangeToOneConnectionDoesntShow() throws Exception {
        lag = 40;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 14);
        line(Interpret.OTHER).later(0, Interpret.News.lost(LiveHearing.Why.LIMIT));
        run(end + 110);
        assertEquals(Interpret.BOTH, google.get(2).into);
        assertEquals(Arrays.asList(ONE), phone.shown);
        assertEquals(Arrays.asList(Interpret.State.CONNECTING, Interpret.State.LISTENING, Interpret.State.HEARING, Interpret.State.TRANSLATING, Interpret.State.SPEAKING, Interpret.State.LISTENING), phone.states);
    }

    @Test public void itSaysWhyWhenNoneCanBeHad() throws Exception {
        refuse.add(LiveHearing.Why.BAD_KEY);
        refuse.add(LiveHearing.Why.BAD_KEY);
        refuse.add(LiveHearing.Why.BAD_KEY);
        begin(false);
        run(100);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.BAD_KEY, talk.why());
        assertTrue("the speaker is free, and the phone knows", speaker.released && phone.closed);
        for (Google g : google) assertTrue(g.closed);
    }

    @Test public void noInternetIsTriedForAWhile() throws Exception {
        for (int i = 0; i < 40; i++) refuse.add(LiveHearing.Why.NO_CONNECTION);
        begin(false);
        run(100);
        assertFalse("a phone that changes from Wi-Fi to mobile data needs some seconds", ended);
        run(300);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.NO_CONNECTION, talk.why());
        assertTrue("tries: " + google.size(), google.size() <= 2 * Interpret.TRIES);
    }

    /** The internet was gone for a while, and nobody spoke: the next sentence tries again. */
    @Test public void noInternetWhileNobodySpeaks() throws Exception {
        begin(false);
        run(50);
        for (int i = 0; i < 2 * Interpret.TRIES; i++) refuse.add(LiveHearing.Why.NO_CONNECTION);
        for (Google g : google.toArray(new Google[0])) g.later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        run(300);
        assertFalse(ended);
        assertEquals(Interpret.State.LISTENING, phone.state());
        refuse.clear();
        int end = say("speech_time", TELUGU);
        run(end + 100);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    @Test public void aConnectionThatNeverAnswersIsGivenUp() throws Exception {
        connects = 100_000;
        begin(false);
        run(400);
        assertTrue("after half a minute", ended);
        assertEquals(LiveHearing.Why.SLOW, talk.why());
    }

    /** The sound doesn't get out of the phone fast enough for two connections, then not even for one. */
    @Test public void slowInternet() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 10);
        waiting = Interpret.TOO_MUCH;
        run(now + 50);
        assertEquals("a moment of it does no harm", 2, google.size());
        waiting = 0;
        run(end + 140);
        assertEquals(Arrays.asList(ONE), phone.shown);
        end = say("speech_amma", HINDI);
        run(now + 10);
        waiting = Interpret.TOO_MUCH;
        run(now + 90);
        assertEquals("one connection needs half as much", Interpret.BOTH, google.get(google.size() - 1).into);
        run(now + 400);
        assertTrue(ended);
        assertEquals(LiveHearing.Why.SLOW, talk.why());
    }

    /** A long sentence that is heard again by a new connection goes out in portions, not all at once (that looked like slow internet). */
    @Test public void aLongSentenceIsHeardAgainInPortions() throws Exception {
        lag = 400;
        begin(false);
        run(12);
        int end = 0;
        for (int i = 0; i < 4; i++) { end = say("speech_youtube", TELUGU); run(end); }
        connects = 20;
        lag = 15;
        line(Interpret.OTHER).news.clear();
        line(Interpret.OTHER).later(0, Interpret.News.lost(LiveHearing.Why.DROPPED));
        run(now + connects);
        Google again = line(Interpret.OTHER);
        int before = 0;
        for (int i = 0; i < 20; i++) { step(); assertTrue("at once: " + (again.got.size() - before), again.got.size() - before <= Interpret.BURST); before = again.got.size(); }
        run(end + 150);
        assertEquals(line(Interpret.OWNER).voiced(), again.voiced());
        assertFalse(ended);
    }

    @Test public void aConnectionThatSaysGoodbyeIsReplacedBetweenSentences() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 6);
        line(Interpret.OWNER).later(0, Interpret.News.LEAVING);
        run(end);
        assertEquals("not in the middle of a sentence", 2, google.size());
        run(end + 90);
        assertEquals(3, google.size());
        assertTrue(google.get(0).closed);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        assertFalse("and nobody sees it", phone.states.subList(1, phone.states.size()).contains(Interpret.State.CONNECTING));
    }
}
