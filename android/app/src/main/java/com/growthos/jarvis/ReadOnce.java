package com.growthos.jarvis;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Speed: a sentence is understood by trying other words and other places to cut it, and every try reads its pieces again. One
 * long sentence read the same 80 pieces 900 times, which took seconds. While one sentence is being read, each piece is read
 * once and then remembered; when the sentence is done, all of it is forgotten.
 */
final class ReadOnce {
    private ReadOnce() { }

    /** The marks "I am trying other words right now" of the rules: while one is set, the same piece can mean something else. */
    private static final List<ThreadLocal<Boolean>> MARKS = new CopyOnWriteArrayList<>();
    private static final ThreadLocal<Memory> KNOWN = new ThreadLocal<>();

    private static final class Memory {
        final Map<String, VoiceCommand> read = new HashMap<>();
        final Map<String, String> tidied = new HashMap<>();
    }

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
            Map<String, VoiceCommand> known = KNOWN.get().read;
            VoiceCommand c = known.get(piece);
            if (c == null) {
                c = work.apply(text);
                if (c == null) return null;
                known.put(piece, c);
            }
            return new VoiceCommand(c);
        });
    }

    /** A text put in order by work, which only looks at the text: once for each while a sentence is being read. */
    static String tidied(String text, UnaryOperator<String> work) {
        Memory m = KNOWN.get();
        if (m == null || text == null) return work.apply(text);
        String t = m.tidied.get(text);
        if (t == null) m.tidied.put(text, t = work.apply(text));
        return t;
    }

    /** Everything read inside work is remembered until it ends: for a job that reads the same sentence in several ways. */
    static <T> T together(Supplier<T> work) {
        if (KNOWN.get() != null) return work.get();
        KNOWN.set(new Memory());
        try { return work.get(); } finally { KNOWN.remove(); }
    }
}
