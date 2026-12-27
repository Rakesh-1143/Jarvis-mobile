package com.growthos.jarvis;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A connection to Google's live speech-to-text (Gemini Transcribe Live): sound goes out while the owner speaks, a guess
 * comes back about every half second, and the final words after each pause. https://ai.google.dev/gemini-api/docs/live-api/live-transcribe
 */
final class LiveLine extends LiveSocket implements LiveHearing.Line {
    /** The newest model first; the one before it is used when a key can't use the newest. Both are in Google's free tier. */
    static final String[] MODELS = {"gemini-transcribe-live-1", "gemini-3.5-transcribe-live"};
    /** English as spoken in India, Hindi and Telugu, also mixed in one sentence. */
    static final String[] LANGUAGES = {"en-IN", "hi-IN", "te-IN"};

    private final ConcurrentLinkedQueue<LiveHearing.News> news = new ConcurrentLinkedQueue<>();

    /** names = words to expect (app names), or null to send only what is needed. */
    LiveLine(String key, String model, List<String> names) {
        super(setup(model, names));
        connect(key);
    }

    static String setup(String model, List<String> names) {
        try {
            JSONObject hear = new JSONObject();
            if (names != null) hear.put("languageCodes", new JSONArray(java.util.Arrays.asList(LANGUAGES))).put("customVocabulary", new JSONArray(names));
            return new JSONObject().put("setup", new JSONObject().put("model", "models/" + model)
                    .put("generationConfig", new JSONObject().put("responseModalities", new JSONArray().put("TEXT")))
                    .put("inputAudioTranscription", hear)).toString();
        } catch (JSONException e) { throw new IllegalStateException(e); } // only names and numbers go in: can't happen
    }

    @Override void said(JSONObject m) throws JSONException {
        if (m.has("setupComplete")) news.add(LiveHearing.News.READY);
        JSONObject c = m.optJSONObject("serverContent");
        if (c == null) return;
        JSONObject guess = c.optJSONObject("interimInputTranscription"), words = c.optJSONObject("inputTranscription");
        if (guess != null) news.add(LiveHearing.News.guess(guess.optString("text")));
        if (words != null) news.add(LiveHearing.News.words(words.optString("text")));
        if (c.optBoolean("turnComplete") || c.optBoolean("generationComplete")) news.add(LiveHearing.News.END);
    }

    @Override void lost(LiveHearing.Why why) { news.add(LiveHearing.News.lost(why)); }

    @Override public LiveHearing.News next() { return news.poll(); }
}
