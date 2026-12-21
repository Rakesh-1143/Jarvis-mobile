package com.growthos.jarvis;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * Carrying things from one app to another within one screen job, like the Skydive copies' paste key and their notes:
 *  - note: the agent writes down something it read ("price is 499", "order arrives Friday") in the job's scratchpad, which
 *    it sees on every later step, even after the screen changed or another app opened. Gone when the job ends.
 *  - copy: copies an element's text to the clipboard (never a password box, a PIN, OTP or a bare number like a card).
 *  - paste: pastes into a text box what this job copied, never into a password, PIN, OTP, card or account box, and only
 *    after the job copied something itself (so nothing the owner had on the clipboard is pasted by Jarvis).
 */
final class AgentClip {
    static final int MAX_NOTES = 8, NOTE_CHARS = 150;
    static final String COPIED = "Copied to the clipboard: ";

    private AgentClip() { }

    static final String PROMPT = "- note: text = a short fact you read and will need later (a price, a name, an address); you'll see your notes on every later step, "
            + "even in another app. copy: id = an element whose text should be copied to the clipboard. paste: id = a text box to paste what you copied into "
            + "(only after copy in this job). Use these to carry text from one app to another.\n";

    /** Runs note, copy or paste; false for any other action. */
    static boolean act(String action, JSONObject o, boolean sensitive, AgentMore.Host h, AccessibilityNodeInfo node) {
        switch (action) {
            case "note": {
                String n = AgentRules.redact(AgentHistory.cut(o.optString("text", ""), NOTE_CHARS));
                if (n.isEmpty() || AgentRules.saysSecret(n)) { h.log("note: nothing to note"); h.later(0); return true; }
                addNote(h.notes(), n);
                h.log("Noted: " + n);
                h.later(0);
                return true;
            }
            case "copy": copy(node, h); return true;
            case "paste": {
                Runnable go = () -> paste(node, h);
                if (sensitive) h.confirm("I'm about to paste into that box. Shall I, Boss?", go); else go.run();
                return true;
            }
            default: return false;
        }
    }

    private static void copy(AccessibilityNodeInfo node, AgentMore.Host h) {
        if (node != null) node.refresh();
        CharSequence t = node == null ? null : node.getText() != null ? node.getText() : node.getContentDescription();
        String text = t == null ? "" : t.toString().trim();
        String why = node == null ? "no such element" : node.isPassword() ? "a password box is never copied" : copyRefusal(text);
        Context c = WhatsAppSender.service();
        ClipboardManager cb = c == null ? null : (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (why == null && cb == null) why = "no clipboard";
        if (why != null) { h.log("copy: " + why); h.later(0); return; }
        cb.setPrimaryClip(ClipData.newPlainText("KALKI", text));
        addNote(h.notes(), COPIED + AgentRules.redact(AgentHistory.cut(text, 80)));
        h.log("Copied \"" + AgentRules.redact(AgentHistory.cut(text, 60)) + "\"");
        h.later(0);
    }

    private static void paste(AccessibilityNodeInfo box, AgentMore.Host h) {
        if (!h.alive()) return;
        String label = box == null ? "" : WhatsAppSender.label(box) + " " + (box.getHintText() == null ? "" : box.getHintText());
        String why = box == null ? "no such element" : !box.refresh() || !box.isEditable() ? "that isn't a text box" : box.isPassword() ? "never into a password box"
                : pasteRefusal(label, copiedThisJob(h.notes()));
        if (why != null) { h.log("paste: " + why); h.later(200); return; }
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        CharSequence t = box.getText();
        int len = t == null || box.isShowingHintText() ? 0 : t.length();
        Bundle end = new Bundle(); // after what is already there
        end.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, len);
        end.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len);
        box.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, end);
        boolean ok = box.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        h.log("Pasted the copied text" + (ok ? "" : " (failed)"));
        h.later(900);
    }

    // ---------- pure ----------

    private static final Pattern SECRET_BOX = Pattern.compile("(?i).*\\b(?:otp|one[- ]time|verification code|security code|code|pin|mpin|passcode|password|cvv|cvc|card|account|ifsc|upi|aadhaar|aadhar|pan|ssn)\\b.*");

    private static final Pattern CODE_TEXT = Pattern.compile("(?is)(?=.*\\d{4,})(?=.*\\b(?:otp|one[- ]time|verification|code|pin|password|passcode|cvv|card|account)\\b).*");

    /** Why text may not be copied, or null: empty, a PIN/OTP/card-like bare number, or a password/PIN/OTP phrase. */
    static String copyRefusal(String text) {
        if (text == null || text.trim().isEmpty()) return "that element has no text";
        if (AgentRules.saysSecret(text) || CODE_TEXT.matcher(text).matches()) return "it looks like a code or number Jarvis never copies";
        return null;
    }

    /** Why Jarvis may not paste into a box with this label, or null. */
    static String pasteRefusal(String boxLabel, boolean copied) {
        if (!copied) return "copy something in this job first";
        if (boxLabel != null && SECRET_BOX.matcher(boxLabel).matches()) return "never into a code, PIN, card or account box";
        return null;
    }

    static boolean copiedThisJob(List<String> notes) {
        if (notes != null) for (String n : notes) if (n.startsWith(COPIED)) return true;
        return false;
    }

    /** Adds a note; at most MAX_NOTES, the oldest go (a copy note is kept while others go, so paste still works). */
    static void addNote(List<String> notes, String n) {
        if (notes == null || n == null || n.isEmpty()) return;
        if (n.startsWith(COPIED)) notes.removeIf(x -> x.startsWith(COPIED));
        notes.remove(n);
        notes.add(n);
        while (notes.size() > MAX_NOTES) {
            int drop = notes.get(0).startsWith(COPIED) && notes.size() > 1 ? 1 : 0;
            notes.remove(drop);
        }
    }

    /** The scratchpad for the prompt, or "". */
    static String promptLines(List<String> notes) {
        if (notes == null || notes.isEmpty()) return "";
        StringBuilder b = new StringBuilder("Your notes for this job:\n");
        for (String n : notes) b.append("- ").append(n).append('\n');
        return b.toString();
    }
}
