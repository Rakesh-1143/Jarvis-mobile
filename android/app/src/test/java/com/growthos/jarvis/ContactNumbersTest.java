package com.growthos.jarvis;

import static org.junit.Assert.*;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Contacts with several numbers, kind words ("mobile", "work", "home", "office"), and names saved in Hindi or Telugu. */
public class ContactNumbersTest {
    private static final List<AppMatcher.App> PEOPLE = Arrays.asList(
            new AppMatcher.App("Ravi", "919000000001", "work", false, null),
            new AppMatcher.App("Ravi", "919000000002", "mobile", false, null),
            new AppMatcher.App("Ravi", "919000000003", "home", false, null),
            new AppMatcher.App("Suresh", "919000000004", "home", true, null),
            new AppMatcher.App("Suresh", "919000000005", "mobile", false, null),
            new AppMatcher.App("Priya", "919000000006", "mobile", false, null),
            new AppMatcher.App("Priya Office", "919000000007", "work", false, null),
            new AppMatcher.App("अम्मा", "919000000008", "mobile", false, "amma"),
            new AppMatcher.App("నాన్న", "919000000009", "mobile", false, "nanna"));

    private static String number(String said) {
        AppMatcher.App a = AppMatcher.matchName(said, PEOPLE);
        return a == null ? null : a.packageName;
    }

    @Test public void plainNamePrefersDefaultThenMobile() {
        assertEquals("919000000002", number("ravi"));      // no default: the mobile number
        assertEquals("919000000004", number("suresh"));    // the number set as default wins over mobile
    }

    @Test public void kindWordsPickThatNumber() {
        assertEquals("919000000001", number("ravi work"));
        assertEquals("919000000001", number("ravi's office number"));
        assertEquals("919000000003", number("ravi home"));
        assertEquals("919000000002", number("ravi mobile"));
        assertEquals("919000000005", number("suresh cell"));
        assertEquals("919000000003", number("ravi on his home number"));
    }

    @Test public void contactSavedWithTheWordKeepsItsOwnEntry() {
        assertEquals("919000000007", number("priya office"));
        assertEquals("919000000006", number("priya"));
    }

    @Test public void splitsKindWords() {
        assertArrayEquals(new String[]{"amma", "mobile"}, AppMatcher.splitKind("amma mobile"));
        assertArrayEquals(new String[]{"ravi", "work"}, AppMatcher.splitKind("Ravi's office number"));
        assertNull(AppMatcher.splitKind("ravi"));
        assertNull(AppMatcher.splitKind("my mobile"));
    }

    @Test public void sameNameTwiceIsNoChoice() {
        assertTrue(AppMatcher.sameNameChoices("ravi", PEOPLE).isEmpty());
    }

    @Test public void otherScriptNamesMatchByLatinSpelling() {
        assertEquals("919000000008", number("amma"));
        assertEquals("919000000009", number("nanna"));
        assertEquals("919000000008", number("call amma".replaceFirst("^call ", "")));
    }

    @Test public void readsAndroidNumberTypes() {
        assertEquals("mobile", Contacts.kind(Phone.TYPE_MOBILE));
        assertEquals("work", Contacts.kind(Phone.TYPE_WORK));
        assertEquals("work mobile", Contacts.kind(Phone.TYPE_WORK_MOBILE));
        assertEquals("home", Contacts.kind(Phone.TYPE_HOME));
        assertEquals("", Contacts.kind(-1));
        assertEquals("other", Contacts.kind(Phone.TYPE_OTHER));
    }

    @Test public void latinKeyOnlyForOtherScripts() {
        assertTrue(Contacts.hasOtherScript("अम्मा"));
        assertTrue(Contacts.hasOtherScript("నాన్న"));
        assertFalse(Contacts.hasOtherScript("Ravi 😀 2"));
        assertFalse(Contacts.hasOtherScript("José"));
        assertNull(Contacts.latinKey("Ravi"));
        assertNull(Contacts.latinKey(null));
        // Without ICU (a plain test runtime) it answers null instead of failing; with ICU a plain Latin spelling.
        String k = Contacts.latinKey("अम्मा");
        assertTrue(String.valueOf(k), k == null || k.matches("[a-z0-9 ]+"));
    }

    @Test public void whatsappLookupMatchesLikeVoice() {
        assertEquals("919000000002", MainActivity.findContactNumber("Ravi", PEOPLE).number);
        assertEquals("919000000001", MainActivity.findContactNumber("ravi work", PEOPLE).number);
        assertEquals("919000000008", MainActivity.findContactNumber("amma", PEOPLE).number);
        assertEquals("919876543210", MainActivity.findContactNumber("98765 43210", PEOPLE).number);
        assertEquals("447700900123", MainActivity.findContactNumber("+44 7700 900123", PEOPLE).number);
        assertNull(MainActivity.findContactNumber("x", PEOPLE).number);
        assertNull(MainActivity.findContactNumber(null, PEOPLE).number);
        List<AppMatcher.App> two = Arrays.asList(new AppMatcher.App("Ravi Kumar", "1"), new AppMatcher.App("Ravi Teja", "2"));
        MainActivity.ContactPick p = MainActivity.findContactNumber("ravi", two);
        assertNull(p.number);
        assertTrue(p.choices, p.choices.contains("Ravi Kumar") && p.choices.contains("Ravi Teja"));
    }
}
