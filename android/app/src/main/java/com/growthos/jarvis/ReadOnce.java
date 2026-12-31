package com.growthos.jarvis;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Speed: a sentence is understood by trying other words and other places to cut it, and every try reads its pieces again. One
 * long sentence read the same 80 pieces 900 times, which took seconds. While one sentence is being read, each piece is read
 * once and then remembered; when the sentence is done, all of it is forgotten.
 */
final class ReadOnce {
    private ReadOnce() { }

    /** The marks "I am trying other words right now" of the rules: while one is set, the same piece can mean something else. */
    private static final List<ThreadLocal<Boolean>> MARKS = new CopyOnWriteArrayList<>();
    private static final ThreadLocal<Map<String, VoiceCommand>> KNOWN = new ThreadLocal<>();

    /** A new mark, not set. */
    static ThreadLocal<Boolean> mark() {
        ThreadLocal<Boolean> m = ThreadLocal.withInitial(() -> false);
        MARKS.add(m);
        return m;
    }

    /** What text means, read by work the first time. how: which reader asks. Each caller gets its own copy, which it may change. */
    static VoiceCommand read(char how, String text, Function<String, VoiceCommand> work) {
        if (text == null) return work.apply(null);
        return together(() -> {
            StringBuilder key = new StringBuilder(text.length() + 16).append(how);
            for (ThreadLocal<Boolean> m : MARKS) key.append(m.get() ? '1' : '0');
            String piece = key.append(' ').append(text).toString();
            VoiceCommand c = KNOWN.get().get(piece);
            if (c == null) {
                c = work.apply(text);
                if (c == null) return null;
                KNOWN.get().put(piece, c);
            }
            return new VoiceCommand(c);
        });
    }

    /** Everything read inside work is remembered until it ends: for a job that reads the same sentence in several ways. */
    static <T> T together(Supplier<T> work) {
        if (KNOWN.get() != null) return work.get();
        KNOWN.set(new HashMap<>());
        try { return work.get(); } finally { KNOWN.remove(); }
    }
}
