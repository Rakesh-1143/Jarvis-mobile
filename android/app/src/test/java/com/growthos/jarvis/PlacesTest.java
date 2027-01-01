package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

/** When a reminder at a place goes off, how often the phone is looked up, and what Jarvis says. */
public class PlacesTest {
    private static final long NOW = 1_800_000_000_000L, HOUR = 3_600_000L;
    private static final double LAT = 17.4400, LON = 78.3900; // made-up point; 0.001 of latitude is about 111 m

    private static JSONObject place(String name, double north) throws Exception { return new JSONObject().put("name", name).put("lat", LAT + north).put("lon", LON).put("r", Places.NEAR); }
    private static JSONObject reminder(String text, String place, boolean out, boolean every) throws Exception { return Places.reminder("t", place, text, out, every, NOW); }
    private static boolean at(JSONObject r, double metres, float accuracy, long when) { return Places.step(r, Places.side(metres, accuracy, Places.NEAR), when); }

    @Test public void metresAreRight() {
        assertEquals(0, Places.metres(LAT, LON, LAT, LON), 0.01);
        assertEquals(1112, Places.metres(LAT, LON, LAT + 0.01, LON), 2);
        assertEquals(1061, Places.metres(LAT, LON, LAT, LON + 0.01), 3);
        assertEquals(622_000, Places.metres(19.076, 72.8777, 17.385, 78.4867), 3000); // Mumbai to Hyderabad
    }

    @Test public void itGoesOffOnceOnArriving() throws Exception {
        JSONObject r = reminder("buy milk", "shop", false, false);
        assertFalse(at(r, 4000, 30, NOW + 1000));
        assertFalse(at(r, 600, 30, NOW + HOUR));
        assertFalse("still on the way", at(r, 260, 30, NOW + HOUR));
        assertTrue(at(r, 90, 30, NOW + HOUR));
        assertFalse("not twice while he is there", at(r, 40, 30, NOW + HOUR + 60_000));
    }

    @Test public void saidAtHomeItWaitsForTheNextTime() throws Exception {
        JSONObject r = reminder("call mom", "home", false, false);
        assertFalse(at(r, 10, 20, NOW + 2000));
        assertFalse(at(r, 15, 20, NOW + HOUR));
        assertFalse(at(r, 900, 20, NOW + 2 * HOUR));
        assertTrue(at(r, 20, 20, NOW + 3 * HOUR));
    }

    @Test public void aFirstLookLongAfterwardsIsAnArrival() throws Exception {
        assertTrue("no signal on the road", at(reminder("call mom", "home", false, false), 10, 20, NOW + HOUR));
        assertTrue("left before the first look", at(reminder("call mom", "office", true, false), 3000, 20, NOW + HOUR));
    }

    @Test public void leavingNeedsToHaveBeenThere() throws Exception {
        JSONObject r = reminder("take the charger", "office", true, false);
        assertFalse(at(r, 5000, 30, NOW + 1000)); // said at home
        assertFalse(at(r, 50, 30, NOW + HOUR));
        assertFalse("at the gate", at(r, 200, 30, NOW + 2 * HOUR));
        assertTrue(at(r, 400, 30, NOW + 3 * HOUR));
    }

    @Test public void everyTimeComesBack() throws Exception {
        JSONObject r = reminder("punch in", "office", false, true);
        int rang = 0;
        for (double m : new double[]{3000, 50, 60, 3000, 40, 3000, 3000, 20}) if (at(r, m, 30, NOW + HOUR)) rang++;
        assertEquals(3, rang);
    }

    @Test public void aRoughLookNeverGuesses() throws Exception {
        assertEquals("", Places.side(100, 1500, Places.NEAR));
        assertEquals("", Places.side(900, 1500, Places.NEAR));
        assertEquals(Places.AWAY, Places.side(5000, 1500, Places.NEAR));
        assertEquals("between the two: unchanged", "", Places.side(215, 20, Places.NEAR));
        JSONObject r = reminder("buy milk", "shop", false, false);
        at(r, 4000, 30, NOW);
        assertFalse(at(r, 100, 1500, NOW + HOUR));
        assertTrue(at(r, 100, 40, NOW + HOUR));
    }

    @Test public void tomorrowIsNotToday() throws Exception {
        JSONObject r = reminder("call ravi tomorrow", "office", false, false);
        assertEquals("call ravi", r.getString("text"));
        long midnight = r.getLong("after");
        assertTrue(midnight > NOW && midnight <= NOW + 24 * HOUR + HOUR);
        assertFalse(at(r, 3000, 30, NOW + 1000));
        assertFalse("today", at(r, 20, 30, midnight - 1000));
        assertFalse("still there at midnight", at(r, 20, 30, midnight + 1000));
        assertFalse(at(r, 3000, 30, midnight + HOUR));
        assertTrue(at(r, 20, 30, midnight + 9 * HOUR));
        assertEquals("to call ravi when you reach office from tomorrow", Places.line(r, NOW));
        assertEquals("tomorrowland tickets", reminder("tomorrowland tickets", "shop", false, false).getString("text"));
        // Asleep at home over midnight, never looked before: not an arrival.
        assertFalse(at(reminder("call ravi tomorrow", "home", false, false), 20, 30, midnight + 1000));
    }

    @Test public void looksAreRareFarAwayAndOftenCloseBy() {
        assertEquals(-1, Places.untilNext(-1, 0));
        assertEquals(Places.LATEST_MS, Places.untilNext(200_000, 0));
        assertEquals(200_000, Places.untilNext(5000, 0));
        assertEquals(Places.SOONEST_MS, Places.untilNext(300, 0));
        assertTrue("still: less often", Places.untilNext(300, 1) > Places.untilNext(300, 0) && Places.untilNext(300, 9) > Places.untilNext(300, 1));
        for (double gap = 0; gap < 50_000; gap += 250) for (int still = 0; still < 8; still++) {
            long w = Places.untilNext(gap, still);
            assertTrue(w >= Places.SOONEST_MS && w <= Places.LATEST_MS);
            // A phone that lay still and then goes at 40 km/h is looked at no later than 4 minutes after it got there.
            assertTrue(gap + " m", w <= gap / 11 * 1000 + 4 * 60_000L);
        }
    }

    @Test public void nothingWaitsNothingRuns() throws Exception {
        List<JSONObject> none = Collections.emptyList(), home = Collections.singletonList(place("home", 0));
        assertFalse(Places.waiting(none, home));
        assertFalse("a shop nobody showed Jarvis", Places.waiting(Collections.singletonList(reminder("buy milk", "shop", false, false)), home));
        assertTrue(Places.waiting(Collections.singletonList(reminder("call mom", "home", false, false)), home));
        assertEquals(-1, Places.gap(Collections.singletonList(reminder("buy milk", "shop", false, false)), home, LAT, LON), 0);
    }

    @Test public void theNearestPlaceCountsAndOneHeIsAtDoesNotHurry() throws Exception {
        List<JSONObject> ps = Arrays.asList(place("home", 0), place("shop", 0.01));
        JSONObject home = reminder("call mom", "home", false, false), shop = reminder("buy milk", "shop", false, false);
        assertEquals("the edge of home", Places.NEAR, Places.gap(Arrays.asList(home, shop), ps, LAT, LON), 1);
        home.put("seen", Places.THERE);
        assertEquals(962, Places.gap(Arrays.asList(home, shop), ps, LAT, LON), 2);
        assertTrue("a night at home: a look every 9 minutes or so", Places.untilNext(Places.gap(Collections.singletonList(home), ps, LAT, LON), 5) > 8 * 60_000L);
    }

    @Test public void tomorrowsReminderOnlyLooksRarelyToday() throws Exception {
        List<JSONObject> ps = Collections.singletonList(place("home", 0));
        JSONObject t = reminder("call ravi tomorrow", "home", false, false);
        assertFalse("first where he is now", Places.later(Collections.singletonList(t), ps, NOW));
        t.put("seen", Places.AWAY);
        assertTrue(Places.later(Collections.singletonList(t), ps, NOW));
        assertFalse(Places.later(Collections.singletonList(t), ps, t.getLong("after")));
        assertFalse(Places.later(Arrays.asList(t, reminder("call mom", "home", false, false)), ps, NOW));
        assertFalse(Places.later(Collections.emptyList(), ps, NOW));
        // Came home in the evening, asleep at midnight: that is no arrival of tomorrow.
        long midnight = t.getLong("after");
        assertFalse(at(t, 20, 30, midnight - 3 * HOUR));
        assertFalse(at(t, 20, 30, midnight + 1000));
    }

    @Test public void oneBadTowerIsNoTrip() throws Exception {
        JSONObject r = reminder("take the keys", "home", true, false);
        assertFalse(at(r, 20, 30, NOW + HOUR));
        for (int i = 0; i < 2; i++) assertEquals("", Places.sure(r, Places.side(6000, 5000, Places.NEAR), 5000));
        assertEquals("back again", Places.THERE, Places.sure(r, Places.side(20, 30, Places.NEAR), 30));
        for (int i = 0; i < 2; i++) assertEquals("", Places.sure(r, Places.side(6000, 5000, Places.NEAR), 5000));
        assertEquals("the third in a row", Places.AWAY, Places.sure(r, Places.side(6000, 5000, Places.NEAR), 5000));
        assertEquals("a good look counts at once", Places.AWAY, Places.sure(r, Places.side(700, 40, Places.NEAR), 40));
    }

    @Test public void aPlaceMovedByAddressWaitsForTheNextArrival() throws Exception {
        JSONObject r = reminder("punch in", "home", false, true).put("since", NOW + 10 * HOUR);
        assertFalse(at(r, 20, 30, NOW + 10 * HOUR + 1000));
        assertFalse(at(r, 3000, 30, NOW + 11 * HOUR));
        assertTrue(at(r, 20, 30, NOW + 12 * HOUR));
    }

    @Test public void whatJarvisSays() throws Exception {
        JSONObject milk = reminder("buy milk", "shop", false, false), ravi = reminder("call ravi", "shop", false, false), bag = reminder("take the bag", "office", true, true);
        assertEquals("to buy milk when you reach the shop", Places.line(milk, NOW));
        assertEquals("to take the bag every time you leave office", Places.line(bag, NOW));
        assertEquals("Boss, you're at the shop. Reminder: buy milk.", Places.spoken(Collections.singletonList(milk)));
        assertEquals("Boss, you're at the shop. Reminder: buy milk. Also: call ravi.", Places.spoken(Arrays.asList(milk, ravi)));
        assertEquals("Boss, you've left office. Reminder: take the bag. And you're at the shop. Reminder: buy milk.", Places.spoken(Arrays.asList(bag, milk)));
        assertEquals("2 reminders for places: to buy milk when you reach the shop, to take the bag every time you leave office.", Places.list(Arrays.asList(milk, bag), NOW));
        assertEquals("Boss, I know home and the gym. You have 1 reminder for a place: to buy milk when you reach the shop.",
                PlaceJobs.listed(Arrays.asList(place("home", 0), place("gym", 1)), Collections.singletonList(milk), NOW));
        assertEquals("Boss, I don't know any places yet. When you're at home, say: this is home.", PlaceJobs.listed(Collections.emptyList(), Collections.emptyList(), NOW));
        assertEquals("Okay Boss, done. I don't know where the shop is yet. When you're there, say: this is the shop.", PlaceJobs.unknown("Okay Boss, done.", "shop"));
        assertEquals("save|shop", VoiceCommand.parse("this is the shop").message); // what he is told to say works
        assertEquals("save|home", VoiceCommand.parse("this is home").message);
    }

    @Test public void aPlaceShownLaterTellsWhatWasWaiting() throws Exception {
        JSONObject milk = reminder("buy milk", "shop", false, false);
        assertFalse("made just now, at home: this is home", PlaceJobs.tellNow(milk, NOW + 60_000));
        assertTrue(PlaceJobs.tellNow(milk, NOW + 3 * HOUR));
        assertFalse(PlaceJobs.tellNow(reminder("lock up", "shop", true, false), NOW + 3 * HOUR));
        assertEquals("Saved, Boss. Now I know the shop. You wanted a reminder here: buy milk.", PlaceJobs.saved("shop", Collections.singletonList(milk), 0));
        assertEquals("Saved, Boss. Now I know home. Your reminder comes the next time.", PlaceJobs.saved("home", Collections.emptyList(), 1));
    }

    @Test public void addressesAreShortToHear() {
        assertEquals("12, MG Road, Ashok Nagar, Bengaluru", PlaceJobs.words("12, MG Road, Ashok Nagar, Bengaluru, Karnataka 560001, India", "x"));
        assertEquals("Ameerpet Metro Station, Ameerpet, Hyderabad, Telangana", PlaceJobs.words("CFPX+8J Ameerpet, Ameerpet Metro Station, Ameerpet, Hyderabad, Telangana 500016, India", "x"));
        assertEquals("cyber towers", PlaceJobs.words(null, "cyber towers"));
    }

    @Test public void foundByTheirWords() throws Exception {
        List<JSONObject> all = Arrays.asList(reminder("buy milk", "shop", false, false), reminder("call mom", "home", false, false));
        assertEquals(1, Places.fit(all, "milk").size());
        assertEquals("call mom", Places.fit(all, "home").get(0).getString("text"));
        assertEquals(0, Places.fit(all, "gym").size());
        assertEquals("buy milk", Reminders.shownText("buy milk (you're at the shop)"));
        assertEquals("take the bag", Reminders.shownText("take the bag (you've left office)"));
    }

    @Test public void theSameOneTwiceIsOne() throws Exception {
        assertTrue(Places.same(reminder("Buy milk", "shop", false, false), reminder("buy milk", "shop", false, false)));
        assertFalse(Places.same(reminder("buy milk", "shop", true, false), reminder("buy milk", "shop", false, false)));
        assertEquals(Places.NEAR, Places.radius(10));
        assertEquals(270, Places.radius(180));
        assertEquals(Places.NEAR_MAX, Places.radius(900));
    }
}
