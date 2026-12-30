package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class GeminiErrorsTest {
    @Test public void readsRetryDelay() {
        String body = "{\"error\":{\"code\":429,\"details\":[{\"@type\":\"type.googleapis.com/google.rpc.RetryInfo\",\"retryDelay\": \"23s\"}]}}";
        assertEquals(23000, GeminiClient.retryDelayMs(body));
        assertEquals(1500, GeminiClient.retryDelayMs("{\"retryDelay\":\"1.5s\"}"));
        assertEquals(-1, GeminiClient.retryDelayMs("{\"error\":{\"code\":429}}"));
        assertEquals(-1, GeminiClient.retryDelayMs(null));
    }

    @Test public void tellsDailyFromMinuteLimit() {
        assertTrue(GeminiClient.dailyLimit("{\"quotaId\":\"GenerateRequestsPerDayPerProjectPerModel-FreeTier\"}"));
        assertFalse(GeminiClient.dailyLimit("{\"quotaId\":\"GenerateRequestsPerMinutePerProjectPerModel-FreeTier\"}"));
    }

    @Test public void keyAndModelErrors() {
        assertTrue(GeminiClient.keyProblem(400, "{\"reason\":\"API_KEY_INVALID\"}"));
        assertTrue(GeminiClient.keyProblem(403, "{\"status\":\"PERMISSION_DENIED\"}"));
        assertFalse(GeminiClient.keyProblem(429, "API key"));
        assertTrue(GeminiClient.modelMissing(404, ""));
        assertTrue(GeminiClient.modelMissing(400, "models/gemini-x is not found for API version v1beta"));
        assertFalse(GeminiClient.modelMissing(500, ""));
    }

    @Test public void aProjectToVerifyIsNoWrongKey() {
        String google = "{\"error\":{\"code\":403,\"message\":\"Project 123456789 must be verified before it can use the Gemini API Free tier.\",\"status\":\"PERMISSION_DENIED\"}}";
        assertEquals(GeminiClient.Problem.UNVERIFIED, AiKeys.refused(403, google));
        assertEquals(GeminiClient.Problem.UNVERIFIED, AiKeys.refused(403, "{\"reason\":\"FREE_TIER_VERIFICATION_REQUIRED\"}"));
        assertEquals(GeminiClient.Problem.BAD_KEY, AiKeys.refused(403, "{\"status\":\"PERMISSION_DENIED\"}"));
        assertEquals(GeminiClient.Problem.BAD_KEY, AiKeys.refused(400, "{\"reason\":\"API_KEY_INVALID\"}"));
        assertNull(AiKeys.refused(503, google));
        assertNull(AiKeys.refused(403, null));
        assertEquals("the same key works a minute later", 60_000, NextKey.restMs(GeminiClient.Problem.UNVERIFIED));
        assertTrue(GeminiClient.problemText(GeminiClient.Problem.UNVERIFIED), GeminiClient.problemText(GeminiClient.Problem.UNVERIFIED).contains("aistudio.google.com/projects"));
    }

    @Test public void everyProblemHasWords() {
        for (GeminiClient.Problem p : GeminiClient.Problem.values()) assertFalse(GeminiClient.problemText(p).isEmpty());
    }
}
