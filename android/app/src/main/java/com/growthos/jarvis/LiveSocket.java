package com.growthos.jarvis;

import java.io.IOException;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * One connection to Google's Live API (a WebSocket that carries sound and words both ways), used by {@link LiveLine}
 * (hearing) and {@link TalkLine} (live talk). It works with the owner's own Gemini key, which goes only to Google's own
 * address, in a header, never in the address itself. The words and the sound are never logged.
 */
abstract class LiveSocket extends WebSocketListener {
    /** Google's address for live sessions. Only unit tests change it. */
    static volatile String address = "https://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";

    private static OkHttpClient client;

    private static synchronized OkHttpClient client() {
        if (client == null) client = new OkHttpClient.Builder()
                .connectTimeout(4, TimeUnit.SECONDS).writeTimeout(10, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS)
                .pingInterval(15, TimeUnit.SECONDS) // notices a connection that died silently (the phone left the Wi-Fi)
                .build();
        return client;
    }

    /** Makes the first connection quicker: what every connection needs is loaded before "Hey Jarvis" is said. Not on the main thread. */
    static void warmUp() { client(); }

    private final String setup;
    private volatile WebSocket socket;
    /** Closed here, or already reported as lost: nothing later counts. */
    private volatile boolean over;

    LiveSocket(String setup) { this.setup = setup; }

    /** Starts connecting. News comes on another thread. */
    final void connect(String key) {
        socket = client().newWebSocket(new Request.Builder().url(address).header("x-goog-api-key", key).build(), this);
    }

    /** One message from the service. */
    abstract void said(JSONObject message) throws JSONException;

    /** The connection failed or ended without being asked to. */
    abstract void lost(LiveHearing.Why why);

    /** Sends 16 kHz sound. */
    public void sound(short[] pcm) { send("{\"realtimeInput\":{\"audio\":{\"data\":\"" + base64(pcm) + "\",\"mimeType\":\"audio/pcm;rate=16000\"}}}"); }

    /** No more is being said for now: the service finishes the words at once. More sound may follow. */
    public void finish() { send("{\"realtimeInput\":{\"audioStreamEnd\":true}}"); }

    final void send(String json) { if (!over && !socket.send(json)) end(socket, LiveHearing.Why.DROPPED); }

    public long waiting() { return socket.queueSize(); }

    /** When a connection was closed last (System.nanoTime), 0 = none yet. */
    private static volatile long closedAt;

    /** How long ago that was: Google takes longer to answer on one that is made right after. */
    static long closedAgoMs() { return closedAt == 0 ? Long.MAX_VALUE / 2 : (System.nanoTime() - closedAt) / 1_000_000; }

    public void close() {
        over = true;
        closedAt = System.nanoTime();
        if (socket.queueSize() > 0 || !socket.close(1000, null)) socket.cancel(); // sound that was not sent yet never goes out
    }

    /** s = this connection: it can fail before {@link #connect} has returned. */
    private void end(WebSocket s, LiveHearing.Why why) {
        synchronized (this) { if (over) return; over = true; }
        s.cancel();
        lost(why);
    }

    @Override public final void onOpen(WebSocket s, Response r) { s.send(setup); }

    @Override public final void onMessage(WebSocket s, String text) {
        if (over) return;
        try { said(new JSONObject(text)); }
        catch (JSONException e) { ErrorLog.ignored("LiveSocket.onMessage", new IllegalStateException("not the expected JSON")); } // never the text itself
    }

    /** Google sends its JSON as binary messages. */
    @Override public final void onMessage(WebSocket s, ByteString bytes) { onMessage(s, bytes.utf8()); }

    @Override public final void onClosing(WebSocket s, int code, String reason) { end(s, why(code, reason)); }

    @Override public final void onFailure(WebSocket s, Throwable t, Response r) {
        end(s, r == null ? LiveHearing.Why.NO_CONNECTION : r.code() == 403 && AiKeys.unverified(403, start(r)) ? LiveHearing.Why.UNVERIFIED : whyHttp(r.code()));
    }

    /** The first words of a refusal. */
    private static String start(Response r) {
        try { return r.peekBody(4000).string(); }
        catch (IOException e) { ErrorLog.ignored("LiveSocket.start", e); return ""; }
    }

    /**
     * What a refused connection means. A bad key is told after connecting ({@link #why}), so a plain "no" comes from the
     * network in between (a login page on public Wi-Fi). 409, 500, 503: Google is busy, often just after another
     * connection has closed, and the next try works.
     */
    static LiveHearing.Why whyHttp(int code) { return code == 429 ? LiveHearing.Why.LIMIT : code == 404 ? LiveHearing.Why.NOT_SERVED : code == 409 || code == 500 || code == 503 ? LiveHearing.Why.DROPPED : LiveHearing.Why.NO_CONNECTION; }

    /** What a closed connection means, from the reason Google gives. */
    static LiveHearing.Why why(int code, String reason) {
        String r = reason == null ? "" : reason.toLowerCase(Locale.ROOT);
        if (r.contains("must be verified") || r.contains("verification_required")) return LiveHearing.Why.UNVERIFIED;
        if (r.contains("api key") || r.contains("api_key") || r.contains("permission") || r.contains("unauthenticated") || r.contains("credential") || r.contains("suspended") || r.contains("blocked")) return LiveHearing.Why.BAD_KEY;
        if (r.contains("quota") || r.contains("exhausted") || r.contains("rate limit") || r.contains("too many") || r.contains("credits")) return LiveHearing.Why.LIMIT;
        if (r.contains("not found") || r.contains("not supported") || r.contains("not available") || r.contains("location") || r.contains("billing")) return LiveHearing.Why.NOT_SERVED;
        return code == 1007 || code == 1003 || r.contains("invalid") ? LiveHearing.Why.REFUSED : LiveHearing.Why.DROPPED;
    }

    static String base64(short[] pcm) {
        byte[] b = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) { b[2 * i] = (byte) pcm[i]; b[2 * i + 1] = (byte) (pcm[i] >> 8); }
        return Base64.getEncoder().encodeToString(b);
    }
}
