package com.growthos.jarvis;

/**
 * An AI answer that is still arriving (streamed from the AI, see {@link GeminiClient#askLiveStream}). One thread adds
 * the words as they come; the voice takes whole sentences with {@link #next}, so Jarvis can start speaking the first
 * sentence of a long web answer while the rest is still being written. Thread-safe.
 */
class LiveText { // not final: the screen agent watches pieces as they arrive (GeminiClient.agentStepStream)
    /** A piece with no sentence end yet is handed out anyway once it is this long, so speech never waits on one long sentence. */
    static final int LONGEST_PIECE = 300;

    private final StringBuilder all = new StringBuilder();
    private int handed; // characters already given to the voice
    private boolean done, cancelled;

    synchronized void add(String chunk) {
        if (done || chunk == null || chunk.isEmpty()) return;
        all.append(chunk);
        notifyAll();
    }

    /** The whole answer has arrived. */
    synchronized void finish() { done = true; notifyAll(); }

    /** Not needed any more (interrupted, or the brain found a job instead): the stream stops reading. */
    synchronized void cancel() { cancelled = true; done = true; notifyAll(); }

    synchronized boolean cancelled() { return cancelled; }

    synchronized boolean isEmpty() { return all.toString().trim().isEmpty(); }

    /** Everything that has arrived so far. */
    synchronized String text() { return all.toString().trim(); }

    /**
     * Waits up to ms for the first whole sentence (or the end of the answer). True when there is something to say;
     * false when nothing came in time, the answer was empty or it was cancelled.
     */
    synchronized boolean awaitStart(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (!done && cut() <= handed) {
            long left = end - System.currentTimeMillis();
            if (left <= 0) break;
            try { wait(left); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        if (cancelled) return false;
        return done ? !all.substring(handed).trim().isEmpty() : cut() > handed;
    }

    /**
     * The next whole sentences to say, waiting up to ms for them. Null when there is nothing more: the answer ended,
     * was cancelled, or stalled for ms (then it is cancelled, so the stream stops).
     */
    synchronized String next(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (!cancelled) {
            int c = done ? all.length() : cut();
            if (c > handed) {
                String piece = all.substring(handed, c).trim();
                handed = c;
                if (!piece.isEmpty()) return piece;
                continue;
            }
            if (done) return null;
            long left = end - System.currentTimeMillis();
            if (left <= 0) { cancel(); return null; }
            try { wait(left); } catch (InterruptedException e) { Thread.currentThread().interrupt(); cancel(); return null; }
        }
        return null;
    }

    /** Where the text not yet handed out can be cut: just after its last sentence end, or at a space in a very long piece. */
    private int cut() {
        int cut = handed;
        for (int i = handed; i < all.length() - 1; i++) {
            char ch = all.charAt(i);
            if ((ch == '.' || ch == '!' || ch == '?' || ch == '।') && Character.isWhitespace(all.charAt(i + 1))) cut = i + 1;
        }
        if (cut == handed && all.length() - handed > LONGEST_PIECE) {
            int space = all.lastIndexOf(" ");
            if (space > handed) cut = space;
        }
        return cut;
    }
}
