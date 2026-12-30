package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** The chat on Jarvis's page, answered with the keys saved in Jarvis setup: what is taken from the page, and what goes back. */
public class PageChatTest {
    private static String page(String parts) { return "{\"system\":\"Be kind.\",\"contents\":[{\"role\":\"model\",\"parts\":[{\"text\":\"Hi\"}]},{\"role\":\"user\",\"parts\":[" + parts + "]}]}"; }

    @Test public void theQuestionAndTheInstructionsAreTaken() throws Exception {
        JSONObject b = PageChat.body(page("{\"text\":\"How tall is Everest?\"}"));
        assertEquals("Be kind.", b.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"));
        JSONArray c = b.getJSONArray("contents");
        assertEquals("model", c.getJSONObject(0).getString("role"));
        assertEquals("How tall is Everest?", c.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("text"));
        assertEquals(PageChat.USUAL, b.getJSONObject("generationConfig").getInt("maxOutputTokens"));
        assertNull(PageChat.fileType(b));
        assertEquals(PageChat.LONG, PageChat.body(page("{\"text\":\"An essay\"}").replaceFirst("\\{", "{\"long\":true,")).getJSONObject("generationConfig").getInt("maxOutputTokens"));
    }

    /** Nothing else the page sends reaches the AI: no tools, no settings, no other fields. */
    @Test public void nothingElseIsTaken() throws Exception {
        String json = page("{\"text\":\"hi\",\"thought\":true,\"functionCall\":{\"name\":\"x\"}}").replaceFirst("\\{", "{\"tools\":[{\"google_search\":{}}],\"generationConfig\":{\"responseMimeType\":\"application/json\"},\"model\":\"m\",");
        JSONObject b = PageChat.body(json);
        assertEquals(3, b.length());
        assertEquals("{\"text\":\"hi\"}", b.getJSONArray("contents").getJSONObject(1).getJSONArray("parts").getJSONObject(0).toString());
        assertFalse("an answer to read, not a command: the key in use goes first", NextKey.isCommand(b));
    }

    /** What was looked up goes into the instructions; the page's own ones and the talk stay as they are. */
    @Test public void theLookUpGoesIntoTheInstructions() throws Exception {
        JSONObject b = PageChat.body(page("{\"text\":\"Who won\"},{\"text\":\"the match?\"}"));
        assertEquals("Who won the match?", PageChat.question(b));
        String system = PageChat.system(b);
        assertFalse(system.isEmpty());
        JSONObject with = PageChat.with(b, system + "\nLooked up: India won.");
        assertEquals(system + "\nLooked up: India won.", PageChat.system(with));
        assertEquals(b.getJSONArray("contents").toString(), with.getJSONArray("contents").toString());
        assertEquals(b.getJSONObject("generationConfig").toString(), with.getJSONObject("generationConfig").toString());
        assertEquals("the first request stays as it was", system, PageChat.system(b));
        assertEquals("", PageChat.system(PageChat.body("{\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"hi\"}]}]}")));
    }

    @Test public void whatIsNoQuestionIsRefused() {
        for (String bad : new String[] {null, "", "x", "[]", "{}", "{\"contents\":[]}", "{\"contents\":[{\"role\":\"user\"}]}", "{\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"\"}]}]}"})
            assertNull(bad, PageChat.body(bad));
        assertNull(PageChat.body("{\"contents\":\"" + "x".repeat(PageChat.MAX_CHARS) + "\"}"));
    }

    @Test public void aPhotoStaysAPhotoAndATextFileBecomesWords() throws Exception {
        JSONObject photo = PageChat.body(page("{\"text\":\"What is this?\"},{\"inlineData\":{\"mimeType\":\"image/jpeg\",\"data\":\"QUJD\"}}"));
        assertEquals("image/jpeg", PageChat.fileType(photo));
        assertEquals("QUJD", photo.getJSONArray("contents").getJSONObject(1).getJSONArray("parts").getJSONObject(1).getJSONObject("inlineData").getString("data"));
        String notes = "దోశ, పాలు";
        JSONObject text = PageChat.body(page("{\"inlineData\":{\"mimeType\":\"text/plain\",\"data\":\"" + Base64.getEncoder().encodeToString(notes.getBytes(StandardCharsets.UTF_8)) + "\"}}"));
        assertNull("every AI can read it", PageChat.fileType(text));
        assertEquals(notes, text.getJSONArray("contents").getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("text"));
    }

    /** Groq counts the length asked for against a free key's 8,000 tokens a minute. */
    @Test public void aChatReplyLeavesRoomOnAFreeGroqKey() throws Exception {
        OpenAiClient.Opts o = new OpenAiClient.Opts();
        o.provider = AiProvider.GROQ;
        o.model = "openai/gpt-oss-120b";
        JSONObject sent = OpenAiClient.fromGemini(PageChat.body(page("{\"text\":\"hi\"}")), o);
        assertEquals(4096, sent.optInt("max_tokens", sent.optInt("max_completion_tokens")));
    }

    /** The keys stay in the app: the page gets names and words. */
    @Test public void noKeyGoesToThePage() throws Exception {
        String src = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/PageChat.java")), StandardCharsets.UTF_8);
        for (String line : src.split("\n")) if (line.contains("tell(page")) assertFalse(line, line.contains("key"));
        assertTrue(src.contains("b.append(b.length() == 0 ? \"\" : \", \").append(p.label)"));
        String main = new String(Files.readAllBytes(Paths.get("src/main/java/com/growthos/jarvis/MainActivity.java")), StandardCharsets.UTF_8);
        assertTrue(main.contains("public String aiNames(){return onAppPage?"));
        assertTrue(main.contains("public void askAi(String id,String json){if(!onAppPage)return;"));
        assertTrue("an answer never goes to another page", main.contains("r->{if(onAppPage)dispatch(\"jarvis-native-ai\",r);}"));
    }
}
