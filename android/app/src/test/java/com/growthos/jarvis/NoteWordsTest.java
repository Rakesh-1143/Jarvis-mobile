package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** "Delete the last note" and its other wordings: the right note is meant, and nothing else is taken for it. */
public class NoteWordsTest {
    private static void gone(String said, String which) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, VoiceCommand.Type.CLEAR_NOTES, c.type);
        assertEquals(said, which, c.target);
    }

    @Test public void oneNote() {
        for (String s : new String[]{"delete the last note", "Hey Jarvis, delete my last note", "remove the latest note please", "erase that note", "delete the note", "delete the note I just made",
                "last note delete karo", "aakhri note hata do", "pichla note mita do", "last note delete cheyyi", "chivari note teesey", "note delete cheyyi", "delete the first note", "delete note 1"}) gone(s, "last");
        for (String s : new String[]{"delete note 2", "delete note number two", "delete the second note", "note 2 delete karo", "doosra note hata do", "rendo note teeseyyi"}) gone(s, "2");
        gone("delete my oldest note", "oldest");
        for (String s : new String[]{"delete the note about milk", "remove my milk note", "milk wala note delete karo", "milk note teesey", "delete the note that says milk"}) gone(s, "about:milk");
        gone("gas booking gurinchi note delete cheyyi", "about:gas booking");
    }

    @Test public void allOfThem() {
        for (String s : new String[]{"delete all my notes", "clear my notes", "erase all the notes", "mere saare notes delete karo", "mere notes delete karo", "naa notes anni teesey", "notes delete cheyyi"}) gone(s, "");
    }

    @Test public void otherWordsStayWhatTheyAre() {
        assertEquals("a note to buy a delete key", VoiceCommand.Type.NOTE, VoiceCommand.parse("take a note delete the old photos").type);
        assertEquals(VoiceCommand.Type.NOTE, VoiceCommand.parse("note down remove the cover").type);
        assertNull(NoteWords.deleting("delete the voice note"));
        assertNull(NoteWords.deleting("delete ravi voice note"));
        assertEquals("about:rent", NoteWords.deleting("delete the rent note"));
        assertNull(NoteWords.deleting("delete all my reminders"));
        assertNull(NoteWords.deleting("send a note to ravi"));
        assertEquals(VoiceCommand.Type.READ_NOTES, VoiceCommand.parse("how many notes do I have").type);
        assertEquals(VoiceCommand.Type.READ_NOTES, VoiceCommand.parse("read my last note").type);
    }

    @Test public void theRightOneIsPicked() {
        List<String[]> n = new ArrayList<>(Arrays.asList(new String[]{"31 Dec, 9:00 AM", "gas booking number 1234"}, new String[]{"30 Dec, 9:00 AM", "buy milk"}, new String[]{"29 Dec, 9:00 AM", "milk bill 300"}));
        assertEquals("gas booking number 1234", NoteWords.pick(n, "last").get(0)[1]);
        assertEquals("buy milk", NoteWords.pick(n, "2").get(0)[1]);
        assertEquals("milk bill 300", NoteWords.pick(n, "oldest").get(0)[1]);
        assertEquals("the newest about milk", "buy milk", NoteWords.pick(n, "about:milk").get(0)[1]);
        assertEquals(0, NoteWords.pick(n, "4").size());
        assertEquals(0, NoteWords.pick(n, "about:rent").size());
        assertEquals(3, NoteWords.pick(n, "").size());
        assertEquals(0, NoteWords.pick(new ArrayList<>(), "last").size());
    }

    @Test public void undoAfterANoteAsksAboutThatNote() {
        VoiceCommand u = Refer.undo(VoiceCommand.parse("take a note buy milk"), null, null);
        assertEquals(VoiceCommand.Type.CLEAR_NOTES, u.type);
        assertEquals("last", u.target);
    }

    @Test public void theOnlineAiCanNameOneNote() {
        assertEquals("last", BrainCommands.fromBrain("CLEAR_NOTES", "last", "").target);
        assertEquals("about:milk", BrainCommands.fromBrain("CLEAR_NOTES", "about:Milk", "").target);
        assertEquals("never all of them by mistake", "about:milk", BrainCommands.fromBrain("CLEAR_NOTES", "milk", "").target);
        assertEquals("", BrainCommands.fromBrain("CLEAR_NOTES", "", "").target);
    }
}
