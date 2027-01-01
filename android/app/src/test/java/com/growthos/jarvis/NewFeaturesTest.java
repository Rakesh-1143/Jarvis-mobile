package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NewFeaturesTest {
    @Test public void saysWhatIsNew() {
        assertEquals("moto14:newfeatures", VoiceCommand.parse("what's new in jarvis").target);
        assertEquals("moto14:newfeatures", VoiceCommand.parse("what are your new features").target);
        assertEquals("moto14:newfeatures", VoiceCommand.parse("kotha features enti").target);
        assertEquals("moto14:catchup", VoiceCommand.parse("what's new").target);
        assertNull(NewFeatures.parse("what's new with you"));
        // every example in the answer is something Jarvis understands
        for (String ex : new String[]{"what's my plan for today", "search who won the match", "postpone my alarm by 30 minutes", "cancel my 6 pm alarm", "what's on my calendar on friday", "am i free tomorrow at 5", "cancel my meeting on friday", "will it rain on sunday", "weather for the next 3 days", "skip 30 seconds", "go to 5 minutes",
                "play at 1.5 speed", "what's the time difference with london", "is it charging", "read the comments", "send this link to ravi", "stop navigation", "repu alarm cancel chey", "how do i change your voice", "when is the next full moon", "remind me every monday and thursday at 6 pm to go to the gym", "i kept my passport in the top drawer", "where is my swiggy order",
                "text dad at midnight happy birthday", "holi kab hai", "take a selfie in 3 seconds", "maggi timer", "when is sunset", "air quality", "weather this weekend", "how many days until diwali", "order biryani", "wifi is not working",
                "help me focus", "silence unknown callers", "turn on power touch", "remind me to drink water every hour", "order groceries", "how much data is left", "sabzi mangao", "i drank a glass of water", "move my 5 pm reminder to 6"}) {
            assertTrue(ex, VoiceCommand.parse(ex).type != VoiceCommand.Type.UNKNOWN);
        }
        // these are answered from the phone's facts, or the web and the AI
        assertEquals("The opposite of brave is cowardly.", WordFacts.answer("opposite of brave"));
        assertTrue(FactsTest.FACTS.find("how to make biryani", java.util.Calendar.getInstance()).words.contains("biryani masala"));
        assertEquals(Questions.NEEDED, Questions.fresh("who won the match yesterday"));
        // and these are live
        assertEquals(Boolean.TRUE, Eyes.command("open your eyes", false, true));
        assertTrue(TypingWords.starts("start typing"));
        assertEquals(Boolean.TRUE, LiveMode.command("start live mode"));
        assertTrue(InterpretWords.start("translate live between Telugu and Hindi", "te", "hi") != null);
        assertTrue("short enough to listen to: " + NewFeatures.WORDS.length(), NewFeatures.WORDS.length() < 800);
    }
}
