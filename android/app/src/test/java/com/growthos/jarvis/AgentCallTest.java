package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.json.JSONObject;
import org.junit.Test;

/** The screen agent's AI request: built once, never acts on a cut-off reply, retries start with another model. */
public class AgentCallTest {
    @Test public void onlyAWholeReplyIsActedOn() {
        assertTrue(AgentCall.complete("{\"action\":\"tap\",\"id\":3}"));
        assertTrue(AgentCall.complete("```json\n{\"action\":\"done\",\"say\":\"Done\"}\n```"));
        assertFalse(AgentCall.complete("{\"action\":\"tap\",\"id\":3,\"x\":")); // the stream broke off
        assertFalse(AgentCall.complete("{\"action\":\"tap\",\"say\":\"a } b\""));
        assertFalse(AgentCall.complete(""));
        assertFalse(AgentCall.complete(null));
        assertFalse(AgentCall.complete("I can't help with that."));
    }

    @Test public void busyOrSlowStreamsRetryOnAnotherModelFirst() {
        assertTrue(AgentCall.tryOtherFirst(503));
        assertTrue(AgentCall.tryOtherFirst(500));
        assertTrue(AgentCall.tryOtherFirst(-2)); // too slow
        assertFalse(AgentCall.tryOtherFirst(429)); // already skipped while its limit is full
        assertFalse(AgentCall.tryOtherFirst(400));
        assertFalse(AgentCall.tryOtherFirst(-1)); // the network, not the model
        assertFalse(AgentCall.tryOtherFirst(200));
    }

    @Test public void requestLeavesRoomForThinkingAndAsksForJsonOnly() throws Exception {
        JSONObject b = AgentCall.body("rules", "Job: open youtube", null);
        JSONObject g = b.getJSONObject("generationConfig");
        assertEquals(AgentCall.MAX_TOKENS, g.getInt("maxOutputTokens"));
        assertTrue(AgentCall.MAX_TOKENS >= 1024);
        assertEquals("application/json", g.getString("responseMimeType"));
        assertEquals("rules", b.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"));
        assertEquals(1, b.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").length());
        JSONObject withShot = AgentCall.body("rules", "Job", new byte[] {1, 2, 3});
        assertEquals(2, withShot.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").length());
    }

    @Test public void modelOrderPutsTheFailedModelLast() {
        String[] ms = {"a", "b", "c"};
        assertArrayEquals(new String[] {"a", "b", "c"}, GeminiClient.order(ms, 0, null));
        assertArrayEquals(new String[] {"b", "a", "c"}, GeminiClient.order(ms, 1, null)); // last one that answered first
        assertArrayEquals(new String[] {"b", "c", "a"}, GeminiClient.order(ms, 0, "a")); // a was just busy
        assertArrayEquals(new String[] {"a", "c", "b"}, GeminiClient.order(ms, 1, "b"));
        assertArrayEquals(new String[] {"b", "a", "c"}, GeminiClient.order(ms, 1, "zz")); // unknown: usual order
        assertArrayEquals(new String[] {"a"}, GeminiClient.order(new String[] {"a"}, 0, "a")); // only one: still tried
    }

    @Test public void fullLimitCoolsTheModelForWhatGoogleSays() {
        assertEquals(23_000, GeminiClient.coolMs("{\"retryDelay\": \"23s\"}"));
        assertEquals(15_000, GeminiClient.coolMs("{\"error\":{\"code\":429}}"));
        assertEquals(60 * 60 * 1000L, GeminiClient.coolMs("GenerateRequestsPerDayPerProjectPerModel"));
        assertEquals(15_000, GeminiClient.coolMs(null));
    }
}
