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
    /**
     * Google's translation models, both free. The older one comes first. The newer one is quicker and words it better, but
     * it is made for a speech without pauses: measured in December 2026, it lost the first word after a pause in every
     * fourth sentence (the older one in none of 54), and its voice repeated an earlier sentence when a new one began like
     * it (36 of 60, the older one 0 of 22). Two people who talk make a pause after every sentence.
     * https://discuss.ai.google.dev/t/bug-gemini-4-live-translate-drops-or-misrecognizes-first-words-after-pauses-regression-from-3-5/215384
     * https://discuss.ai.google.dev/t/bug-gemini-4-live-translate-audio-replays-previous-turn-mumbles-on-repeated-sentence-prefixes-outputtranscription-is-right/212159
     */
    static final String[] MODELS = {"gemini-3.5-live-translate-preview", "gemini-4-live-translate"};
    /** What a connection can be made with, tried one after the other when Google refuses it: each model with everything ({@link #way} 0, 2), then with only what is needed (1, 3). */
    static final int WAYS = 2 * MODELS.length, BOTH_WAYS = 2;
    /** The voices for the owner and for the other person, so it is clear who is meant. */
    private static final String[] VOICES = {"Charon", "Kore", "Charon"};

    private final ConcurrentLinkedQueue<Interpret.News> news = new ConcurrentLinkedQueue<>();

    InterpretLine(String key, String setup) {
        super(setup);
        connect(key);
    }

    static String way(int way, int into, String owner, String other) {
        return into == Interpret.BOTH ? both(owner, other, way % 2 == 1) : translate(MODELS[way / 2], into, owner, other, way % 2 == 1);
    }

    /** What it was made with, for the list under "Microphone" in Jarvis setup. */
    static String name(int way, boolean one) { return (one ? TalkLine.MODEL : MODELS[way / 2]) + (way % 2 == 1 ? ", plain" : ""); }

    /**
     * Everything that is said, into the language of one of the two (their codes). into = for whom, plain = only what is
     * needed, after the service refused more.
     */
    static String translate(String model, int into, String owner, String other, boolean plain) {
        try {
            return setup(model, new JSONObject().put("translationConfig", new JSONObject().put("targetLanguageCode", into == Interpret.OWNER ? owner : other)), into, owner, other, plain).toString();
        } catch (JSONException e) { throw new IllegalStateException(e); } // only text and lists go in: can't happen
    }

    /** Both directions over one connection, by the model Jarvis talks with. */
    static String both(String owner, String other, boolean plain) {
        try {
            JSONObject all = setup(TalkLine.MODEL, new JSONObject(), Interpret.BOTH, owner, other, plain), setup = all.getJSONObject("setup");
            setup.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", rules(InterpretWords.name(owner), InterpretWords.name(other))))));
            if (!plain) setup.put("realtimeInputConfig", new JSONObject().put("activityHandling", "NO_INTERRUPTION")); // who speaks on after a breath doesn't cut their own translation off
            return all.toString();
        } catch (JSONException e) { throw new IllegalStateException(e); } // only text and lists go in: can't happen
    }

    private static JSONObject setup(String model, JSONObject config, int into, String owner, String other, boolean plain) throws JSONException {
        config.put("responseModalities", new JSONArray().put("AUDIO"));
        JSONObject heard = new JSONObject();
        if (!plain) {
            config.put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject().put("prebuiltVoiceConfig", new JSONObject().put("voiceName", VOICES[into]))));
            heard.put("languageCodes", new JSONArray(InterpretWords.expected(owner, other))); // else a short sentence can be taken for any language
        }
        return new JSONObject().put("setup", new JSONObject().put("model", "models/" + model).put("generationConfig", config)
                .put("inputAudioTranscription", heard).put("outputAudioTranscription", new JSONObject()));
    }

    static String rules(String owner, String other) {
        return "You are an interpreter between two people who talk with each other in the same room. One speaks " + owner + ", the other " + other + ".\n"
                + "- What you hear in " + owner + ", say in " + other + ". What you hear in " + other + ", or in any other language, say in " + owner + ".\n"
                + "- Say only the translation, as the speaker would say it (\"I\" stays \"I\"), with the same tone, numbers and names. Nothing before or after it, and never which language it is.\n"
                + "- You are not part of the talk. A question is for the other person: translate it, never answer it. The same with requests, thanks and greetings.\n"
                + "- If you hear no words, say nothing.";
    }

    @Override void said(JSONObject m) throws JSONException {
        if (m.has("setupComplete")) news.add(Interpret.News.READY);
        if (m.has("goAway")) news.add(Interpret.News.LEAVING);
        JSONObject c = m.optJSONObject("serverContent");
        if (c == null) return;
        JSONObject heard = c.optJSONObject("inputTranscription"), said = c.optJSONObject("outputTranscription"), turn = c.optJSONObject("modelTurn");
        if (heard != null && !heard.optString("text").isEmpty()) news.add(Interpret.News.heard(heard.optString("text"), heard.optString("languageCode")));
        if (said != null && !said.optString("text").isEmpty()) news.add(Interpret.News.said(said.optString("text")));
        JSONArray parts = turn == null ? null : turn.optJSONArray("parts");
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject d = parts.getJSONObject(i).optJSONObject("inlineData");
            byte[] pcm = d == null ? new byte[0] : Base64.getDecoder().decode(d.optString("data"));
            if (pcm.length > 4) news.add(Interpret.News.sound(pcm)); // the first piece can be empty
        }
        if (c.optBoolean("turnComplete") || c.optBoolean("generationComplete")) news.add(Interpret.News.DONE);
    }

    @Override void lost(LiveHearing.Why why) { news.add(Interpret.News.lost(why)); }

    @Override public Interpret.News next() { return news.poll(); }
}
