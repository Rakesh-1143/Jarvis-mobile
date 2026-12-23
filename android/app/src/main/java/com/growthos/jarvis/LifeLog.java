package com.growthos.jarvis;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.JSONArray;
import org.json.JSONException;

/**
 * Small things people forget, kept by voice on the phone only: money lent and borrowed ({@link MoneyOwed}), medicine
 * taken ({@link MedLog}), where things were kept ({@link KeptAt}) and birthdays ({@link Birthdays}) and when a chore was last done ({@link LastTime}); plus "choose for me"
 * and times tables ({@link Chooser}). No internet, no AI, nothing running in the background: a file is read only when asked.
 */
final class LifeLog {
    private LifeLog() { }

    /** {type, target, message} for a sentence one of these understands, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() < 6 || t.length() > 140) return null;
        String[] r = MoneyOwed.parse(t); if (r != null) return r; // "i lent ravi 500", "who owes me money"
        r = MedLog.parse(t); if (r != null) return r;             // "i took my bp tablet", "did i take my medicine today"
        r = Birthdays.parse(t); if (r != null) return r;          // "ravi's birthday is on 5 march", "whose birthday is next"
        r = KeptAt.parse(t); if (r != null) return r;             // "i kept my passport in the top drawer"
        r = LastTime.parse(t); if (r != null) return r;           // "i changed the gas cylinder", "when did i last ...", "my gym streak"
        return Chooser.parse(t);                                  // "tea or coffee, you choose", "7 times table"
    }

    /** Runs "moto14:life" on the main thread. The payload starts with which helper it is for. */
    static void run(WakeWordService s, String heard, String payload, Runnable done) {
        int cut = payload.indexOf('|');
        String who = payload.substring(0, cut), rest = payload.substring(cut + 1), words;
        try {
            switch (who) {
                case "owed": words = MoneyOwed.answer(s, rest, System.currentTimeMillis()); break;
                case "med": words = MedLog.answer(s, rest, System.currentTimeMillis()); break;
                case "bday": words = Birthdays.answer(Memory.all(s), rest, java.time.LocalDate.now()); break;
                case "last": words = LastTime.answer(s, rest, System.currentTimeMillis()); break;
                default: words = Chooser.answer(rest, new java.util.Random());
            }
            s.remember(heard, who.equals("owed") ? "loan notes" : who.equals("med") ? "medicine log" : who.equals("bday") ? "birthdays" : who.equals("last") ? "last time log" : "chose for you");
        } catch (IOException | JSONException e) {
            s.remember(heard, who + " log failed: " + e);
            words = "Sorry Boss, I couldn't open or save that on the phone, so nothing was changed.";
        }
        s.say(words, done);
    }

    static String[] info(String payload) { return new String[]{"INFO", "moto14:life", payload}; }

    /** The saved list, empty when nothing was saved yet. An unreadable file is an error, never silently started over. */
    static JSONArray load(Context c, String name) throws IOException, JSONException {
        File f = new File(c.getFilesDir(), name);
        return f.exists() ? new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)) : new JSONArray();
    }

    /** Written beside the old file and then swapped in, so a phone that dies half way keeps the old list. */
    static void save(Context c, String name, JSONArray a) throws IOException {
        File tmp = new File(c.getFilesDir(), name + ".tmp");
        Files.write(tmp.toPath(), a.toString().getBytes(StandardCharsets.UTF_8));
        if (!tmp.renameTo(new File(c.getFilesDir(), name))) throw new IOException("could not save " + name);
    }

    static String cap(String w) { return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1); }

    /** "ravi kumar" → "Ravi Kumar"; "my brother" → "your brother". */
    static String name(String who) {
        if (who.startsWith("my ")) return "your " + who.substring(3);
        StringBuilder b = new StringBuilder();
        for (String w : who.split(" ")) b.append(b.length() == 0 ? "" : " ").append(cap(w));
        return b.toString();
    }
}
