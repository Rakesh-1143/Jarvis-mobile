package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class GeminiClientTest {
    @Test public void readsGooglesRetryDelay() {
        String body = "{\"error\":{\"code\":429,\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"@type\":\"type.googleapis.com/google.rpc.RetryInfo\",\"retryDelay\": \"4s\"}]}}";
        assertEquals(4000, GeminiClient.retryDelayMs(body));
    }

    @Test public void acceptsFractionalSeconds() {
        assertEquals(2500, GeminiClient.retryDelayMs("{\"retryDelay\":\"2.5s\"}"));
    }

    @Test public void capsLongWaitsAndDefaultsWhenMissing() {
        assertEquals(6000, GeminiClient.retryDelayMs("{\"retryDelay\":\"39s\"}"));
        assertEquals(2000, GeminiClient.retryDelayMs("{\"error\":{\"code\":503}}"));
        assertEquals(2000, GeminiClient.retryDelayMs(null));
    }
}
