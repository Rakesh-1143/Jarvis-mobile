package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import org.json.JSONObject;
import org.junit.Test;

/** Weather failures are explained in plain words and only retried when another try can help. */
public class WeatherErrorsTest {
    @Test public void noInternetIsSaidPlainly() {
        assertEquals("Boss, I can't reach the internet right now, so I couldn't get the weather.", Weather.failureWords(new UnknownHostException("api.open-meteo.com")));
        assertEquals("Boss, I can't reach the internet right now, so I couldn't get the weather.", Weather.failureWords(new ConnectException("connect failed: ENETUNREACH (Network is unreachable)")));
        assertEquals("Boss, I couldn't get the weather right now.", Weather.failureWords(new SocketTimeoutException("timeout")));
        assertEquals("Boss, I couldn't get the weather right now.", Weather.failureWords(new Weather.HttpError(503)));
    }

    @Test public void onlyHiccupsAreRetried() {
        assertFalse("a timeout already made the user wait", Weather.retryable(new SocketTimeoutException("timeout")));
        assertTrue("dropped connection", Weather.retryable(new java.net.SocketException("Connection reset")));
        assertTrue(Weather.retryable(new Weather.HttpError(503)));
        assertTrue(Weather.retryable(new Weather.HttpError(429)));
        assertFalse("offline: a second try would just wait longer", Weather.retryable(new UnknownHostException("x")));
        assertFalse(Weather.retryable(new Weather.HttpError(400)));
        assertFalse(Weather.retryable(new org.json.JSONException("bad")));
    }

    @Test public void readsThePlaceFromTheGeocoder() throws Exception {
        JSONObject g = new JSONObject("{\"results\":[{\"name\":\"Hyderabad\",\"latitude\":17.38,\"longitude\":78.46}]}");
        assertArrayEquals(new String[]{"Hyderabad", "17.38", "78.46"}, Weather.placeFrom(g));
        assertNull(Weather.placeFrom(new JSONObject("{}")));
        assertNull(Weather.placeFrom(new JSONObject("{\"results\":[]}")));
    }

    @Test public void sentenceCopesWithMissingRainChance() throws Exception {
        JSONObject w = new JSONObject("{\"current\":{\"temperature_2m\":27.4,\"weather_code\":0},\"daily\":{\"temperature_2m_max\":[31.2],\"temperature_2m_min\":[19.1],\"precipitation_probability_max\":[null]}}");
        assertEquals("Boss, in Hyderabad it's 27 degrees and clear. Today's high is 31 and low 19.", Weather.sentence("Hyderabad", w));
        w.getJSONObject("daily").put("precipitation_probability_max", new org.json.JSONArray().put(10));
        assertEquals("Boss, in Hyderabad it's 27 degrees and clear. Today's high is 31 and low 19, with a 10 percent chance of rain.", Weather.sentence("Hyderabad", w));
    }
}
