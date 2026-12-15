package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** "Text rajesh by SMS" asks between look-alike contacts instead of quietly texting the first fuzzy match. */
public class RoundElevenSmsTest {
    private static final List<AppMatcher.App> PEOPLE = Arrays.asList(
            new AppMatcher.App("Rakesh", "919000000001"),
            new AppMatcher.App("Ramesh Babu", "919000000002"),
            new AppMatcher.App("Ravi Kumar", "919000000003"),
            new AppMatcher.App("Ravi Teja", "919000000004"),
            new AppMatcher.App("Priya", "919000000007"));

    @Test public void lookalikesAreOffered() {
        List<AppMatcher.App> c = SmsContactPick.choices("rajesh", PEOPLE);
        assertEquals(2, c.size());
        assertEquals("Rakesh", c.get(0).label);
        assertEquals("Ramesh Babu", c.get(1).label);
        assertTrue(AppMatcher.whichOne("rajesh", c).contains("Did you mean Rakesh or Ramesh Babu?"));
    }

    @Test public void sameFirstNameIsOffered() {
        assertEquals(2, SmsContactPick.choices("ravi", PEOPLE).size());
    }

    @Test public void exactOrClearNamesGoStraightThrough() {
        assertTrue(SmsContactPick.choices("rakesh", PEOPLE).isEmpty());
        assertTrue(SmsContactPick.choices("priya", PEOPLE).isEmpty());
        assertTrue(SmsContactPick.choices("ravi teja", PEOPLE).isEmpty());
    }

    @Test public void answerPicksTheRightContact() {
        List<AppMatcher.App> c = SmsContactPick.choices("rajesh", PEOPLE);
        assertEquals("919000000002", SmsContactPick.picked(Arrays.asList("ramesh babu"), c).packageName);
        assertEquals("Rakesh", SmsContactPick.picked(Arrays.asList("the first one"), c).label);
        assertEquals("Ramesh Babu", SmsContactPick.picked(Arrays.asList(null, "ramesh babu"), c).label);
        assertNull(SmsContactPick.picked(Arrays.asList("no", "ramesh babu"), c)); // a "no" is never overruled
    }

    @Test public void noClearAnswerPicksNobody() {
        List<AppMatcher.App> c = SmsContactPick.choices("rajesh", PEOPLE);
        assertNull(SmsContactPick.picked(Collections.<String>emptyList(), c));
        assertNull(SmsContactPick.picked(null, c));
        assertNull(SmsContactPick.picked(Arrays.asList("ramesh"), Collections.<AppMatcher.App>emptyList()));
    }

    @Test public void smsPathAsksAndStillConfirmsBeforeSending() throws Exception {
        java.nio.file.Path f = Paths.get("android/app/src/main/java/com/growthos/jarvis/PhoneJobActions.java");
        if (!Files.exists(f)) f = Paths.get("src/main/java/com/growthos/jarvis/PhoneJobActions.java");
        if (!Files.exists(f)) f = Paths.get("app/src/main/java/com/growthos/jarvis/PhoneJobActions.java");
        String src = new String(Files.readAllBytes(f), "UTF-8");
        assertTrue(src.contains("SmsContactPick.choices(who, people)"));
        assertTrue(src.contains("AppMatcher.whichOne(who, choices)"));
        assertTrue(src.contains("InApp.confirmSend("));
    }
}
