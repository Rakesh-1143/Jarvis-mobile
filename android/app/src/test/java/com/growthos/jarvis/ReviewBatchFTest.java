package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Review of batch F: Devanagari edge cases, "in <place>" searches, answers to "who?", and the parent retry. */
public class ReviewBatchFTest {

    @Test
    public void invisibleJoinersDoNotChangeWhoIsCalled() {
        // A zero-width joiner or non-joiner inside "मम्मी" made it "mammi" plus an invisible letter: a contact nobody has.
        assertEquals("mummy ko call karo", HindiScript.latin("मम्मी\u200D को कॉल करो"));
        assertEquals("mummy ko call karo", HindiScript.latin("मम्मी\u200C को कॉल करो"));
        VoiceCommand c = VoiceCommand.parse("मम्मी\u200D को कॉल करो");
        assertEquals(VoiceCommand.Type.CALL, c.type);
        assertEquals("mummy", c.target);
    }

    @Test
    public void lettersWithADotReadTheSameEitherWay() {
        // "पढ़ो" with ढ़ as one character (U+095D) or as ढ and a dot: both are "padho".
        assertEquals("padho", HindiScript.latin("\u092A\u095D\u094B"));
        assertEquals("padho", HindiScript.latin("\u092A\u0922\u093C\u094B"));
        assertEquals("zyada", HindiScript.latin("\u095B\u094D\u092F\u093E\u0926\u093E"));
    }

    @Test
    public void aNumberStuckToAWordStaysInFront() {
        // "५बजे" was "baje5", so the reminder lost its time.
        assertEquals("kal 5 baje", HindiScript.latin("कल ५बजे"));
        assertEquals("kal 5 baje", HindiScript.latin("कल 5बजे"));
        assertEquals("wifi band karo", HindiScript.latin("wifiबंद करो"));
        VoiceCommand r = VoiceCommand.parse("कल ५बजे याद दिलाना दवाई लेनी है");
        assertEquals(VoiceCommand.Type.REMINDER_PLAN, r.type);
        assertEquals(VoiceCommand.parse("कल ५ बजे याद दिलाना दवाई लेनी है").target, r.target);
        // The message keeps the owner's own writing.
        assertEquals("५बजे आऊंगा", VoiceCommand.parse("मम्मी को मैसेज करो ५बजे आऊंगा").message);
        // Other letters inside a word stay where they are.
        assertEquals("bay-bay", HindiScript.word("बाय-बाय"));
    }

    @Test
    public void aMessageKeepsItsOwnPunctuationAndNumbers() {
        assertEquals("मैंने 1,500 रुपये भेज दिए", VoiceCommand.parse("पापा को बोलो मैंने 1,500 रुपये भेज दिए").message);
        assertEquals("ठीक है, कल मिलते हैं", VoiceCommand.parse("पापा को बोलो ठीक है, कल मिलते हैं").message);
        assertEquals("मैं लेट हूँ", VoiceCommand.parse("पापा को बोलो मैं लेट हूँ").message);
        assertEquals("मैं ९ बजे आऊंगा", VoiceCommand.parse("मम्मी को मैसेज करो कि मैं ९ बजे आऊंगा").message);
    }

    @Test
    public void aPlaceOrLanguageIsNeverALooselyMatchedApp() {
        List<AppMatcher.App> before = SearchPlace.installed;
        try {
            SearchPlace.installed = Arrays.asList(new AppMatcher.App("Delhi Metro Rail", "com.dmrc"), new AppMatcher.App("Hindi Keyboard", "com.hk"),
                    new AppMatcher.App("Telugu Calendar", "com.tc"), new AppMatcher.App("JioCinema", "com.jio.media.ondemand"),
                    new AppMatcher.App("Meesho", "com.meesho.supply"));
            VoiceCommand c = VoiceCommand.parse("search weather in delhi");
            assertEquals("", c.target);
            assertEquals("weather in delhi", c.message);
            assertEquals("", VoiceCommand.parse("search songs in hindi").target);
            assertEquals("", VoiceCommand.parse("search news in telugu").target);
            // An installed app said by its whole name is still the app.
            assertEquals("meesho", VoiceCommand.parse("search sarees in meesho").target);
            assertEquals("jio cinema", VoiceCommand.parse("search movies in jio cinema").target);
        } finally {
            SearchPlace.installed = before;
        }
    }

    @Test
    public void noToWhoGetsTheLocationSendsNothing() {
        for (String no : new String[]{"nahin", "mat bhejo", "koi nahi", "kisi ko nahi", "nobody", "none", "wait", "dont", "chhodo", "call rahul", "open whatsapp"}) {
            assertNull(no, AskMissing.complete(AskMissing.Kind.LOCATION, no));
        }
        assertEquals("send my location to papa", AskMissing.complete(AskMissing.Kind.LOCATION, "papa"));
        assertEquals("send my location to papa", AskMissing.complete(AskMissing.Kind.LOCATION, "to papa"));
        assertEquals("send my location to ravi kumar", AskMissing.complete(AskMissing.Kind.LOCATION, "ravi kumar"));
    }

    @Test
    public void noToWhatToWriteTakesNoNote() {
        for (String no : new String[]{"nahin", "kuch nahi", "mat likho", "chhodo"}) assertNull(no, AskMissing.complete(AskMissing.Kind.NOTE, no));
        assertEquals("take a note buy milk", AskMissing.complete(AskMissing.Kind.NOTE, "buy milk"));
        assertEquals("take a note don't forget the milk", AskMissing.complete(AskMissing.Kind.NOTE, "don't forget the milk"));
    }

    @Test
    public void theLargerButtonIsNotPressedWhenASecondPressHarms() {
        assertFalse(TapRetry.parentSafe("Like", false));
        assertFalse(TapRetry.parentSafe("Add to cart", false));
        assertFalse(TapRetry.parentSafe("Follow", false));
        assertFalse(TapRetry.parentSafe("Send", false));
        assertFalse(TapRetry.parentSafe("Settings row", true));
        assertTrue(TapRetry.parentSafe("Ravi Kumar, last seen today", false));
        assertTrue(TapRetry.parentSafe("", false));
    }

    @Test
    public void myPersonWithAFeelingWordAtTheEnd() {
        VoiceCommand c = VoiceCommand.parse("mere papa ko phone karo abhi");
        assertEquals(VoiceCommand.Type.CALL, c.type);
        assertEquals("papa", c.target);
    }
}
