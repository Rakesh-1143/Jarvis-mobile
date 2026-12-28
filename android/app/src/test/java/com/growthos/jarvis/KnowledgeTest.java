package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** What goes to the AI with a question, and which questions go the short way. */
public class KnowledgeTest {
    @Test public void whatThePhoneKnowsGoesAlong() {
        assertEquals("", Knowledge.own(null));
        assertEquals("\nJarvis's own checked list says: The capital of Japan is Tokyo. That is right.", Knowledge.own(new Facts.Fact("The capital of Japan is Tokyo.", true)));
        assertTrue("what can change gives way to today's news", Knowledge.own(new Facts.Fact("As of December 2026, X is the chief minister.", false)).endsWith("Newer lines below win over it."));
    }

    @Test public void theOtherGuessesOfTheRecognizer() {
        assertEquals("capital of chad / capital of jad", Knowledge.others("capital of japan", Arrays.asList("Capital of Japan", null, " ", "capital of chad", "capital of jad", "capital of jet")));
        assertEquals("", Knowledge.others("capital of japan", Arrays.asList("capital of japan")));
        assertEquals("", Knowledge.others("capital of japan", null));
    }

    private static Knowledge.Moment moment() { return new Knowledge.Moment("Boss", "Hyderabad", "", null); }

    @Test public void onlyPlainQuestionsGoTheShortWay() {
        assertTrue(Knowledge.takes("who invented the telephone", moment()));
        assertFalse(Knowledge.takes("call ravi", moment()));
        Knowledge.Moment taught = moment();
        taught.lessonFacts = "when the owner says \"who is the boss\" they mean: call amma";
        assertFalse("the brain knows what these words mean here", Knowledge.takes("who is the boss of tesla", taught));
        Knowledge.Moment asked = moment();
        asked.again = true;
        assertFalse("the answer to the brain's own question", Knowledge.takes("who invented the telephone", asked));
    }
}
