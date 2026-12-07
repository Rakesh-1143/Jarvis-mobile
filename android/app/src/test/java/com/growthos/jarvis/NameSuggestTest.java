package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** When a name isn't in the contacts, Jarvis offers the names that sound or are spelled like it. */
public class NameSuggestTest {
    private static final List<String> CONTACTS = Arrays.asList("Ravi Kumar", "Ravindra", "Amma", "Suresh Babu",
            "Sriram", "Kiran Office", "Lakshmi", "Bhaskar", "Pizza Hut");

    @Test public void misheardNamesFindTheRightContact() {
        assertEquals("Ravi Kumar", NameSuggest.similar("ravee", CONTACTS, 3).get(0));
        assertEquals("Suresh Babu", NameSuggest.similar("sures", CONTACTS, 3).get(0));
        assertEquals("Lakshmi", NameSuggest.similar("laxmi", CONTACTS, 3).get(0));
        assertEquals("Bhaskar", NameSuggest.similar("baskar", CONTACTS, 3).get(0));
        assertEquals("Kiran Office", NameSuggest.similar("keeran", CONTACTS, 3).get(0));
    }

    @Test public void offersSeveralWhenTheyAllFit() {
        List<String> r = NameSuggest.similar("ravi", CONTACTS, 3);
        assertTrue(r.toString(), r.contains("Ravi Kumar") && r.contains("Ravindra"));
    }

    @Test public void nothingLikeItMeansNoSuggestions() {
        assertTrue(NameSuggest.similar("zebra", CONTACTS, 3).isEmpty());
    }

    @Test public void questionNamesTheOptions() {
        String q = NameSuggest.ask("ravee", Arrays.asList("Ravi Kumar", "Ravindra"));
        assertTrue(q, q.contains("Ravi Kumar") && q.contains("Ravindra") && q.contains("ravee"));
    }

    @Test public void understandsTheAnswer() {
        List<String> o = Arrays.asList("Ravi Kumar", "Ravindra", "Rajesh");
        assertEquals(1, NameSuggest.pick("the second one", o));
        assertEquals(0, NameSuggest.pick("first", o));
        assertEquals(2, NameSuggest.pick("rajesh", o));
        assertEquals(1, NameSuggest.pick("call ravindra", o));
        assertEquals(1, NameSuggest.pick("rendu", o));
        assertEquals(-1, NameSuggest.pick("no", o));
        assertEquals(0, NameSuggest.pick("yes", Arrays.asList("Ravi Kumar")));
    }
}
