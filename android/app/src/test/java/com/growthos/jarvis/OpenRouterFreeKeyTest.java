package com.growthos.jarvis;

import static org.junit.Assert.*;
import com.growthos.jarvis.GeminiClient.Problem;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * OpenRouter with a free key (no credit): a free model by default, another free one when that is busy or gone, and
 * plain reasons for its limits. The requests go to a pretend OpenRouter in this test: no network and no real key.
 */
public class OpenRouterFreeKeyTest {
    private static final String KEY = "sk-or-v1-not-a-real-key", GEMINI_KEY = "AIza-not-a-real-key", GROQ_KEY = "gsk_not-a-real-key";
    private static final String USUAL = AiProvider.OPENROUTER.defaultModel(), ANY = AiProvider.ANY_FREE, PAID = "x-ai/grok-4.7";
    private static final String UPSTREAM = "{\"error\":{\"message\":\"Provider returned error\",\"code\":429,\"metadata\":{\"raw\":\"" + USUAL + " is temporarily rate-limited upstream. Please retry shortly.\"}}}";
    private static final String DAY = "{\"error\":{\"message\":\"Rate limit exceeded: free-models-per-day. Add 10 credits to unlock 1000 free model requests per day\",\"code\":429}}";
    private static final String MINUTE = "{\"error\":{\"message\":\"Rate limit exceeded: free-models-per-min. \",\"code\":429}}";
    private static final String PRIVACY = "{\"error\":{\"message\":\"No endpoints found matching your data policy (Free model training). Configure: https://openrouter.ai/settings/privacy\",\"code\":404}}";
    private static final String NO_CREDIT = "{\"error\":{\"message\":\"Insufficient credits. Add more using https://openrouter.ai/settings/credits\",\"code\":402}}";
    private static final String MUST_THINK = "{\"error\":{\"message\":\"Reasoning is mandatory for this endpoint and cannot be disabled.\",\"code\":400}}";

    // ---- The pretend OpenRouter (and Gemini, which always answers, and Groq with its free limit) ----

    private static final String GEMINI = "generativelanguage.googleapis.com", GROQ = "api.groq.com";
    /** What each model answers: {HTTP code, body}; a body in plain words is sent as an answer. */
    private static final Map<String, Object[]> answers = new HashMap<>();
    private static final List<JSONObject> asked = new ArrayList<>();

    @BeforeClass public static void pretendOpenRouter() {
        URL.setURLStreamHandlerFactory(protocol -> !protocol.equals("https") ? null : new URLStreamHandler() {
            @Override protected URLConnection openConnection(URL u) throws IOException {
                if (!u.toString().equals("https://openrouter.ai/api/v1/chat/completions") && !u.getHost().equals(GEMINI) && !u.getHost().equals(GROQ)) throw new IOException("no network in tests: " + u.getHost());
                return new Pretend(u);
            }
        });
    }

    private static final class Pretend extends HttpURLConnection {
        private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
        private String reply;

        Pretend(URL u) { super(u); }

        @Override public int getResponseCode() throws IOException {
            if (reply == null) try { answer(); } catch (JSONException e) { throw new IOException(e); }
            return responseCode;
        }

        private void answer() throws JSONException {
            boolean gemini = url.getHost().equals(GEMINI), groq = url.getHost().equals(GROQ);
            assertEquals("a key goes to its own service only", gemini ? null : "Bearer " + (groq ? GROQ_KEY : KEY), getRequestProperty("Authorization"));
            assertEquals(gemini ? GEMINI_KEY : null, getRequestProperty("x-goog-api-key"));
            JSONObject body = new JSONObject(new String(sent.toByteArray(), StandardCharsets.UTF_8));
            if (gemini) {
                asked.add(body.put("model", "gemini"));
                responseCode = 200;
                reply = "data: " + new JSONObject().put("candidates", new JSONArray().put(new JSONObject().put("content", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "Gemini here.")))))) + "\n\n";
                return;
            }
            asked.add(body);
            int counted = 3500 + body.getInt("max_tokens"); // Groq: the question and the reply length asked for
            Object[] a = !groq ? answers.get(body.getString("model")) : counted <= 8000 ? new Object[]{200, "Groq here."}
                    : new Object[]{413, "{\"error\":{\"message\":\"Request too large for model `openai/gpt-oss-120b` on tokens per minute (TPM): Limit 8000, Requested " + counted + ", please reduce your message size and try again.\"}}"};
            boolean thinks = a[1].equals(MUST_THINK) && !body.getJSONObject("reasoning").getString("effort").equals("none");
            boolean stream = body.optBoolean("stream");
            responseCode = thinks ? 200 : (Integer) a[0];
            reply = thinks ? "Thought first." : (String) a[1];
            if (!reply.startsWith("{")) reply = new JSONObject().put("choices", new JSONArray().put(new JSONObject().put(stream ? "delta" : "message", new JSONObject().put("content", reply)))).toString();
            if (stream && responseCode == 200) reply = ": OPENROUTER PROCESSING\n\ndata: " + reply + "\n\ndata: [DONE]\n\n";
        }

        @Override public OutputStream getOutputStream() { return sent; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(reply.getBytes(StandardCharsets.UTF_8)); }
        @Override public InputStream getErrorStream() { return getInputStream(); }
        @Override public String getHeaderField(String name) { return null; }
        @Override public void connect() { }
        @Override public void disconnect() { }
        @Override public boolean usingProxy() { return false; }
    }

    @Before public void fresh() { answers.clear(); asked.clear(); OpenAiClient.resting.clear(); }

    private static JSONObject request() throws Exception {
        return new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", "Hello")))))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", 1024));
    }

    private static AiProvider.Choice picked(String model) { return new AiProvider.Choice(AiProvider.OPENROUTER, model, ""); }

    /** The whole answer the usual way (no time to wait and ask again), or null; GeminiClient.lastProblem says why. */
    private static String answer(String model) throws Exception { return OpenAiClient.generate(picked(model), KEY, request(), 4000, 4000, t -> !t.isEmpty(), null); }

    private static String streamed(String model) throws Exception {
        LiveText out = new LiveText();
        OpenAiClient.stream(picked(model), KEY, request(), out, 4000);
        return out.text();
    }

    private static List<String> modelsAsked() throws Exception {
        List<String> m = new ArrayList<>();
        for (JSONObject b : asked) m.add(b.getString("model"));
        asked.clear();
        return m;
    }

    // ---- The model ----

    @Test public void theRecommendedModelIsFree() {
        assertEquals("nvidia/nemotron-3.5-super-vl:free", USUAL);
        assertTrue(AiProvider.free(AiProvider.OPENROUTER, USUAL));
        assertTrue(AiProvider.free(AiProvider.OPENROUTER, ANY));
        assertFalse(AiProvider.free(AiProvider.OPENROUTER, PAID));
        assertFalse(AiProvider.free(AiProvider.OPENROUTER, null));
        assertFalse("only OpenRouter names its free models so", AiProvider.free(AiProvider.CUSTOM, "own/model:free"));
        assertTrue("it can look at the screen", AiProvider.seesImages(AiProvider.OPENROUTER, USUAL));
        assertFalse(AiProvider.seesImages(AiProvider.OPENROUTER, "nvidia/nemotron-3-ultra-550b-a55b:free"));
    }

    @Test public void aFreeModelIsFollowedByFreeOnesOnlyAndAPaidOneByAPaidOneOnly() {
        assertArrayEquals(new String[]{USUAL, ANY}, OpenAiClient.models(AiProvider.OPENROUTER, ""));
        assertArrayEquals(new String[]{"own/pick:free", USUAL, ANY}, OpenAiClient.models(AiProvider.OPENROUTER, "own/pick:free"));
        assertArrayEquals(new String[]{ANY, USUAL}, OpenAiClient.models(AiProvider.OPENROUTER, ANY));
        assertArrayEquals(new String[]{PAID, "openai/gpt-6-luna"}, OpenAiClient.models(AiProvider.OPENROUTER, PAID));
        assertArrayEquals(new String[]{"openai/gpt-6-luna"}, OpenAiClient.models(AiProvider.OPENROUTER, "openai/gpt-6-luna"));
        assertTrue(Arrays.asList(AiProvider.OPENROUTER.models).contains(AiProvider.PAID_BACKUP));
    }

    // ---- Asking ----

    @Test public void aFreeModelAnswersWithoutThinkingFirst() throws Exception {
        answers.put(USUAL, new Object[]{200, "Hello Boss."});
        assertEquals("Hello Boss.", answer(""));
        assertEquals("none", asked.get(0).getJSONObject("reasoning").getString("effort"));
        assertEquals(2048, asked.get(0).getInt("max_tokens"));
        assertEquals("Hello Boss.", streamed(""));
        // One that must think is asked again with the least thinking and more room, and remembered.
        answers.put("own/thinker:free", new Object[]{400, MUST_THINK});
        asked.clear();
        assertEquals("Thought first.", streamed("own/thinker:free"));
        assertEquals("low", asked.get(1).getJSONObject("reasoning").getString("effort"));
        assertTrue(asked.get(1).getInt("max_tokens") >= 4096);
        assertEquals("Thought first.", answer("own/thinker:free"));
        assertEquals(3, asked.size());
    }

    @Test public void aBusyFreeModelIsReplacedAtOnceAndRestsAMinute() throws Exception {
        answers.put(USUAL, new Object[]{429, UPSTREAM});
        answers.put(ANY, new Object[]{200, "From another one."});
        assertEquals("From another one.", streamed(""));
        assertEquals(Arrays.asList(USUAL, ANY), modelsAsked());
        assertEquals("From another one.", answer(""));
        assertEquals("nobody waits for the busy one again", Collections.singletonList(ANY), modelsAsked());
        Map<String, Long> rest = Collections.singletonMap(USUAL, OpenAiClient.REST_MS);
        assertArrayEquals(new String[]{ANY, USUAL}, OpenAiClient.restedLast(new String[]{USUAL, ANY}, rest, 0));
        assertArrayEquals(new String[]{USUAL, ANY}, OpenAiClient.restedLast(new String[]{USUAL, ANY}, rest, OpenAiClient.REST_MS));
    }

    @Test public void aWithdrawnModelOrAnErrorInsideAReplyAsksTheNextOne() throws Exception {
        answers.put("own/gone:free", new Object[]{400, "{\"error\":{\"message\":\"own/gone:free is not a valid model ID\",\"code\":400}}"});
        answers.put(USUAL, new Object[]{200, "{\"error\":{\"message\":\"Upstream error\",\"code\":502}}"});
        answers.put(ANY, new Object[]{200, "Still here."});
        assertEquals("Still here.", answer("own/gone:free"));
        assertEquals(Arrays.asList("own/gone:free", USUAL, ANY), modelsAsked());
        OpenAiClient.resting.clear();
        assertEquals("Still here.", streamed("own/gone:free"));
        assertEquals(Arrays.asList("own/gone:free", USUAL, ANY), modelsAsked());
    }

    @Test public void theAccountsOwnLimitIsNotAskedAgainOfAnotherModel() throws Exception {
        answers.put(ANY, new Object[]{200, "never"});
        for (Object[] limit : new Object[][]{{DAY, Problem.DAILY_LIMIT}, {MINUTE, Problem.RATE_LIMIT}}) {
            answers.put(USUAL, new Object[]{429, limit[0]});
            assertNull(answer(""));
            assertEquals(limit[1], GeminiClient.lastProblem);
            assertEquals("", streamed(""));
            assertEquals(Arrays.asList(USUAL, USUAL), modelsAsked());
        }
    }

    @Test public void aPaidModelNeverHandsTheQuestionToAFreeOne() throws Exception {
        answers.put(USUAL, new Object[]{200, "never"});
        answers.put(ANY, new Object[]{200, "never"});
        answers.put(PAID, new Object[]{402, NO_CREDIT});
        assertNull(answer(PAID));
        assertEquals(Problem.NO_CREDIT, GeminiClient.lastProblem);
        assertEquals(Collections.singletonList(PAID), modelsAsked());
        answers.put(PAID, new Object[]{503, "{\"error\":{\"message\":\"overloaded\",\"code\":503}}"});
        answers.put(AiProvider.PAID_BACKUP, new Object[]{200, "Paid answer."});
        assertEquals("Paid answer.", answer(PAID));
        assertEquals("low", asked.get(1).getJSONObject("reasoning").getString("effort"));
        assertEquals(Arrays.asList(PAID, AiProvider.PAID_BACKUP), modelsAsked());
    }

    @Test public void whenOpenRouterFailsTheGeminiKeyAnswers() throws Exception {
        AiProvider.Choice gemini = new AiProvider.Choice(AiProvider.GEMINI, "", "");
        JSONObject question = request();
        for (Object[] fails : new Object[][]{{429, DAY}, {429, MINUTE}, {429, UPSTREAM}, {402, NO_CREDIT}, {404, PRIVACY}, {401, "{\"error\":{\"message\":\"User not found.\",\"code\":401}}"},
                {503, "{\"error\":{\"message\":\"overloaded\",\"code\":503}}"}}) {
            NextKey.startOver();
            answers.put(USUAL, fails);
            answers.put(ANY, fails);
            for (String first : new String[]{USUAL, "gemini"}) { // the second question goes straight to Gemini
                LiveText out = new LiveText();
                NextKey.stream(AiProvider.OPENROUTER, Collections.singletonList(AiProvider.GEMINI), out, 4000, (p, to, another) -> {
                    GeminiClient.Streamed s = p == AiProvider.GEMINI ? GeminiClient.streamCall(GEMINI_KEY, question, to, 4000) : OpenAiClient.stream(picked(""), KEY, question, to, 4000);
                    return new NextKey.Tried(s, NextKey.stuck(p == AiProvider.GEMINI ? gemini : picked(""), s));
                });
                assertEquals("Gemini here.", out.text());
                List<String> m = modelsAsked();
                assertEquals(String.valueOf(fails[1]), first, m.get(0));
                assertEquals("gemini", m.get(m.size() - 1));
            }
            OpenAiClient.resting.clear();
        }
        NextKey.startOver();
        AiVoice.clearNote();
    }

    @Test public void aFreeGroqKeyAnswersTooWithARoomThatFitsItsLimit() throws Exception {
        AiProvider.Choice groq = new AiProvider.Choice(AiProvider.GROQ, "", "");
        JSONObject brain = request();
        brain.getJSONObject("generationConfig").put("maxOutputTokens", 4096);
        LiveText out = new LiveText();
        assertTrue(OpenAiClient.stream(groq, GROQ_KEY, brain, out, 4000).got);
        assertEquals("Groq here.", out.text());
        assertEquals(16384, asked.get(0).getInt("max_tokens"));
        assertEquals(4400, asked.get(1).getInt("max_tokens"));
        assertEquals("Groq here.", OpenAiClient.generate(groq, GROQ_KEY, brain, 4000, 4000, t -> !t.isEmpty(), null));
        assertEquals("remembered: asked once from now on", 3, asked.size());
    }

    // ---- Reasons, said plainly ----

    @Test public void privacySettingsThatBlockFreeModelsAreNamed() throws Exception {
        answers.put(USUAL, new Object[]{404, PRIVACY});
        answers.put(ANY, new Object[]{404, PRIVACY});
        assertNull(answer(""));
        assertEquals(Problem.PRIVACY, GeminiClient.lastProblem);
        assertEquals(Problem.PRIVACY, OpenAiClient.problemFor(404, "{\"error\":{\"message\":\"No endpoints available matching your guardrail restrictions and data policy\"}}"));
        assertEquals("a model that is really gone", Problem.NO_MODEL, OpenAiClient.problemFor(404, "{\"error\":{\"message\":\"No endpoints found for own/gone:free.\"}}"));
        assertTrue(GeminiClient.problemText(Problem.PRIVACY, AiProvider.OPENROUTER).contains("openrouter.ai/settings/privacy"));
        GeminiClient.Streamed blocked = new GeminiClient.Streamed();
        blocked.code = 404; blocked.error = PRIVACY;
        assertEquals("another saved key is tried", Problem.PRIVACY, NextKey.stuck(picked(""), blocked));
        assertTrue(AiVoice.fallbackWords(AiProvider.OPENROUTER, Problem.PRIVACY, AiProvider.GEMINI).contains("privacy settings"));
    }

    @Test public void freeLimitsAreNotCalledOutOfCredit() {
        assertEquals("the message offers credits, but the free requests ran out", Problem.DAILY_LIMIT, OpenAiClient.problemFor(429, DAY));
        assertEquals(Problem.RATE_LIMIT, OpenAiClient.problemFor(429, MINUTE));
        assertEquals(Problem.RATE_LIMIT, OpenAiClient.problemFor(429, UPSTREAM));
        assertEquals(Problem.NO_CREDIT, OpenAiClient.problemFor(402, NO_CREDIT));
        assertTrue(GeminiClient.problemText(Problem.NO_CREDIT, AiProvider.OPENROUTER).contains("pick a free model"));
        assertFalse(GeminiClient.problemText(Problem.NO_CREDIT, AiProvider.GROK).contains("free model"));
    }

    // ---- Setup and voice ----

    @Test public void setupSaysWhatAFreeKeyGives() {
        assertTrue(AiSetupDialogs.keyNote(AiProvider.OPENROUTER).contains("50 requests a day"));
        assertTrue(AiSetupDialogs.keyNote(AiProvider.OPENROUTER).contains("may keep what Jarvis sends"));
        assertTrue("the voice goes to Google", AiSetupDialogs.keyNote(AiProvider.GEMINI).contains("your voice then goes to Google"));
        assertEquals("", AiSetupDialogs.keyNote(AiProvider.CLAUDE));
        assertEquals("https://openrouter.ai/api/v1/key", Speed.warmUrl(picked(USUAL), "g"));
    }

    @Test public void theModelIsNamedAndChangedByVoice() {
        assertEquals("nemotron-3.5-super-vl", AiVoice.spoken(USUAL));
        assertEquals("gemini-3.6-flash", AiVoice.spoken("gemini-3.6-flash"));
        assertEquals("I'm using your OpenRouter key, model nemotron-3.5-super-vl.", AiVoice.usingWords(AiProvider.OPENROUTER, USUAL));
        assertEquals("Switched to OpenRouter, using your OpenRouter key, any free model.", AiVoice.switchedWords(AiProvider.OPENROUTER, ANY));
        Map<AiProvider, String> models = new EnumMap<>(AiProvider.class);
        for (AiProvider p : AiProvider.values()) models.put(p, p.defaultModel());
        List<AiProvider> saved = Collections.singletonList(AiProvider.OPENROUTER);
        for (String[] say : new String[][]{{"change the model to any free model", ANY}, {"change the model to nemotron 3.5 super vl", USUAL}, {"change the model to grok 4.7", PAID}}) {
            AiVoice.Plan plan = AiVoice.decide(AiVoice.parse(say[0])[2], AiProvider.OPENROUTER, models, saved);
            assertEquals(say[0], say[1], plan.model);
            assertEquals(AiProvider.OPENROUTER, plan.to);
        }
    }
}
