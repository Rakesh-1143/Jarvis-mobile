package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Speed-up, like Skyfall's multi-step replies: when the next one or two steps are certain from the same screen
 * ("tap the search box, then type"), the model may plan them in "then", saving a round trip to the AI each.
 * Only tap, type, scroll and back can be planned ahead, never a sensitive step, and each planned tap still passes
 * StepCheck; a planned step whose target looks sensitive is dropped for a fresh look (and the usual "Shall I?").
 */
final class AgentQueue {
    static final int MAX_EXTRA = 2;

    private AgentQueue() { }

    /** The steps planned after this reply's step, in order, stopping at the first one that may not be planned. */
    static List<JSONObject> planned(JSONObject reply) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray then = reply == null ? null : reply.optJSONArray("then");
        if (then == null) return out;
        String first = reply.optString("action", "").trim().toLowerCase(Locale.ROOT);
        if (!plannable(first) || reply.optBoolean("sensitive", false)) return out; // only after a plain step
        for (int i = 0; i < then.length() && out.size() < MAX_EXTRA; i++) {
            JSONObject s = then.optJSONObject(i);
            if (s == null || s.optBoolean("sensitive", false) || !plannable(s.optString("action", "").trim().toLowerCase(Locale.ROOT))) break;
            out.add(s);
        }
        return out;
    }

    static boolean plannable(String action) {
        return "tap".equals(action) || "type".equals(action) || "scroll".equals(action) || "back".equals(action);
    }

    /** The plan goes on only when the step before it worked (it failed, missed, or changed nothing: look again). */
    static boolean lastStepOk(String lastLog) {
        String l = lastLog == null ? "" : lastLog;
        return !(l.contains("(failed)") || l.contains("no such element") || l.contains("no text box") || l.contains("no text given")
                || l.contains("moved or changed") || l.equals(StepCheck.NO_CHANGE) || l.contains("cannot"));
    }

    /**
     * A streamed reply's first step is acted on early only when it already says whether it is sensitive (the model may
     * write "sensitive" after "then"; acting before seeing it could skip the "Shall I?"). Otherwise the whole reply is awaited.
     */
    static boolean earlyOk(String first) {
        try {
            JSONObject o = new JSONObject(first);
            return o.has("sensitive") && !o.optString("action", "").trim().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /** A planned step runs only when its target's words don't look like send, pay, delete and so on. */
    static boolean mayRun(JSONObject step, String targetLabel) {
        return step != null && !step.optBoolean("sensitive", false) && !AgentRules.sensitive(targetLabel == null ? "" : targetLabel);
    }
}
