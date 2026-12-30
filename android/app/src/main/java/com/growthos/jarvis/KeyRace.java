package com.growthos.jarvis;

import com.growthos.jarvis.GeminiClient.Problem;
import com.growthos.jarvis.GeminiClient.Streamed;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * One streamed question for several saved AI keys, so a slow service never keeps the owner waiting: when the first one
 * hasn't said a word after a moment, the next key is asked too, and the first to speak is heard. The others are dropped.
 * A key that fails makes way for the next at once. Blocking, for one question; plain Java (KeyRaceTest).
 */
final class KeyRace {
    /** What {@link NextKey} learns from it. One call at a time. */
    interface Score {
        /** p spoke first, ms after it was asked. slower = the ones asked before it that were still silent, and for how long. */
        void won(AiProvider p, long ms, List<AiProvider> slower, List<Long> silentMs);
        void failed(AiProvider p, Problem why);
    }

    /** How often it looks whether the owner still wants the answer. */
    private static final long LOOK_MS = 250;

    private final LiveText out;
    private final NextKey.Stream one;
    private final Score score;
    private final List<Lane> asked = new ArrayList<>();
    private final Deque<Lane> ended = new ArrayDeque<>();
    private Lane winner;
    private int running;

    KeyRace(LiveText out, NextKey.Stream one, Score score) { this.out = out; this.one = one; this.score = score; }

    /** ready = the keys to ask, in order; aloneMs = how long a silent one stays the only one asked. */
    Streamed run(List<AiProvider> ready, long aloneMs) {
        Streamed last = new Streamed();
        int next = 0;
        ask(ready, next++);
        while (true) {
            Lane l = ended(next < ready.size() ? aloneMs : Long.MAX_VALUE);
            if (out.cancelled()) { last.got = true; return last; } // interrupted: nothing more to ask, as after one stream
            if (l == null) { ask(ready, next++); continue; } // silent too long: the next key is asked too
            if (l == winner) return l.how == null ? last : l.how;
            if (l.how != null) last = l.how;
            if (l.stuck != null) score.failed(l.p, l.stuck);
            if (alive()) continue; // another one may still answer
            if (l.how != null && l.stuck == null || next >= ready.size()) return last; // the usual call asks once more
            ask(ready, next++);
        }
    }

    private void ask(List<AiProvider> ready, int i) {
        Lane l = new Lane(ready.get(i), i + 1 < ready.size());
        synchronized (this) { asked.add(l); running++; }
        Speed.AI.execute(l);
    }

    private synchronized boolean alive() { return running > 0 || !ended.isEmpty(); }

    /** The next one that ended: the winner once there is one, else any. Null when the newest stayed silent for aloneMs, or the owner doesn't want the answer any more. */
    private synchronized Lane ended(long aloneMs) {
        while (!out.cancelled()) {
            Lane l = ended.poll();
            if (l != null && (winner == null || l == winner)) return l;
            if (l != null) continue; // a dropped one
            long left = LOOK_MS;
            if (winner == null && aloneMs != Long.MAX_VALUE) {
                left = Math.min(left, aloneMs - asked.get(asked.size() - 1).ms());
                if (left <= 0) return null;
            }
            try { wait(left); } catch (InterruptedException e) { Thread.currentThread().interrupt(); out.cancel(); }
        }
        return null;
    }

    /** The first words of any of them decide: true when these are heard. */
    private synchronized boolean heard(Lane l) {
        if (winner == null) {
            winner = l;
            List<AiProvider> slower = new ArrayList<>();
            List<Long> silent = new ArrayList<>();
            for (Lane x : asked) if (x == l) break; else if (!x.over) { slower.add(x.p); silent.add(x.ms()); }
            score.won(l.p, l.ms(), slower, silent);
        }
        return winner == l;
    }

    private synchronized boolean dropped(Lane l) { return winner != null && winner != l; }

    /** One service being asked; it passes its words on while it is the one that is heard. */
    private final class Lane extends LiveText implements Runnable {
        final AiProvider p;
        private final boolean another;
        private final long since = System.nanoTime();
        Streamed how;
        Problem stuck;
        boolean over;

        Lane(AiProvider p, boolean another) { this.p = p; this.another = another; }

        long ms() { return (System.nanoTime() - since) / 1_000_000; }

        @Override public void run() {
            NextKey.Tried t = null;
            try { t = one.ask(p, this, another); }
            catch (RuntimeException e) { ErrorLog.ignored("KeyRace.ask", e); }
            synchronized (KeyRace.this) {
                over = true;
                running--;
                if (t != null) { how = t.how; stuck = t.stuck; }
                ended.add(this);
                KeyRace.this.notifyAll();
            }
        }

        @Override void add(String chunk) { if (chunk != null && !chunk.isEmpty() && heard(this)) out.add(chunk); }
        @Override boolean cancelled() { return dropped(this) || out.cancelled(); }
        @Override boolean isEmpty() { return dropped(this) || out.isEmpty(); }
        @Override String text() { return dropped(this) ? "" : out.text(); }
    }
}
