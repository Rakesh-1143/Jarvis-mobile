package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** A misheard name that sounds about as much like two contacts is asked about, never guessed. */
public class RoundElevenContactsTest {
    private static final List<AppMatcher.App> PEOPLE = Arrays.asList(
            new AppMatcher.App("Rakesh", "919000000001"),
            new AppMatcher.App("Ramesh Babu", "919000000002"),
            new AppMatcher.App("Ravi Kumar", "919000000003"),
            new AppMatcher.App("Amma", "919000000004"),
            new AppMatcher.App("Suresh", "919000000005"),
            new AppMatcher.App("Suresh", "919000000006"),
            new AppMatcher.App("Priya", "919000000007"));

    private static String labels(List<AppMatcher.App> l) {
        StringBuilder b = new StringBuilder();
        for (AppMatcher.App a : l) b.append(b.length() == 0 ? "" : ", ").append(a.label);
        return b.toString();
    }

    @Test public void closeLookalikesAreAskedAbout() {
        // Before: "call rajesh" rang Rakesh without asking.
        List<AppMatcher.App> c = AppMatcher.sameNameChoices("rajesh", PEOPLE);
        assertEquals("Rakesh, Ramesh Babu", labels(c));
        assertEquals("Boss, I couldn't find rajesh in your contacts. Did you mean Rakesh or Ramesh Babu? Say the name, or say first or second.",
                AppMatcher.whichOne("rajesh", c));
        assertEquals(1, NameSuggest.pick("ramesh babu", Arrays.asList("Rakesh", "Ramesh Babu")));
        assertEquals(0, NameSuggest.pick("the first one", Arrays.asList("Rakesh", "Ramesh Babu")));
    }

    @Test public void kindWordStillWorksWhenAsking() {
        assertEquals("Rakesh, Ramesh Babu", labels(AppMatcher.sameNameChoices("rajesh mobile", PEOPLE)));
    }

    @Test public void exactAndClearNamesGoStraightThrough() {
        assertTrue(AppMatcher.sameNameChoices("rakesh", PEOPLE).isEmpty());
        assertEquals("Rakesh", AppMatcher.matchName("rakesh", PEOPLE).label);
        assertTrue(AppMatcher.sameNameChoices("ramesh", PEOPLE).isEmpty());
        assertEquals("Ramesh Babu", AppMatcher.matchName("ramesh", PEOPLE).label);
        assertTrue("one look-alike only", AppMatcher.sameNameChoices("raavi", PEOPLE).isEmpty());
        assertEquals("Ravi Kumar", AppMatcher.matchName("raavi", PEOPLE).label);
        assertTrue("one person saved twice", AppMatcher.sameNameChoices("suresh", PEOPLE).isEmpty());
        assertTrue("one person, misheard", AppMatcher.sameNameChoices("sureshh", PEOPLE).isEmpty());
        assertTrue(AppMatcher.sameNameChoices("amma", PEOPLE).isEmpty());
        assertTrue(AppMatcher.sameNameChoices("zebra", PEOPLE).isEmpty());
    }

    @Test public void sameNameWordingUnchanged() {
        List<AppMatcher.App> two = Arrays.asList(new AppMatcher.App("Ravi Kumar", "1"), new AppMatcher.App("Ravi Teja", "2"));
        assertTrue(AppMatcher.whichOne("ravi", two).startsWith("Boss, I have 2 contacts called ravi"));
    }

    @Test public void closenessScale() {
        assertEquals(1.0, NameSuggest.closeness("rakesh", "Rakesh"), 1e-9);
        assertTrue(NameSuggest.closeness("rajesh", "Rakesh") > 0.8);
        assertEquals(0.0, NameSuggest.closeness("zebra", "Rakesh"), 1e-9);
    }

    @Test public void appMatchingUntouched() {
        List<AppMatcher.App> apps = Arrays.asList(new AppMatcher.App("Maps", "a"), new AppMatcher.App("Maps Go", "b"));
        assertEquals("Maps", AppMatcher.match("maps", apps).label);
    }

    @Test public void whatsAppLookalikesAreNotCalledSameName() {
        MainActivity.ContactPick p = MainActivity.findContactNumber("rajesh", PEOPLE);
        assertNull(p.number);
        assertEquals("Couldn't find \"rajesh\". Did you mean Rakesh or Ramesh Babu?", p.choices);
        List<AppMatcher.App> two = Arrays.asList(new AppMatcher.App("Ravi Kumar", "1"), new AppMatcher.App("Ravi Teja", "2"));
        assertTrue(MainActivity.findContactNumber("ravi", two).choices.startsWith("More than one contact is called \"ravi\": "));
    }

    @Test public void sendLaterLookalikesGetDidYouMean() {
        List<String> look = Arrays.asList("Rakesh", "Ramesh Babu");
        assertTrue(ScheduledMessageCommands.whichQuestion("rajesh", look, PEOPLE).startsWith("Boss, I couldn't find rajesh in your contacts. Did you mean Rakesh or Ramesh Babu?"));
        List<AppMatcher.App> two = Arrays.asList(new AppMatcher.App("Ravi Kumar", "1"), new AppMatcher.App("Ravi Teja", "2"));
        assertEquals("Boss, which ravi: Ravi Kumar or Ravi Teja?", ScheduledMessageCommands.whichQuestion("ravi", Arrays.asList("Ravi Kumar", "Ravi Teja"), two));
    }
}
