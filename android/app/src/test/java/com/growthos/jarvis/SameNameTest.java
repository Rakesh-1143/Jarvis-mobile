package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** A name that fits several contacts equally is asked about, never picked by itself. */
public class SameNameTest {
    private static final List<AppMatcher.App> PEOPLE = Arrays.asList(
            new AppMatcher.App("Ravi Kumar", "919000000001"),
            new AppMatcher.App("Ravi Teja", "919000000002"),
            new AppMatcher.App("Amma", "919000000003"),
            new AppMatcher.App("Priya", "919000000004"),
            new AppMatcher.App("Priya Office", "919000000005"),
            new AppMatcher.App("Suresh", "919000000006"),
            new AppMatcher.App("Suresh", "919000000007"));

    private static String labels(List<AppMatcher.App> l) {
        StringBuilder b = new StringBuilder();
        for (AppMatcher.App a : l) b.append(b.length() == 0 ? "" : ", ").append(a.label);
        return b.toString();
    }

    @Test public void asksWhichRavi() {
        assertEquals("Ravi Teja, Ravi Kumar", labels(AppMatcher.sameNameChoices("ravi", PEOPLE)));
        assertEquals("Boss, I have 2 contacts called ravi: Ravi Teja or Ravi Kumar? Say the name, or say first or second.",
                AppMatcher.whichOne("ravi", AppMatcher.sameNameChoices("ravi", PEOPLE)));
    }

    @Test public void clearNamesNeedNoQuestion() {
        assertTrue("exact full name", AppMatcher.sameNameChoices("ravi kumar", PEOPLE).isEmpty());
        assertTrue("exact name wins over Priya Office", AppMatcher.sameNameChoices("priya", PEOPLE).isEmpty());
        assertTrue("one person saved twice is no choice", AppMatcher.sameNameChoices("suresh", PEOPLE).isEmpty());
        assertTrue("family word", AppMatcher.sameNameChoices("mom", PEOPLE).isEmpty());
        assertTrue("nobody", AppMatcher.sameNameChoices("zebra", PEOPLE).isEmpty());
        assertTrue(AppMatcher.sameNameChoices(null, PEOPLE).isEmpty());
    }

    @Test public void theAnswerPicksOne() {
        List<String> options = Arrays.asList("Ravi Teja", "Ravi Kumar");
        assertEquals(1, NameSuggest.pick("ravi kumar", options));
        assertEquals(0, NameSuggest.pick("the first one", options));
        assertEquals(1, NameSuggest.pick("second", options));
        assertEquals(1, NameSuggest.pick("rendo", options));
        assertEquals(-1, NameSuggest.pick("no", options));
    }
}
