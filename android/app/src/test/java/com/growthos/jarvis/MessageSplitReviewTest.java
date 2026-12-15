package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

/** "whatsapp amma hi" becomes a message to amma, but a word that is not a person never becomes the recipient. */
public class MessageSplitReviewTest {
    @Test public void oneWordNameStillSplits() {
        assertEquals("message amma saying hi", HeardCleanup.tidy("whatsapp amma hi"));
        assertEquals("message mom saying on the way home", HeardCleanup.tidy("message mom on the way home"));
    }

    @Test public void notAPersonIsNeverTheRecipient() {
        for (String s : new String[] {"whatsapp status hi", "whatsapp group hi", "message jarvis hi", "text kalki hello",
                "message someone hi", "text everybody good morning", "message us hi", "whatsapp story good morning"}) {
            assertFalse(s, HeardCleanup.tidy(s).contains(" saying "));
        }
    }
}
