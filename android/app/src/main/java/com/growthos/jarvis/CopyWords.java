package com.growthos.jarvis;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The words of the copied voice's engine ({@link CopyModel}): it knows 4,000 pieces of words in English and seven Indian
 * languages. This cuts a sentence into them, the way the model was taught (the "BPE" rules of SentencePiece), and gives what
 * each piece means to the model: a row of 1,024 numbers. Made by voice-copy/build.py. Plain Java (CopyVoiceTest).
 */
final class CopyWords {
    /** How many numbers one step of the model reads, and how many it says. */
    static final int WIDE = 1024, SAID = 32;
    private static final int FIRST = 3; // before it come three that stand for no letters
    /** SentencePiece writes a space as this, also before the first word. */
    private static final char SPACE = '\u2581';

    private final Map<String, Integer> pieces = new HashMap<>();
    private final float[] scale;
    private final byte[] rows;
    /** What the model said last, as it reads it (WIDE rows of SAID); what it reads before its first step; what stands before the voice. */
    final float[] back, first, before;

    CopyWords(File f) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN);
        int mark = b.getInt(), n = b.getInt();
        if (mark != 0x3157434a || b.getInt() != WIDE) throw new IOException("not the words of this voice engine"); // "JCW1"
        for (int i = 0; i < n; i++) {
            byte[] p = new byte[b.get() & 255];
            b.get(p);
            if (i >= FIRST) pieces.put(new String(p, StandardCharsets.UTF_8), i);
        }
        scale = floats(b, n);
        rows = new byte[n * WIDE];
        b.get(rows);
        back = floats(b, WIDE * SAID);
        first = floats(b, SAID);
        before = floats(b, WIDE);
    }

    private static float[] floats(ByteBuffer b, int n) {
        float[] out = new float[n];
        b.asFloatBuffer().get(out);
        b.position(b.position() + 4 * n);
        return out;
    }

    /** The numbers of the pieces of a sentence. What the model has no piece for (an emoji, "@") is left out. */
    int[] ids(String sentence) {
        String t = Normalizer.normalize(sentence, Normalizer.Form.NFKC);
        List<String> s = new ArrayList<>();
        boolean space = true;
        for (int i = 0; i < t.length(); ) {
            int c = t.codePointAt(i);
            i += Character.charCount(c);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) { space = true; continue; }
            int type = Character.getType(c);
            if (type == Character.CONTROL || type == Character.FORMAT) continue; // joiners and the like: nothing to say
            if (space) s.add(String.valueOf(SPACE));
            space = false;
            s.add(new String(Character.toChars(c)));
        }
        // Of all neighbours that make a known piece, the one with the lowest number comes first; until none is left.
        for (;;) {
            int best = Integer.MAX_VALUE, at = -1;
            for (int i = 0; i + 1 < s.size(); i++) {
                Integer id = pieces.get(s.get(i) + s.get(i + 1));
                if (id != null && id < best) { best = id; at = i; }
            }
            if (at < 0) break;
            s.set(at, s.get(at) + s.remove(at + 1));
        }
        int[] out = new int[s.size()];
        int n = 0;
        for (String p : s) { Integer id = pieces.get(p); if (id != null) out[n++] = id; }
        return Arrays.copyOf(out, n);
    }

    /** What the pieces mean to the model, one row after the other. */
    float[] rows(int[] ids) {
        float[] out = new float[ids.length * WIDE];
        for (int i = 0; i < ids.length; i++) for (int k = 0, at = ids[i] * WIDE; k < WIDE; k++) out[i * WIDE + k] = rows[at + k] * scale[ids[i]];
        return out;
    }
}
