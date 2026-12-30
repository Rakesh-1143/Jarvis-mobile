package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** A known command heard slightly wrong is matched on the phone; other sentences still go to the AI; risky ones never run alone. */
public class NearCommandTest {
    private static final List<String> APPS = Arrays.asList("YouTube", "WhatsApp", "Instagram", "Spotify", "Gmail", "Play Store", "Camera",
            "Settings", "Chrome", "Google Maps", "Calculator");
    private static final List<String> PEOPLE = Arrays.asList("Ravi", "Amma", "Priya Sharma", "Rahul");
    private static final List<CommandCatalog.Entry> CATALOG = CommandCatalog.all(APPS, PEOPLE);

    private static NearCommand.Match near(String heard) { return NearCommand.best(Collections.singletonList(heard), CATALOG, false); }

    private static void matches(String heard, String meant) {
        NearCommand.Match m = near(heard);
        assertNotNull("'" + heard + "' should be taken for '" + meant + "'", m);
        assertEquals(heard, meant, m.phrase);
    }

    private static void noMatch(String heard) {
        NearCommand.Match m = near(heard);
        assertNull("'" + heard + "' must go to the AI, not " + m, m);
    }

    @Test public void theOwnersMishearingsFromThePhone() {
        matches("one is the date today", "what is the date today");
        matches("turn of the torch", "turn off the torch");
        matches("open you tube", "open youtube");
    }

    @Test public void questionWordsHeardWrong() {
        matches("wat is the time", "what is the time");
        matches("vat is the time", "what is the time");
        matches("one time is it", "what time is it");
        matches("what the time", "what is the time");
        matches("what is the date to day", "what is the date today");
        matches("what is the wether", "what is the weather");
    }

    @Test public void onAndOffHeardWrong() {
        matches("turn on the tourch", "turn on the torch");
        matches("turn on the touch", "turn on the torch");
        matches("turn of wifi", "turn off wifi");
        matches("turn of the wifi", "turn off wifi");
        matches("turn on why fi", "turn on wifi");
        matches("turn on blue tooth", "turn on bluetooth");
        matches("turn of do not disturb", "turn off do not disturb");
        matches("turn on the flash light", "turn on the flashlight");
        matches("turn on hot spot", "turn on hotspot");
        matches("turn of mobile data", "turn off mobile data");
        matches("turn on airplane mod", "turn on airplane mode");
    }

    @Test public void volumeScreenAndMovingAround() {
        matches("valume up", "volume up");
        matches("wolume down", "volume down");
        matches("increase the valume", "increase the volume");
        matches("decrees the volume", "decrease the volume");
        matches("brightnes up", "brightness up");
        matches("scroll dawn", "scroll down");
        matches("school down", "scroll down");
        matches("go bak", "go back");
        matches("go hom", "go home");
        matches("take a screen shot", "take a screenshot");
        matches("lock the fone", "lock the phone");
        matches("read my notification", "read my notifications");
    }

    @Test public void batteryHeardWrong() {
        matches("what is the battry level", "what is the battery level");
        matches("how much battry is left", "how much battery is left");
    }

    @Test public void appNamesHeardWrong() {
        matches("open whats app", "open whatsapp");
        matches("open insta gram", "open instagram");
        matches("open spotifi", "open spotify");
        matches("open g mail", "open gmail");
        matches("open playstore", "open play store");
        matches("open google map", "open google maps");
        matches("open crome", "open chrome");
    }

    @Test public void contactNamesHeardWrong() {
        matches("call ravee", "call ravi");
        matches("mesage ravi", "message ravi");
    }

    @Test public void aLaterGuessCanBeTheOneThatFits() {
        NearCommand.Match m = NearCommand.best(Arrays.asList("what is the capital of france", "turn of the torch"), CATALOG, false);
        assertNotNull(m);
        assertEquals("turn off the torch", m.phrase);
    }

    @Test public void questionsAndTalkStillGoToTheAi() {
        noMatch("what is the capital of france");
        noMatch("tell me a joke");
        noMatch("who is the prime minister of india");
        noMatch("what is the rate today"); // gold rate, not the date
        noMatch("what is the date tomorrow"); // never today's date for tomorrow
        noMatch("turn on the tv in the hall");
        noMatch("turn on the light");
        noMatch("turn on the fan");
        noMatch("play some music");
        noMatch("how are you");
        noMatch("what is the time in london");
        noMatch("what is the weather in delhi");
        noMatch("remind me to buy milk");
        noMatch("write a poem about rain");
        noMatch("open the door");
        noMatch("what is the name of this song");
        noMatch("what is the game score");
        noMatch("call me later");
        noMatch("send a message");
        noMatch("what is the meaning of life");
        noMatch("go to the market");
    }

    @Test public void oneWordIsNeverEnough() {
        noMatch("text");
        noMatch("mood");
        noMatch("");
        assertNull(NearCommand.best(null, CATALOG, false));
    }

    @Test public void conversationModeAsksForACloserFit() {
        assertNotNull(NearCommand.best(Collections.singletonList("turn of the torch"), CATALOG, true));
        assertNull(NearCommand.best(Collections.singletonList("turn of the wifi"), CATALOG, true)); // 0.83: fine when asked, not over the room
    }

    @Test public void aCloseCallBetweenTwoCommandsIsNoMatch() {
        // two apps that sound alike: neither is guessed
        List<CommandCatalog.Entry> two = Arrays.asList(new CommandCatalog.Entry("open maps", "open|maps"), new CommandCatalog.Entry("open mops", "open|mops"));
        assertNull(NearCommand.best(Collections.singletonList("open maaps"), two, false));
        // the same two wordings of one command are no contest
        List<CommandCatalog.Entry> same = Arrays.asList(new CommandCatalog.Entry("turn off the torch", "torch|off"), new CommandCatalog.Entry("turn off the flashlight", "torch|off"));
        assertNotNull(NearCommand.best(Collections.singletonList("turn of the torch"), same, false));
        noMatch("turn the torch"); // on or off? a missing real word is never filled in
    }

    @Test public void callsAndMessagesNeverRunAlone() {
        for (String p : new String[]{"call ravi", "message ravi", "call priya sharma", "message amma"}) {
            VoiceCommand c = VoiceCommand.parse(p);
            assertFalse(p + " must be asked first", NearCommand.runsAlone(p, c));
        }
        assertFalse(NearCommand.runsAlone("send hi to ravi", VoiceCommand.parse("send hi to ravi")));
        assertFalse(NearCommand.runsAlone("delete all notes", VoiceCommand.parse("delete all notes")));
        assertFalse(NearCommand.runsAlone("type hello", VoiceCommand.parse("type hello")));
        assertFalse(NearCommand.runsAlone("clear notifications", VoiceCommand.parse("clear notifications")));
        assertFalse(NearCommand.runsAlone("open the payment page", new VoiceCommand(VoiceCommand.Type.OPEN_APP, "the payment page")));
        assertFalse(NearCommand.runsAlone("x", null));
        assertTrue("risky words heard are checked too", AgentRules.sensitive("post the video") && AgentRules.sensitive("delete the torch"));
    }

    @Test public void aRiskyWordInAnyGuessStopsARunAlone() {
        // "post the video" heard first, "pause the video" only as a lower guess: never paused on its own
        List<String> guesses = Arrays.asList("post the video", "pause the video");
        NearCommand.Match m = NearCommand.best(guesses, CATALOG, false);
        assertNotNull(m);
        assertEquals("pause the video", m.heard);
        assertFalse("the matched guess itself is harmless", AgentRules.sensitive(m.heard));
        assertTrue(NearCommand.anySensitive(guesses));
        assertFalse(NearCommand.anySensitive(Arrays.asList("turn of the torch", "turn off the torch")));
        assertFalse(NearCommand.anySensitive(null));
    }

    @Test public void theMatchedCallIsAnAskNotARun() {
        NearCommand.Match m = near("call ravee");
        assertNotNull(m);
        assertFalse(NearCommand.runsAlone(m.phrase, VoiceCommand.parse(m.phrase)));
    }

    @Test public void everyFixedWordingIsReadByTheParserAndMostRunAlone() {
        assertEquals("every fixed wording must parse", CommandCatalog.FIXED.length, CommandCatalog.fixed().size());
        for (CommandCatalog.Entry e : CommandCatalog.fixed()) {
            VoiceCommand c = VoiceCommand.parse(e.phrase);
            assertFalse(e.phrase, c.type == VoiceCommand.Type.UNKNOWN);
            boolean cutsOff = e.phrase.matches(".*\\b(?:airplane|aeroplane|flight|mobile data|data|hotspot|location|gps)\\b.*"); // these ask first
            assertTrue(e.phrase + " is a harmless command", cutsOff != NearCommand.runsAlone(e.phrase, c));
            assertTrue(e.phrase + " has two words or more", e.words.size() >= 2);
        }
    }

    @Test public void matchedWordingsRunAsTheRightCommand() {
        assertEquals(VoiceCommand.Type.DATE, VoiceCommand.parse(near("one is the date today").phrase).type);
        VoiceCommand t = VoiceCommand.parse(near("turn of the torch").phrase);
        assertEquals(VoiceCommand.Type.TORCH, t.type);
        assertEquals("off", t.target);
        VoiceCommand y = VoiceCommand.parse(near("open you tube").phrase);
        assertEquals(VoiceCommand.Type.OPEN_APP, y.type);
    }

    @Test public void hintsForTheRecognizerAreShortAndHaveNoRepeats() {
        List<String> hints = CommandCatalog.hints(APPS, PEOPLE);
        assertTrue(hints.contains("what is the time"));
        assertTrue(hints.contains("youtube"));
        assertFalse(hints.contains("ravi")); // contact names never go to the recognizer
        assertTrue(hints.size() <= CommandCatalog.HINT_FIXED + CommandCatalog.HINT_APPS);
        assertEquals(hints.size(), new java.util.HashSet<>(hints).size());
        assertTrue(CommandCatalog.hints(null, null).size() > 0);
    }

    @Test public void soundKeysForIndianEnglish() {
        assertEquals(SoundsLike.key("wifi"), SoundsLike.key("vifi"));
        assertEquals(SoundsLike.key("phone"), SoundsLike.key("fone"));
        assertEquals(SoundsLike.key("weather"), SoundsLike.key("wether"));
        assertEquals(SoundsLike.key("down"), SoundsLike.key("dawn"));
        assertEquals(SoundsLike.key("chrome"), SoundsLike.key("crome"));
        assertEquals(SoundsLike.key("notification"), SoundsLike.key("notifications"));
        assertFalse(SoundsLike.key("on").equals(SoundsLike.key("off")));
        assertFalse(SoundsLike.key("date").equals(SoundsLike.key("rate")));
        assertEquals("", SoundsLike.key(""));
        assertEquals("15", SoundsLike.key("15"));
        assertTrue(SoundsLike.sim("of", "off") >= SoundsLike.SOFT);
        assertTrue(SoundsLike.sim("on", "off") < SoundsLike.SOFT);
        assertEquals(Arrays.asList("what", "is", "the", "time"), SoundsLike.words("What's the time?"));
        assertEquals(Arrays.asList("turn", "on", "wifi"), SoundsLike.words("turn on wi-fi"));
    }

    @Test public void theHookIsOneLineBeforeTheAiAndTheHintsAreGuarded() throws Exception {
        String runner = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/CommandRunner.java")), StandardCharsets.UTF_8);
        int hook = runner.indexOf("NearCommand.take(");
        assertTrue(hook > 0);
        assertTrue("before the AI for an unknown sentence", hook < runner.indexOf("if (asHeard.askBrain) { brain("));
        String near = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/NearCommand.java")), StandardCharsets.UTF_8);
        assertTrue(near.contains("Build.VERSION.SDK_INT < 33"));
        assertTrue("a risky word in what was heard never runs a near match", near.contains("anySensitive(tried) && runsAlone("));
        assertFalse("contact names are never read for hints", near.substring(near.indexOf("static void bias(")).contains("people.labels()"));
        String rec = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/PhoneRecognizer.java")), StandardCharsets.UTF_8);
        assertTrue(rec.contains("NearCommand.bias(s, i)"));
    }

    @Test public void aGuessNeverCutsThePhoneOffAlone() {
        assertFalse(NearCommand.runsAlone("turn on airplane mode", VoiceCommand.parse("turn on airplane mode")));
        assertFalse(NearCommand.runsAlone("turn off mobile data", VoiceCommand.parse("turn off mobile data")));
        assertFalse(NearCommand.runsAlone("turn on hotspot", VoiceCommand.parse("turn on hotspot")));
        assertTrue(NearCommand.runsAlone("turn on wifi", VoiceCommand.parse("turn on wifi")));
    }
}
