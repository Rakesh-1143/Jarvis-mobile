package com.growthos.jarvis;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Reads a server's answer. Shared by the three AI services. */
final class Streams {
    private Streams() { }

    /** Everything in the stream as UTF-8 text, then closes it; "" for null (a refusal without a body has no stream). */
    static String read(InputStream in) throws java.io.IOException {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
