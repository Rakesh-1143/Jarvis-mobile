package com.growthos.jarvis;

import org.json.JSONObject;

/**
 * Faster replies, like Skyfall's line-by-line execution: while the AI's reply streams in, the first step is acted on
 * as soon as it is complete (the model writes "then" last), and the planned steps join when the reply ends.
 */
final class AgentStream {
    private AgentStream() { }

    /** The first step as JSON once the streamed text has reached its "then" list, else null. */
    static String firstStep(String partial) {
        if (partial == null) return null;
        int a = partial.indexOf('{');
        if (a < 0) return null;
        int depth = 0;
        boolean str = false, esc = false;
        for (int i = a; i < partial.length(); i++) {
            char ch = partial.charAt(i);
            if (str) { if (esc) esc = false; else if (ch == '\\') esc = true; else if (ch == '"') str = false; continue; }
            if (ch == '"') {
                if (depth == 1 && partial.startsWith("\"then\"", i)) {
                    String head = partial.substring(a, i).trim();
                    if (head.endsWith(",")) head = head.substring(0, head.length() - 1);
                    String step = head + "}";
                    try { return new JSONObject(step).optString("action", "").isEmpty() ? null : step; } catch (Exception e) { return null; }
                }
                str = true;
            } else if (ch == '{' || ch == '[') depth++;
            else if (ch == '}' || ch == ']') depth--;
        }
        return null;
    }
}
