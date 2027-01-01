package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/** Round 9: what Jarvis speaks back (clean text, short answers, Hindi/Telugu voices, waiting for the voice, calls). */
public class RoundNineSpeakTest {

    private static String src(String name) throws Exception {
        Path p = Paths.get("android/app/src/main/java/com/growthos/jarvis/" + name);
        if (!Files.exists(p)) p = Paths.get("src/main/java/com/growthos/jarvis/" + name);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test public void markdownSymbolsAreNotReadOut() {
        String said = SayClean.clean("**Sure Boss!** Here's the _plan_:\n\n# Steps\n- Open `WhatsApp`\n- Send the ~~old~~ message\n1. Done");
        assertFalse(said, said.contains("*"));
        assertFalse(said, said.contains("#"));
        assertFalse(said, said.contains("`"));
        assertFalse(said, said.contains("~"));
        assertFalse(said, said.contains("- "));
        assertTrue(said, said.startsWith("Sure Boss! Here's the plan:"));
        assertTrue(said, said.contains("Open WhatsApp. Send the old message. Done"));
    }

    @Test public void linksAndUrlsAreNotSpelledOut() {
        assertEquals("See the docs for more.", SayClean.clean("See the [docs](https://example.com/a/b?c=d) for more."));
        String said = SayClean.clean("Watch it at https://youtu.be/abc123 now");
        assertEquals("Watch it at a link now", said);
        assertEquals("Go to a link", SayClean.clean("Go to www.example.com"));
    }

    @Test public void codeBlocksAreLeftOut() {
        String said = SayClean.clean("Use this:\n```java\nint x = a * b; // #1\n```\nThat's it.");
        assertFalse(said, said.contains("int x"));
        assertTrue(said, said.contains("left out the code"));
        assertTrue(said, said.endsWith("That's it."));
    }

    @Test public void emojiAreDropped() {
        assertEquals("Done Boss! Have a good day.", SayClean.clean("Done Boss! 😀👍🏽 Have a good day. ☀️"));
        assertEquals("It's 25 degrees outside.", SayClean.clean("It's 25°C outside."));
        // Family emoji glued with zero-width joiners.
        assertEquals("Family", SayClean.clean("Family 👨‍👩‍👧"));
    }

    @Test public void indicLettersAndNumbersSurviveCleaning() {
        String hindi = "नमस्ते बॉस। ₹500 at 10:30.";
        assertEquals(hindi, SayClean.clean(hindi));
        String telugu = "నమస్కారం బాస్";
        assertEquals(telugu, SayClean.clean(telugu));
        assertEquals("file_name is 5", SayClean.clean("file_name is 5"));
    }

    @Test public void tablesBecomeSentences() {
        String said = SayClean.clean("| Day | Rain |\n|---|---|\n| Mon | Yes |");
        assertFalse(said, said.contains("|"));
        assertTrue(said, said.contains("Mon, Yes"));
    }

    @Test public void longScreenRepliesAreCutToThreeSentences() {
        String longReply = "First point here. Second point follows. Third point is this. Fourth point should not be read. "
                + "Fifth point neither, and it goes on for a while to make the answer really long for speaking aloud.";
        String a = SayClean.shorten(longReply, 3, 120, SayClean.REST_ON_SCREEN);
        assertEquals("First point here. Second point follows. Third point is this. The rest is on screen.", a);
        String screen = SayClean.forScreenReply(longReply + " " + longReply + " " + longReply);
        assertTrue(screen, screen.endsWith(SayClean.REST_ON_SCREEN));
        assertFalse(screen, screen.contains("Fourth"));
    }

    @Test public void shortRepliesStayWhole() {
        assertEquals("Okay Boss, torch on.", SayClean.forScreenReply("Okay Boss, torch on."));
        assertEquals("Okay Boss, torch on.", SayClean.forVoiceOnly("Okay Boss, torch on."));
        assertEquals("", SayClean.forVoiceOnly(null));
        assertEquals("", SayClean.shorten(null, 3, 100, "x"));
    }

    @Test public void oneHugeSentenceIsCutAtAWord() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 100; i++) b.append("word").append(i).append(' ');
        String cut = SayClean.shorten(b.toString(), 3, 100, SayClean.REST_TOO_LONG);
        assertTrue(cut, cut.length() < 140);
        assertTrue(cut, cut.endsWith(". " + SayClean.REST_TOO_LONG));
        assertFalse(cut, cut.matches(".*word\\d*[^\\d. ]\\..*"));
    }

    @Test public void voiceOnlyKeepsBriefingsUpTo900Chars() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 10; i++) b.append("Item ").append(i).append(" of your morning briefing is here. ");
        String brief = b.toString().trim();
        assertTrue(brief.length() < 900);
        assertEquals(brief, SayClean.forVoiceOnly(brief));
    }

    @Test public void scriptPicksTheVoiceLanguage() {
        assertEquals("hi", SayClean.scriptLanguage("आज मौसम अच्छा है"));
        assertEquals("te", SayClean.scriptLanguage("ఈరోజు వాతావరణం బాగుంది"));
        assertNull(SayClean.scriptLanguage("Aaj mausam accha hai Boss"));
        assertNull(SayClean.scriptLanguage("Hello Boss, it's 10:30"));
        assertNull(SayClean.scriptLanguage(null));
        // A Hindi word inside a long English answer stays with the English voice.
        assertNull(SayClean.scriptLanguage("The word for thanks is धन्यवाद in Hindi, used all over India every day"));
        assertEquals("hi-IN", SayClean.voiceTag("नमस्ते", "en-IN"));
        assertEquals("te-IN", SayClean.voiceTag("నమస్కారం", null));
        assertEquals("en-IN", SayClean.voiceTag("hello", " "));
        assertEquals("hi-IN", SayClean.voiceTag("namaste", "hi-IN"));
    }

    @Test public void missingVoiceIsExplained() {
        assertTrue(SayClean.noVoiceNote("te", true).contains("no Telugu voice"));
        assertTrue(SayClean.noVoiceNote("hi", false).contains("text-to-speech settings"));
    }

    @Test public void phoneVoiceWaitsForTtsInsteadOfDroppingTheFirstReply() throws Exception {
        String s = src("Speech.java");
        assertTrue(s.contains("READY_TRIES"));
        assertTrue(s.contains("postDelayed(() -> phoneVoice(text, gen, tries + 1, then)"));
        // stopTalking() cancels a reply that is still waiting for the voice.
        int stop = s.indexOf("void stopTalking()");
        assertTrue(s.indexOf("generation++", stop) > stop && s.indexOf("generation++", stop) < s.indexOf("JarvisVoice.stop()", stop));
    }

    @Test public void phoneVoiceCleansPicksLanguageAndSkipsCalls() throws Exception {
        String s = src("Speech.java");
        assertTrue(s.contains("useLanguage(SayClean.forVoiceOnly(Quoted.plain(text)))"));
        assertTrue(s.contains("ListenPolicy.inCall(PhoneSound.mode(s))"));
        assertTrue(s.contains("s.voices.applySavedVoice()")); // back to the owner's English voice afterwards
        String m = src("MyVoice.java");
        assertTrue(m.contains("SayClean.scriptLanguage(text) != null"));
        assertTrue(m.contains("generateWithCallback(said,"));
    }

    @Test public void inAppVoiceIsShortDucksMusicAndReportsOnlyTheLatestEnd() throws Exception {
        String s = src("SpeechBridge.java");
        assertTrue(s.contains("SayClean.forScreenReply(text)"));
        assertTrue(s.contains("AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK"));
        assertTrue(s.contains("abandonAudioFocusRequest"));
        assertTrue(s.contains("!id.equals(speakingId)"));
        assertTrue(s.contains("SayClean.voiceTag(said, lang)"));
        // A voice engine that failed to load is replaced on the next reply instead of every reply hanging.
        assertTrue(s.contains("ttsFailed = true"));
        assertTrue(s.indexOf("if (ttsFailed)") < s.indexOf("if (tts == null) {"));
    }

    @Test public void assistantRestartFailureIsNotSilent() throws Exception {
        String s = src("JarvisVoiceInteractionService.java");
        assertTrue(s.contains("!WakeWordService.start(this, null)"));
        assertTrue(s.contains("KeepAlive.showResume("));
        String r = src("VoiceRecordActivity.java");
        assertTrue(r.contains("rec.getState() != AudioRecord.STATE_INITIALIZED"));
    }

    @Test public void callsAreDetectedFromTheAudioMode() {
        assertTrue(ListenPolicy.inCall(ListenPolicy.MODE_IN_CALL));
        assertTrue(ListenPolicy.inCall(ListenPolicy.MODE_IN_COMMUNICATION));
        assertFalse(ListenPolicy.inCall(ListenPolicy.MODE_RINGTONE)); // the caller's name can still be announced
        assertFalse(ListenPolicy.inCall(ListenPolicy.MODE_NORMAL));
    }

    @Test public void hushWordsStopJarvisSilently() {
        for (String w : new String[]{"chup", "Chup karo", "chup ho jao", "chuup", "chup raho jarvis", "khamosh", "bas bas", "bas karo",
                "arre chup", "matladaku", "matladakandi", "shh", "please chup kar do", "bas chup"}) assertTrue(w, ReplyHush.isHush(w));
        for (String w : new String[]{"", null, "chup chap message bhejo", "bus stop", "open bas app", "stop the music", "chupinchu messages",
                "basket", "show me"}) assertFalse(String.valueOf(w), ReplyHush.isHush(w));
    }

    @Test public void conversationChecksHushBeforeAnythingElse() throws Exception {
        String c = src("Conversation.java");
        int hush = c.indexOf("ReplyHush.isHush(text)");
        assertTrue(hush > 0);
        assertTrue(hush < c.indexOf("s.lessons.command(text"));
        assertTrue(c.indexOf("s.speech.stopTalking()", hush) > hush);
    }

    @Test public void notesAreCleanAndAssistGestureNeverFailsSilently() throws Exception {
        assertTrue(src("WakeWordService.java").contains("w.tts.speak(SayClean.clean(text)"));
        String session = src("JarvisSessionService.java");
        assertTrue(session.contains("if (!WakeWordService.start(getContext(), WakeWordService.ACTION_LISTEN_NOW))"));
        assertTrue(session.contains("AssistantSetupActivity.class"));
    }

    // Review fixes.
    @Test public void multiplicationIsSpokenAsTimes() {
        assertEquals("3 times 4 = 12.", SayClean.clean("3 * 4 = 12."));
        assertEquals("So 12*5 is 60.", SayClean.clean("So 12*5 is 60.").replace(" times ", "*"));
        assertEquals("This is bold.", SayClean.clean("This is **bold**."));
    }

    @Test public void englishVoiceComesBackAfterAHindiReply() throws Exception {
        String s = src("Speech.java");
        int done = s.indexOf("void spokenPartDone");
        assertTrue(s.indexOf("restoreEnglish();", done) > done && s.indexOf("restoreEnglish();", done) < s.indexOf("speechFinished();", done));
        int stop = s.indexOf("void stopTalking");
        assertTrue(s.indexOf("restoreEnglish();", stop) < s.indexOf("void hush", stop));
    }
}
