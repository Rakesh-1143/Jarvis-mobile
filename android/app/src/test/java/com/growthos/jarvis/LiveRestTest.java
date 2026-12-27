package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** How long live listening stays off after a failure. */
public class LiveRestTest {
    private static final long MIN = 60_000L;

    @Test public void aBadKeyRestsUntilAnotherKeyIsSaved() {
        LiveRest r = new LiveRest();
        assertNull(r.resting("a", 0));
        r.failed(LiveHearing.Why.BAD_KEY, "a", 1000);
        assertEquals(LiveHearing.Why.BAD_KEY, r.resting("a", 1000 + 10_000 * MIN));
        assertNull("a new key gets its own chance", r.resting("b", 2000));
    }

    @Test public void aProjectToVerifyIsTriedAgainSoonWithTheSameKey() {
        LiveRest r = new LiveRest();
        for (long t = 0; t < 5 * MIN; t += MIN) {
            r.failed(LiveHearing.Why.UNVERIFIED, "a", t);
            assertEquals(LiveHearing.Why.UNVERIFIED, r.resting("a", t + MIN - 1));
            assertNull(r.resting("a", t + MIN));
        }
    }

    @Test public void noConnectionRestsLongerEachTimeAndWordsEndIt() {
        LiveRest r = new LiveRest();
        long t = 0;
        for (int minutes : new int[]{1, 2, 4, 8, 16, 16}) {
            r.failed(LiveHearing.Why.NO_CONNECTION, "a", t);
            assertEquals(LiveHearing.Why.NO_CONNECTION, r.resting("a", t + minutes * MIN - 1));
            assertNull(r.resting("a", t += minutes * MIN));
        }
        r.worked();
        r.failed(LiveHearing.Why.SLOW, "a", t);
        assertNull(r.resting("a", t + MIN));
    }

    @Test public void theFreeLimitRestsTenMinutesAndMore() {
        LiveRest r = new LiveRest();
        r.failed(LiveHearing.Why.LIMIT, "a", 0);
        assertEquals(LiveHearing.Why.LIMIT, r.resting("a", 9 * MIN));
        assertNull(r.resting("a", 10 * MIN));
        r.failed(LiveHearing.Why.LIMIT, "a", 10 * MIN);
        assertEquals(LiveHearing.Why.LIMIT, r.resting("a", 29 * MIN));
        assertNull(r.resting("a", 30 * MIN));
    }
}
