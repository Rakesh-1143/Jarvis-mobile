package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Review of batch J: comma name lists that ate the message's first word or its time, and doubtful yeses. */
public class ReviewBatchJTest {

    @Test public void aMessageWordIsNeverTakenAsTheLastName() {
        String[] said = {"message mom, dad, dinner is ready", "text mom, dad, reached home safely", "message rahul, priya, meeting is at 5",
                "text mom, dad, coming home late", "tell mom, dad, love you", "text rahul, priya, running late", "message rahul, priya, see you"};
        for (String s : said) {
            VoiceCommand v = VoiceCommand.parse(s);
            if (v.type != VoiceCommand.Type.SEND_MESSAGE) continue; // not read as a message at all: nothing is sent
            List<String> names = Recipients.split(v.target);
            assertTrue(s + " -> " + names, names.size() < 3);
        }
    }

    @Test public void listsThatPlainlyEndStillWork() {
        assertEquals("rahul and priya and amit", VoiceCommand.parse("message rahul, priya, amit i'm late").target);
        assertEquals("rohit and amit and ravi", VoiceCommand.parse("text rohit, amit, ravi i am waiting outside").target);
        assertEquals("mom and dad and sister", VoiceCommand.parse("tell mom, dad, sister i love you").target);
        assertEquals("rahul and priya and amit", VoiceCommand.parse("message rahul, priya, amit, call me").target);
        assertEquals("rahul and priya and amit", VoiceCommand.parse("message rahul, priya, amit").target);
        VoiceCommand four = VoiceCommand.parse("message rahul, priya, amit, dinner is ready");
        assertEquals("rahul and priya and amit", four.target);
        assertEquals("dinner is ready", four.message);
    }

    @Test public void aListMessageForLaterIsNeverSentNow() {
        String[] said = {"message rahul, priya, amit i'm late after 10 minutes", "message rahul, priya and amit in 10 minutes i'm late"};
        for (String s : said) {
            VoiceCommand v = VoiceCommand.parse(s);
            boolean now = v.type == VoiceCommand.Type.SEND_MESSAGE && Recipients.split(v.target).size() > 1;
            assertFalse(s + " -> " + v.type + ":" + v.target + " | " + v.message, now);
        }
    }

    @Test public void aDoubtHeardFirstIsNeverOverruledByALowerYes() {
        assertFalse(Recipients.saidYes(Arrays.asList("ok wait", "ok")));
        assertFalse(Recipients.saidYes(Arrays.asList("yes no", "yes")));
        assertFalse(Recipients.saidYes(Arrays.asList("haan nahi", "haan")));
        assertFalse(Recipients.saidYes(Arrays.asList("yes wait", "yes")));
        assertFalse(Recipients.saidYes(Arrays.asList("nahi haan", "haan")));
        assertFalse(Recipients.saidYes(Arrays.asList("ok wait")));
        assertFalse(Recipients.saidYes(Arrays.asList("", null)));
        // Unchanged: the best clear answer decides, and a mumble before a yes is still a yes.
        assertTrue(Recipients.saidYes(Arrays.asList("yes", "yes no")));
        assertTrue(Recipients.saidYes(Arrays.asList("hmm", "yes")));
        assertTrue(Recipients.saidYes(Arrays.asList("haan bhej do")));
        assertNotEquals(Recipients.saidYes(Arrays.asList("ok")), Recipients.saidYes(Arrays.asList("ok wait", "ok")));
    }
}
