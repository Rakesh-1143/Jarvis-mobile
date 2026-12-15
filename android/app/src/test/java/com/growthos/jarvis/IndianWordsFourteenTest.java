package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Hindi and Telugu ways to say this round's new jobs: parking, order status, cab fares, movies, hourly reminders. */
public class IndianWordsFourteenTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void parking() {
        assertEquals("RECALL|parked|", said("meri gaadi kahan khadi hai"));
        assertEquals("RECALL|parked|", said("gaadi kahan park ki"));
        assertEquals("RECALL|parked|", said("na car ekkada park chesanu"));
    }

    @Test public void ordersAndFares() {
        assertEquals("OPEN_APP|swiggy|", said("mera swiggy order kahan hai"));
        assertEquals("OPEN_APP|amazon|", said("mera amazon order kab aayega"));
        assertEquals("RIDE|uber|airport", said("airport ka uber kitna hai"));
        assertEquals("RIDE||station", said("station ka auto kitna hai"));
        assertEquals("RIDE|uber|airport", said("naaku airport ki uber book cheyyi"));
        assertEquals("RIDE|uber|airport", said("mujhe airport ke liye uber book karo"));
    }

    @Test public void moviesAndHourly() {
        assertEquals("SEARCH||movies in theatres today", said("aaj ki movies"));
        assertEquals("SEARCH||movies in theatres today", said("aaj kaunsi movie lagi hai"));
        assertEquals("INFO|handy:every:1 hour|paani peene", said("paani peene ki yaad dilao har ghante"));
        assertEquals("INFO|handy:every:2 hours|paani peene", said("paani peene ki yaad dilao har do ghante"));
    }
}
