package com.growthos.jarvis;

import java.util.Base64;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A connection for the live translator ({@link Interpret}) with Google's real-time translation model: speech in any of its
 * languages goes in, and the same in one language comes out as voice and words, while the speaker still talks.
 * https://aistudio.google.com/docs/live-api/live-translate.md
 */
final class InterpretLine extends LiveSocket implements Interpret.Line {
    /** Google's translation models, the newest first. Both are part of the free tier. */
    static final String[] MODELS = {"gemini-4-live-translate", "gemini-3.5-live-translate-preview"};
    /** The voices for the owner and for the other person, so it is clear who is meant. */
    private static final String[] VOICES = {"Charon", "Kore", "Charon"};

    private final ConcurrentLinkedQueue<Interpret.News> news = new ConcurrentLinkedQueue<>();

    InterpretLine(String key, String setup) {
        super(setup);
        connect(key);
    }

    /** Everything that is said, into one language (its code). into = for whom, plain = only what is needed, after the service refused more. */
    static String translate(String model, int into, String language, boolean plain) {
        try {
            return setup(model, new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"))
                    .put("translationConfig", new JSONObject().put("targetLanguageCode", language)), into, plain, null);
        } catch (JSONException e) { throw new IllegalStateException(e); } // only text and lists go in: can't happen
    }

    /** Both directions over one connection, by the model Jarvis talks with. */
    static String both(String owner, String other, boolean plain) {
        try {
            return setup(TalkLine.MODEL, new JSONObject().put("responseModalities", new JSONArray().put("AUDIO")), Interpret.BOTH, plain, rules(InterpretWords.name(owner), InterpretWords.name(other)));
        } catch (JSONException e) { throw new IllegalStateException(e); } // only text and lists go in: can't happen
    }

    private static String setup(String model, JSONObject config, int into, boolean plain, String rules) throws JSONException {
        if (!plain) config.put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject().put("prebuiltVoiceConfig", new JSONObject().put("voiceName", VOICES[into]))));
        JSONObject setup = new JSONObject().put("model", "models/" + model).put("generationConfig", config)
                .put("inputAudioTranscription", new JSONObject()).put("outputAudioTranscription", new JSONObject());
        if (rules != null) setup.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", rules))));
        return new JSONObject().put("setup", setup).toString();
    }

    static String rules(String owner, String other) {
        return "You are an interpreter between two people who talk with each other in the same room. One speaks " + owner + ", the other " + other + ".\n"
                + "- What you hear in " + owner + ", say in " + other + ". What you hear in " + other + ", or in any other language, say in " + owner + ".\n"
                + "- Say only the translation, as the speaker would say it (\"I\" stays \"I\"), with the same tone, numbers and names. Nothing before or after it.\n"
                + "- You are not part of the talk. A question is for the other person: translate it, never answer it. The same with requests, thanks and greetings.\n"
                + "- If you hear no words, say nothing.";
    }

    @Override void said(JSONObject m) throws JSONException {
        if (m.has("setupComplete")) news.add(Interpret.News.READY);
        if (m.has("goAway")) news.add(Interpret.News.LEAVING);
        JSONObject c = m.optJSONObject("serverContent");
        if (c == null) return;
        JSONObject heard = c.optJSONObject("inputTranscription"), said = c.optJSONObject("outputTranscription"), turn = c.optJSONObject("modelTurn");
        if (heard != null && !heard.optString("text").isEmpty()) news.add(Interpret.News.heard(heard.optString("text")));
        if (said != null && !said.optString("text").isEmpty()) news.add(Interpret.News.said(said.optString("text")));
        JSONArray parts = turn == null ? null : turn.optJSONArray("parts");
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject d = parts.getJSONObject(i).optJSONObject("inlineData");
            byte[] pcm = d == null ? new byte[0] : Base64.getDecoder().decode(d.optString("data"));
            if (pcm.length > 4) news.add(Interpret.News.sound(pcm)); // the first piece can be empty
        }
    }

    @Override void lost(LiveHearing.Why why) { news.add(Interpret.News.lost(why)); }

    @Override public Interpret.News next() { return news.poll(); }
}
