package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;

/** Text helpers for speaking quickly. Plain Java, so it is unit-tested. */
final class SpeechText {
    private SpeechText() { }

    /**
     * Splits a long reply into sentence-sized parts. The phone voice starts the first part at once
     * instead of preparing the whole answer first. Very short sentences are joined to the next one.
     */
    static List<String> parts(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String t = text.trim();
        if (t.isEmpty()) return out;
        if (t.length() <= 120) { out.add(t); return out; }
        StringBuilder cur = new StringBuilder();
        for (String s : t.split("(?<=[.!?;])\\s+")) {
            if (cur.length() > 0) cur.append(' ');
            cur.append(s);
            if (cur.length() >= 40) { out.add(cur.toString()); cur.setLength(0); }
        }
        if (cur.length() > 0) {
            if (!out.isEmpty() && cur.length() < 40) out.set(out.size() - 1, out.get(out.size() - 1) + " " + cur);
            else out.add(cur.toString());
        }
        return out;
    }
}
