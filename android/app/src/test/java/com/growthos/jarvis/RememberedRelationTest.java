package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/** "call my wife" with no contact saved as wife uses the name the user asked Jarvis to remember. */
public class RememberedRelationTest {
    private static List<AppMatcher.App> people() {
        List<AppMatcher.App> p = new ArrayList<>();
        p.add(new AppMatcher.App("Priya Sharma", "+911111111111"));
        p.add(new AppMatcher.App("Ravi Kumar", "+912222222222"));
        p.add(new AppMatcher.App("Suresh", "+913333333333"));
        return p;
    }

    @After public void clear() { AppMatcher.remembered = Collections.emptyList(); }

    @Test public void rememberedNameIsUsed() {
        AppMatcher.remembered = Arrays.asList("My wife's name is priya", "My boss name is Suresh");
        assertEquals("Priya Sharma", AppMatcher.matchName("my wife", people()).label);
        assertEquals("Priya Sharma", AppMatcher.matchName("wife", people()).label);
        assertEquals("Suresh", AppMatcher.matchName("my manager", people()).label);
    }

    @Test public void nothingRememberedFindsNobody() {
        assertNull(AppMatcher.matchName("my wife", people()));
        AppMatcher.remembered = Arrays.asList("My wife's name is Anjali");
        assertNull(AppMatcher.matchName("my wife", people()));
        AppMatcher.remembered = Arrays.asList("My wife likes priya biryani");
        assertNull(AppMatcher.matchName("my wife", people()));
    }

    @Test public void savedRelationContactStillWins() {
        List<AppMatcher.App> p = people();
        p.add(new AppMatcher.App("Wife", "+914444444444"));
        AppMatcher.remembered = Arrays.asList("My wife's name is priya");
        assertEquals("Wife", AppMatcher.matchName("my wife", p).label);
        assertEquals("Ravi Kumar", AppMatcher.matchName("ravi", p).label);
    }
}
