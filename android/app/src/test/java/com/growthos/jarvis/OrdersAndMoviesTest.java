package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "where is my swiggy order" opens Swiggy (not a saved note), "what's playing in theatres" searches, "show X near me" uses Maps. */
public class OrdersAndMoviesTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void whereIsMyOrderOpensTheApp() {
        assertEquals(VoiceCommand.Type.OPEN_APP, p("where is my swiggy order").type);
        assertEquals("swiggy", p("where is my swiggy order").target);
        assertEquals("amazon", p("where's my amazon package").target);
        assertEquals("track my order on zomato", AgentRules.appTask("where is my zomato order"));
    }

    @Test public void savedThingsStillRecall() {
        assertEquals(VoiceCommand.Type.RECALL, p("where is my car").type);
        assertEquals(VoiceCommand.Type.RECALL, p("where are my keys").type);
    }

    @Test public void moviesInTheatres() {
        for (String s : new String[]{"what's playing in theatres", "what movies are playing today", "new movies in theatres"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.SEARCH, c.type);
            assertEquals(s, "movies in theatres today", c.message);
        }
    }

    @Test public void showNearMeUsesMaps() {
        assertEquals(VoiceCommand.Type.MAP_SEARCH, p("show movies near me").type);
        assertEquals("movies", p("show movies near me").target);
        assertEquals("restaurants", p("show restaurants near me").target);
    }
}
