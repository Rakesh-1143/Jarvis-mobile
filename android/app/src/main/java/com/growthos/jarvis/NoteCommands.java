package com.growthos.jarvis;

import java.util.List;

/** Deletes one note or all of them, always after a yes: a deleted note can't come back. {@link NoteWords} has the words. */
final class NoteCommands {
    private final WakeWordService s;

    NoteCommands(WakeWordService s) { this.s = s; }

    void delete(String heard, String which) {
        if (which.equals("last!")) { changeLast(heard); return; }
        List<String[]> all = Notes.all(s), hits = NoteWords.pick(all, which);
        if (hits.isEmpty()) {
            s.remember(heard, "no such note: " + which);
            s.say(all.isEmpty() ? "Boss, you have no notes." : which.startsWith("about:") ? "Boss, I didn't find a note about " + which.substring(6) + "."
                    : all.size() == 1 ? "Boss, you have only one note." : "Boss, you have only " + all.size() + " notes.", s::endInteraction);
            return;
        }
        boolean every = which.isEmpty() && all.size() > 1;
        String[] one = hits.get(0);
        s.say(every ? "Delete all your " + all.size() + " notes, Boss?" : "Your note says: " + one[1].trim() + ". Delete it, Boss?", () -> s.listen(r -> {
            boolean yes = false;
            for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
            if (!yes) { s.remember(heard, every ? "notes kept" : "note kept"); s.say(every ? "Okay Boss, I kept them." : "Okay Boss, I kept it.", s::endInteraction); return; }
            try {
                if (every) Notes.clear(s); else Notes.remove(s, one);
                s.remember(heard, every ? "notes deleted" : "note deleted");
                s.say(every ? "All notes deleted, Boss." : "Deleted, Boss.", s::endInteraction);
            } catch (Exception ex) { s.remember(heard, "note not deleted: " + ex); s.say("Boss, I couldn't delete it.", s::endInteraction); }
        }));
    }

    /** "change it to …" right after a note: the new words are saved next, so the note just made goes without a question. */
    private void changeLast(String heard) {
        List<String[]> all = Notes.all(s);
        try { if (!all.isEmpty()) { Notes.remove(s, all.get(0)); s.remember(heard, "note taken off to change it"); } } catch (Exception ex) { ErrorLog.ignored("NoteCommands.changeLast", ex); }
        s.endInteraction();
    }
}
