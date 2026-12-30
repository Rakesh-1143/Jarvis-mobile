package com.growthos.jarvis;

/**
 * When the live speech service failed, it rests for a while and the phone's own ears are used, so no command waits for a
 * service that can't answer. A refused key rests until another key is saved. Plain Java, unit-tested.
 */
final class LiveRest {
    private static final long MINUTE = 60_000L;

    private LiveHearing.Why why;
    private String key = "";
    private long since, forMs;
    private int inRow;

    /** It failed with this key (only its fingerprint, {@link AiKeys#fingerprint}); now = milliseconds since the phone started. */
    synchronized void failed(LiveHearing.Why w, String keyPrint, long now) {
        inRow = keyPrint.equals(key) ? Math.min(inRow + 1, 5) : 1;
        why = w;
        key = keyPrint;
        since = now;
        switch (w) {
            case BAD_KEY: forMs = Long.MAX_VALUE; break;
            case UNVERIFIED: forMs = MINUTE; break; // once the owner has done it, it works
            case NOT_SERVED: case REFUSED: forMs = 6 * 60 * MINUTE; break;
            case LIMIT: forMs = 10 * MINUTE * inRow; break; // the free limit: per minute, or per day
            default: forMs = MINUTE << inRow - 1; // no internet to speak of: 1, 2, 4, 8, 16 minutes
        }
    }

    synchronized void worked() { why = null; inRow = 0; }

    /** Why it rests now, or null when it can be used with this key. */
    synchronized LiveHearing.Why resting(String keyPrint, long now) { return why != null && keyPrint.equals(key) && now - since < forMs ? why : null; }
}
