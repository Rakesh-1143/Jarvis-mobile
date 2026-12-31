package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "directions to mg road by bus" opens the public transport route; "walking" and "on bike" start that kind of navigation. */
public class TravelModeTest {
    @Test public void modes() {
        assertArrayEquals(new String[]{"mg road", "transit"}, TravelMode.split("mg road by bus"));
        assertArrayEquals(new String[]{"office", "transit"}, TravelMode.split("office by metro"));
        assertArrayEquals(new String[]{"the park", "w"}, TravelMode.split("the park walking"));
        assertArrayEquals(new String[]{"office", "l"}, TravelMode.split("office on bike"));
        assertArrayEquals(new String[]{"home", ""}, TravelMode.split("home"));
        assertArrayEquals(new String[]{"the bus", ""}, TravelMode.split("the bus"));
        assertArrayEquals(new String[]{"nearest metro", ""}, TravelMode.split("nearest metro"));
    }

    @Test public void address() {
        assertEquals("google.navigation:q=home", TravelMode.uri("home"));
        assertEquals("https://www.google.com/maps/dir/?api=1&travelmode=transit&destination=mg%20road", TravelMode.uri("mg road by bus"));
        assertEquals("google.navigation:q=office&mode=l", TravelMode.uri("office on bike"));
    }

    @Test public void routePage() {
        assertEquals("&travelmode=transit", TravelMode.param(TravelMode.split("charminar by bus")[1]));
        assertEquals("&travelmode=walking", TravelMode.param(TravelMode.split("charminar on foot")[1]));
        assertEquals("", TravelMode.param(TravelMode.split("charminar")[1]));
    }

    @Test public void findNearby() {
        VoiceCommand c = VoiceCommand.parse("find a charging station");
        assertEquals(VoiceCommand.Type.MAP_SEARCH, c.type);
        assertEquals("charging station", c.target);
    }
}
