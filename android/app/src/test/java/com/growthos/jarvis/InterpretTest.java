package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** The live translator when all is well: who is heard, who hears what, and when ({@link InterpretTroubleTest}: when it isn't). */
public class InterpretTest extends InterpretRoom {
    @Test public void piecesOfWords() {
        assertEquals("Where is the station?", Interpret.join(Interpret.join("Where is the", " stat", false), "ion?", false));
        assertEquals("a new sentence comes without a space", "How are you? Where is the station?", Interpret.join("How are you?", "Where is the station?", false));
        assertEquals("आप कैसे हैं? स्टेशन कहाँ है?", Interpret.join("आप कैसे हैं?", "स्टेशन कहाँ है?", false));
        assertEquals("also without a full stop", "okay stop translating", Interpret.join("okay", "stop translating", true));
        assertEquals("3.5 kilometres", Interpret.join("3.", "5 kilometres", false));
        assertEquals("It is late.", Interpret.join("It is late", ".", true));
        assertEquals("the whole text again", "What time is it", Interpret.join("What time", "What time is it", false));
        assertEquals("", Interpret.join("", "", true));
    }

    /** The line for the list in Jarvis setup: what an owner can tell when something is wrong. */
    @Test public void itTellsHowItWent() throws Exception {
        begin(false);
        run(20);
        assertEquals("nobody spoke", "", talk.report());
        run(say("speech_time", TELUGU) + 90);
        assertTrue(talk.report(), talk.report().matches("1 said, 1 translated, spoken after [12]\\.\\d s, 2 connections"));
        mutes = 1;
        line(Interpret.OTHER).news.add(new Object[]{now, 0, Interpret.News.lost(LiveHearing.Why.DROPPED)});
        run(say("speech_hello", TELUGU) + 260);
        assertTrue(talk.report(), talk.report().matches("2 said, 2 translated, spoken after \\d+\\.\\d s, 4 connections, 1 without a translation"));
    }

    @Test public void eachReadsAndHearsTheOtherInTheirOwnLanguage() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end);
        assertEquals("the words show while the owner still speaks", TELUGU, phone.owner);
        assertTrue("translated, too: " + phone.other, HINDI.startsWith(phone.other) && !phone.other.isEmpty());
        assertEquals("the voice waits: the microphone would hear it", 0, speaker.all);
        run(end + 40);
        assertTrue("spoken once the owner paused, " + (speaker.began - end) * 80 + " ms later", speaker.began > end - 4 && speaker.began < end + 18);
        speaker.said("all of it, once", 800);
        run(end + 70);
        end = say("speech_amma", HINDI);
        run(end + 80);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        speaker.said("both", 1600);
        assertEquals("one connection for each language", 2, google.size());
        for (Google g : google) assertTrue("both hear both people", g.voiced() > 15);
        assertEquals(Interpret.State.CONNECTING, phone.states.get(0));
        assertTrue(phone.states.toString(), phone.states.containsAll(Arrays.asList(Interpret.State.LISTENING, Interpret.State.HEARING, Interpret.State.SPEAKING)));
        assertEquals("one paragraph each", 2, phone.paragraphs);
    }

    /** The fault that made it deaf: the service's endless silence was taken for the phone's own voice. */
    @Test public void theServicesSilenceIsNoVoice() throws Exception {
        begin(false);
        run(150);
        assertTrue("the service sends sound all the time: " + line(Interpret.OWNER).sent, line(Interpret.OWNER).sent > 40);
        assertEquals(Arrays.asList(Interpret.State.CONNECTING, Interpret.State.LISTENING), phone.states);
        assertEquals("nothing of it is played", 0, speaker.all);
        for (int i = 0; i < 4; i++) {
            int end = say(i % 2 == 0 ? "speech_time" : "speech_amma", i % 2 == 0 ? TELUGU : HINDI);
            run(end + 60);
            assertEquals("sentence " + i, i + 1, speaker.voices.size());
            assertEquals("it listens again", Interpret.State.LISTENING, phone.state());
        }
        run(now + 40);
        assertEquals(4, phone.paragraphs);
    }

    @Test public void itNeverTranslatesItsOwnVoice() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        while (speaker.began < 0) step();
        int before = line(Interpret.OWNER).got.size();
        while (speaker.playing()) step();
        run(now + 6);
        List<Integer> during = line(Interpret.OWNER).got.subList(before, line(Interpret.OWNER).got.size());
        assertFalse("the loudspeaker's voice doesn't go out", during.contains(1));
        run(end + 90);
        assertEquals("and isn't translated back", 1, phone.paragraphs);
    }

    @Test public void withEarphonesTheVoiceComesWhileTheySpeak() throws Exception {
        earphones = true;
        begin(false);
        run(12);
        int end = say("speech_youtube", HINDI);
        run(end);
        assertTrue("spoken before they stopped", speaker.began > 0 && speaker.began < end - 5);
        assertTrue("and they are heard on meanwhile", line(Interpret.OWNER).voiced() > 10);
    }

    @Test public void onlyShown() throws Exception {
        aloud = false;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals("no voice", 0, speaker.all);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** The voice goes on arriving for seconds after the tap: none of it is said, but the next sentence is. */
    @Test public void aTapSilencesTheVoiceAndTheNextOneIsSpoken() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        while (speaker.began < 0) step();
        line(Interpret.OTHER).voice.addAll(Arrays.asList(tone(240), tone(240), tone(240), tone(240), tone(240), tone(240)));
        talk.hush();
        step();
        assertFalse(speaker.playing());
        long before = speaker.all;
        run(end + 90);
        assertEquals("the rest of it isn't said either", before, speaker.all);
        assertEquals(1, speaker.stops);
        assertEquals("the words stay", 1, phone.paragraphs);
        speaker.began = -1;
        end = say("speech_amma", HINDI);
        run(end + 40);
        assertTrue("the next one is spoken again", speaker.began > 0);
    }

    /** Google translates only while it gets sound, seconds behind the speaker: silence goes out until it is done. */
    @Test public void theEndOfASlowTranslationComes() throws Exception {
        lag = 60;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 20);
        assertEquals("they see that it works on it", Interpret.State.TRANSLATING, phone.state());
        run(end + 110);
        speaker.said("all of it", 800);
        assertEquals(Arrays.asList(ONE), phone.shown);
        for (Google g : google) {
            assertEquals("told once that nobody speaks any more", 1, g.finished);
            assertFalse("the room isn't heard for longer than two seconds after the voice", g.got.subList(g.got.lastIndexOf(1) + Interpret.AFTER + 1, g.got.size()).contains(0));
        }
        int got = google.get(0).got.size();
        run(end + 300);
        assertEquals("then nothing goes out", got, google.get(0).got.size());
    }

    @Test public void nothingGoesOutWhileNobodySpeaks() throws Exception {
        begin(false);
        run(400);
        assertEquals("a quiet room", 0, line(Interpret.OWNER).got.size());
        int end = say("speech_time", TELUGU);
        run(end + 200);
        Google g = line(Interpret.OWNER);
        long real = g.got.stream().filter(v -> v >= 0).count();
        assertTrue("only the sentence, half a second before it and two seconds after it: " + real, real < VoiceLevelTest.clip("speech_time").length / CHUNK + 6 + 27);
    }

    /** An open connection costs internet the whole time. After a quiet minute there is none, until someone speaks. */
    @Test public void itRestsAfterAQuietMinute() throws Exception {
        begin(false);
        run(700);
        assertFalse(google.get(0).closed || google.get(1).closed);
        run(800);
        assertTrue(google.get(0).closed && google.get(1).closed);
        run(2000);
        assertEquals("and no new one", 2, google.size());
        assertEquals("it still listens", Interpret.State.LISTENING, phone.state());
        connects = 12;
        int end = say("speech_time", TELUGU);
        run(end - 2);
        assertEquals(4, google.size());
        run(end + 90);
        assertEquals("the sentence that woke it isn't lost", Arrays.asList(ONE), phone.shown);
        speaker.said("nor its voice", 800);
        assertFalse("nobody sees the new connections", phone.states.subList(1, phone.states.size()).contains(Interpret.State.CONNECTING));
    }

    /** The translation stops half way for some seconds: it is waited for. */
    @Test public void theRestOfATranslationThatPauses() throws Exception {
        mutes = 2;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 14);
        Google other = line(Interpret.OTHER);
        other.driven(1, Interpret.News.said("आप"));
        other.driven(1, Interpret.News.sound(tone(480)));
        other.driven(end - now + 70, Interpret.News.said(" कैसे हैं?"));
        other.driven(end - now + 70, Interpret.News.sound(tone(480)));
        run(end + 120);
        assertEquals(Arrays.asList(ONE), phone.shown);
        assertTrue("both parts: " + speaker.voices, speaker.all >= 960 * 48 && speaker.voices.size() == 2);
        // most of it is here, and only the last word comes late
        end = say("speech_time", TELUGU);
        run(now + 14);
        other.driven(1, Interpret.News.said("आप कैसे"));
        other.driven(end - now + 40, Interpret.News.said(" हैं?"));
        run(end + 120);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
        assertEquals(2, google.size());
    }

    /** An answer that comes the moment the translation has been said is the other person's: a paragraph of its own. */
    @Test public void aQuickAnswerIsANewParagraph() throws Exception {
        begin(true);
        int end = say("speech_time", TELUGU);
        run(end);
        while (speaker.all < 800 * 48 || speaker.playing()) step();
        run(now + 7);
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
    }

    @Test public void oneConnectionFromTheStart() throws Exception {
        begin(true);
        assertEquals(1, google.size());
        int end = say("speech_time", TELUGU);
        run(end + 90);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** The voice model didn't notice the pause: it is told again. */
    @Test public void theVoiceModelIsToldTwice() throws Exception {
        mutes = 1;
        begin(true);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 20);
        assertEquals(1, line(Interpret.BOTH).finished);
        run(end + 50);
        assertEquals(2, line(Interpret.BOTH).finished);
        assertEquals("a second of silence", 12, line(Interpret.BOTH).got.stream().filter(v -> v == -1).count());
    }

    @Test public void stopTranslatingEndsIt() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", "Okay, stop translating");
        run(end + 40);
        assertTrue(ended && talk.stopped());
        assertNull(talk.why());
        assertEquals("nothing more is said", 0, speaker.all);
    }

    @Test public void theScreenIsClosed() throws Exception {
        begin(false);
        run(30);
        phone.goOn = false;
        run(60);
        assertTrue(ended);
        assertFalse(talk.stopped());
        assertNull(talk.why());
        for (Google g : google) assertTrue(g.closed);
    }

    @Test public void someoneWhoSpeaksOnAndOnGetsParagraphs() throws Exception {
        aloud = false;
        begin(false);
        run(12);
        Google g = line(Interpret.OWNER);
        g.mute = line(Interpret.OTHER).mute = true;
        for (int i = 0; i < 12; i++) { say("speech_youtube", ""); g.later(0, Interpret.News.heard(i + " यह एक लंबा वाक्य है। ", "hi")); g.later(1, Interpret.News.said(i + " ఇది ఒక పొడవైన వాక్యం, ఇంకా కొనసాగుతూనే ఉంది. ")); run(now + 22); }
        assertTrue("paragraphs: " + phone.paragraphs, phone.paragraphs >= 2);
        for (String p : phone.shown) assertTrue(p.length() + " letters", p.length() < 3 * Interpret.LONG);
    }

    /** The owner mixes in English words: their own side "translates" those. They don't hear their own sentence again. */
    @Test public void mixedWordsArentSaidBackToTheSpeaker() throws Exception {
        begin(false);
        run(12);
        Google own = line(Interpret.OWNER), other = line(Interpret.OTHER);
        int end = say("speech_time", "");
        run(now + 10);
        for (Google g : new Google[]{own, other}) g.later(0, Interpret.News.heard("ఈ meeting ఎప్పుడు?", "te"));
        own.later(1, Interpret.News.said("ఈ సమావేశం ఎప్పుడు?"));
        own.later(1, Interpret.News.sound(tone(480)));
        other.later(1, Interpret.News.said("यह मीटिंग कब है?"));
        other.later(1, Interpret.News.sound(tone(720)));
        run(end + 90);
        speaker.said("only the other person's voice", 720);
        assertEquals(Arrays.asList("ఈ meeting ఎప్పుడు? | यह मीटिंग कब है?"), phone.shown);
    }

    /** A bit of a sentence can come back in the language it was spoken in, as sound without words: it isn't said. */
    @Test public void anEchoOfTheSpeakerIsntSaid() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(now + 14);
        line(Interpret.OWNER).later(0, Interpret.News.sound(tone(480)));
        run(end + 90);
        speaker.said("only the translation", 800);
    }

    /** A third language, which neither speaks: both need it, one after the other and never mixed. */
    @Test public void aThirdLanguageIsSaidToBoth() throws Exception {
        begin(false);
        run(12);
        Google own = line(Interpret.OWNER), other = line(Interpret.OTHER);
        int end = say("speech_time", "");
        run(now + 10);
        for (Google g : new Google[]{own, other}) g.later(0, Interpret.News.heard("The train is late.", "en"));
        own.later(1, Interpret.News.said(TELUGU));
        own.later(1, Interpret.News.sound(tone(480)));
        other.later(1, Interpret.News.said(HINDI));
        other.later(1, Interpret.News.sound(tone(960)));
        run(end + 90);
        speaker.said("the other person's and the owner's", 960 + 480);
        assertEquals(Arrays.asList(ONE), phone.shown);
    }

    /** The translation came, but never what was said: each still reads it, and the next sentence is a new paragraph. */
    @Test public void aTranslationWithoutTheWordsItCameFrom() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", "");
        run(now + 10);
        line(Interpret.OTHER).later(1, Interpret.News.said(HINDI));
        line(Interpret.OTHER).later(1, Interpret.News.sound(tone(480)));
        run(end + 90);
        assertEquals(Arrays.asList(HINDI + " | " + HINDI), phone.shown);
        speaker.said("it is said", 480);
    }

    /** The person opposite is far from the phone, and nothing is said aloud: no voice of the phone separates the two. */
    @Test public void aQuietAnswerIsHeardAfterALoudSentence() throws Exception {
        aloud = false;
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        run(end + 20);
        int before = (int) line(Interpret.OWNER).voiced();
        end = say("speech_amma", HINDI, 0.05);
        run(end + 90);
        assertTrue("heard, 26 dB quieter", line(Interpret.OWNER).got.size() > 0 && line(Interpret.OWNER).voiced() > before + 10);
        assertEquals("each has a paragraph", Arrays.asList(ONE, ONE), phone.shown);
    }

    /** In a loud place the translation is said in the first lull, or at last without one: it doesn't wait for a silence that never comes. */
    @Test public void aLoudPlace() throws Exception {
        int[] most = {55, 200};
        for (int loud = 0; loud < 2; loud++) {
            speaker.began = -1;
            voices.clear();
            voiceIs = loud == 0 ? 900 : 2400;
            begin(false);
            run(now + 60);
            short[] street = new short[CHUNK * 500];
            for (int i = 0; i < street.length; i++) street[i] = (short) (random.nextGaussian() * (loud == 0 ? 400 : 1300) * (1 + Math.sin(i / 9000.0)));
            voices.add(new Object[]{now + 1, street, ""});
            run(now + 60);
            int end = say("speech_youtube", TELUGU);
            run(end + most[loud]);
            assertTrue("street " + loud + ": not said", speaker.began > 0);
        }
    }

    /** The phone's speaker never says that it is done: nobody would be heard any more. */
    @Test public void aSpeakerThatHangsDoesntMakeItDeaf() throws Exception {
        begin(false);
        run(12);
        int end = say("speech_time", TELUGU);
        while (speaker.began < 0) step();
        speaker.hangs = true;
        run(end + 120);
        assertEquals(1, speaker.stops);
        assertEquals(Interpret.State.LISTENING, phone.state());
        end = say("speech_amma", HINDI);
        run(end + 90);
        assertEquals(Arrays.asList(ONE, ONE), phone.shown);
    }
}
