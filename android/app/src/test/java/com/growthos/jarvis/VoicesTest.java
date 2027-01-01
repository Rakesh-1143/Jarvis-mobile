package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Jarvis's voices: the ready ones, a voice file, how an answer is cut, its sound, and other people's words in it. */
public class VoicesTest {
    // ---- The ready voices ----

    @Test public void tenVoicesEachOnce() {
        Set<String> ids = new HashSet<>(), live = new HashSet<>();
        Set<Integer> rows = new HashSet<>();
        int women = 0;
        for (VoiceList.Voice v : VoiceList.ALL) { ids.add(v.id); live.add(v.live); rows.add(v.row); if (v.woman) women++; assertSame(v, VoiceList.byId(v.id)); assertTrue(v.row >= 0 && v.row < 10); assertEquals("rows 0 to 4 are the women", v.row < 5, v.woman); }
        assertEquals(10, ids.size());
        assertEquals(10, live.size());
        assertEquals(10, rows.size());
        assertEquals(5, women);
        assertNull(VoiceList.byId("phone"));
    }

    @Test public void oneAfterTheOther() {
        Set<String> seen = new HashSet<>();
        String id = "phone";
        for (int i = 0; i < 10; i++) { id = VoiceList.after(id).id; seen.add(id); }
        assertEquals(10, seen.size());
        assertEquals("james", VoiceList.after("olivia").id);
        assertEquals("sarah", VoiceList.after("james", true).id);
        assertEquals("lily", VoiceList.after("sarah", true).id);
        assertEquals("alex", VoiceList.after("sarah", false).id);
        assertEquals("james", VoiceList.after("phone", false).id);
    }

    @Test public void aNewVoiceIsNeverTheLastOne() {
        for (VoiceList.Voice v : VoiceList.ALL) for (int n = -3; n < 40; n++) assertNotEquals(v.id, VoiceList.another(v.id, n));
        Set<String> seen = new HashSet<>();
        for (int n = 0; n < 10; n++) seen.add(VoiceList.another("mine", n));
        assertEquals(10, seen.size());
    }

    @Test public void theFilesToDownload() {
        assertEquals(145_287_515L, VoicePack.bytes());
        assertEquals("145\u00a0MB", VoicePack.size());
        for (String[] f : VoicePack.FILES) { assertTrue(f[2].matches("[0-9a-f]{64}")); assertFalse(f[0].contains("/")); }
    }

    // ---- A voice file ----

    private static String file(int rows, int wide, int paceRows, double tone) throws Exception {
        JSONArray a = new JSONArray(), p = new JSONArray();
        for (int r = 0; r < rows; r++) { JSONArray x = new JSONArray(); for (int i = 0; i < wide; i++) x.put(tone); a.put(x); }
        for (int r = 0; r < paceRows; r++) { JSONArray x = new JSONArray(); for (int i = 0; i < 16; i++) x.put(0.1 * r); p.put(x); }
        return new JSONObject().put("style_ttl", new JSONObject().put("data", new JSONArray().put(a)).put("dims", new JSONArray("[1," + rows + "," + wide + "]")))
                .put("style_dp", new JSONObject().put("data", new JSONArray().put(p)).put("dims", new JSONArray("[1," + paceRows + ",16]"))).toString();
    }

    private static String refused(String json) { try { VoiceStyle.read(json); return null; } catch (IllegalArgumentException e) { return e.getMessage(); } }

    @Test public void readsAVoiceFileAndRefusesOthers() throws Exception {
        VoiceStyle v = VoiceStyle.read(file(50, 256, 8, 1 / 16.0));
        assertEquals(VoiceStyle.TONE, v.tone.length);
        assertEquals(VoiceStyle.PACE, v.pace.length);
        assertEquals(1 / 16f, v.tone[12799], 1e-6);
        assertEquals(0.7f, v.pace[127], 1e-6);
        assertEquals("this is not a voice file for Jarvis", refused("hello"));
        assertEquals("this is not a voice file for Jarvis", refused("{\"a\":1}"));
        assertEquals("this voice file is for another version of the voice engine", refused(file(50, 128, 8, 1 / 16.0)));
        assertEquals("this voice file is for another version of the voice engine", refused(file(50, 256, 9, 1 / 16.0)));
        assertEquals("the numbers in this voice file are damaged", refused(file(50, 256, 8, 0)));
        assertEquals("the numbers in this voice file are damaged", refused(file(50, 256, 8, 25)));
    }

    @Test public void findsAVoiceInTheEnginesFile() {
        int voices = 3, tone = VoiceStyle.TONE, pace = VoiceStyle.PACE;
        ByteBuffer b = ByteBuffer.allocate(48 + 4 * voices * (tone + pace)).order(ByteOrder.LITTLE_ENDIAN);
        for (long n : new long[]{voices, 50, 256, voices, 8, 16}) b.putLong(n);
        for (int v = 0; v < voices; v++) for (int i = 0; i < tone; i++) b.putFloat(v + i / 100000f);
        for (int v = 0; v < voices; v++) for (int i = 0; i < pace; i++) b.putFloat(10 * v + i / 1000f);
        VoiceStyle s = VoiceStyle.ready(b.array(), 2);
        assertEquals(2f, s.tone[0], 1e-6);
        assertEquals(2.12799f, s.tone[tone - 1], 1e-4);
        assertEquals(20f, s.pace[0], 1e-6);
        assertEquals(20.127f, s.pace[pace - 1], 1e-4);
        for (int row : new int[]{-1, 3}) try { VoiceStyle.ready(b.array(), row); fail(); } catch (IllegalArgumentException e) { assertNotNull(e.getMessage()); }
        try { VoiceStyle.ready(Arrays.copyOf(b.array(), b.capacity() - 4), 0); fail(); } catch (IllegalArgumentException e) { assertNotNull(e.getMessage()); }
    }

    // ---- An answer in pieces ----

    private static String cut(String t) { return String.join(" | ", VoiceWords.pieces(t)); }

    @Test public void sentencesOneByOne() {
        assertEquals("", cut(null));
        assertEquals("", cut("  "));
        assertEquals("Okay Boss, | the alarm is set for seven thirty in the morning.", cut("Okay Boss, the alarm is set for seven thirty in the morning."));
        assertEquals("Message sent, Boss.", cut("Message sent, Boss."));
        assertEquals("It is raining in Hyderabad now. | Take an umbrella with you today.", cut("It is raining in Hyderabad now. Take an umbrella with you today."));
        assertEquals("Dr. Rao called you at 4 p.m. and A. R. Rahman's song no. 5 is on.", cut("Dr. Rao called you at 4 p.m. and A. R. Rahman's song no. 5 is on."));
        assertEquals("कल बारिश होगी। छाता ले जाइए।", cut("कल बारिश होगी। छाता ले जाइए।"));
    }

    @Test public void nothingIsLostAndNothingIsTooLong() {
        String t = "Boss, here is the news. The government has announced that the new metro line between the airport and the old city, which was planned for many years, will open next month and that tickets for the first week are free for all students and for everybody older than sixty. "
                + "Ok. Rain is expected. In other news the cricket team won by five wickets, the captain said that he was very happy with the bowlers; the next match is on Sunday at seven thirty in the evening and it will be shown on all the usual channels without any break for advertisements";
        StringBuilder all = new StringBuilder();
        for (String p : VoiceWords.pieces(t)) { assertTrue(p, p.length() <= VoiceWords.LONGEST + 30); all.append(all.length() == 0 ? "" : " ").append(p); }
        assertEquals(t, all.toString());
        String noSpaces = new String(new char[500]).replace('\0', 'a');
        assertEquals(noSpaces, String.join("", VoiceWords.pieces(noSpaces)));
    }

    @Test public void lettersTheEngineKnows() {
        assertEquals("<en>It's 5-6 \"ok\"</en>", VoiceWords.marked("It’s 5–6 “ok”", "en"));
        assertEquals("<en>Yes Boss?</en>", VoiceWords.marked("Yes Boss ?", "en"));
        assertEquals("", VoiceWords.marked("  ", "en"));
        int[] table = new int[65536];
        Arrays.fill(table, -1);
        for (char c : "<en>/hi.".toCharArray()) table[c] = c;
        assertArrayEquals(new long[]{'<', 'e', 'n', '>', 'h', 'i', '.', '<', '/', 'e', 'n', '>'}, VoiceWords.letters("<en>hi✨.</en>", table));
        assertNull("only marks: nothing to say", VoiceWords.letters("<en>...</en>", table));
    }

    @Test public void languageOfAPiece() {
        assertEquals("en", VoiceWords.language("Here it is, Boss.", null));
        assertEquals("hi", VoiceWords.language("आज बारिश होगी।", "hi"));
        assertEquals("an English sentence in a Hindi answer", "en", VoiceWords.language("Take an umbrella.", "hi"));
        assertEquals("a Hindi sentence in an English answer", "hi", VoiceWords.language("आज बारिश होगी।", null));
        assertEquals("only a number: as the rest", "hi", VoiceWords.language("250.", "hi"));
        assertEquals("one voice says all of a Telugu answer", "te", VoiceWords.language("Okay Boss,", "te"));
    }

    @Test public void wordsTheEngineCantRead() {
        int[] table = new int[65536];
        java.util.Arrays.fill(table, -1);
        for (int c = 0; c < 0x300; c++) table[c] = c;
        for (int c = 0x900; c < 0x980; c++) table[c] = c;
        table['\u0C30'] = 5;
        table['\u0C35'] = 6;
        table['\u0C3F'] = 7;
        assertTrue("it knows the letters, but not how to read them", VoiceWords.strange("The name is రవి.", table));
        assertTrue(VoiceWords.strange("Peace is שלום.", table));
        assertFalse(VoiceWords.strange("Rain is बारिश in Hindi ✨ 50% “ok” é ॐ", table));
        assertEquals("<hi>ओम नमः शिवाय।</hi>", VoiceWords.marked("ॐ नमः शिवाय।", "hi"));
    }

    // ---- Its sound ----

    private static float[] tone(int silence, int speech, int after, float loud) {
        float[] s = new float[silence + speech + after];
        for (int i = 0; i < speech; i++) s[silence + i] = loud * (float) Math.sin(i * 2 * Math.PI * 200 / VoiceModel.RATE);
        return s;
    }

    private static double level(short[] s) { double sum = 0; int n = 0; for (int i = 6000; i < s.length - 9000; i++, n++) sum += (double) s[i] * s[i]; return Math.sqrt(sum / n) / 32768; }

    @Test public void silenceGoesAndEveryVoiceIsAsLoud() {
        short[] quiet = VoiceSound.finished(tone(20000, 44100, 25000, 0.06f)), loud = VoiceSound.finished(tone(20000, 44100, 25000, 0.5f));
        assertTrue("" + quiet.length, quiet.length > 44100 && quiet.length < 44100 + 9000);
        assertEquals(0.13, level(quiet), 0.01);
        assertEquals(0.13, level(loud), 0.01);
        assertEquals("begins at nothing, so there is no click", 0, quiet[0], 30);
        assertEquals(0, quiet[quiet.length - 1], 30);
        assertTrue("only silence stays short", VoiceSound.finished(new float[30000]).length < 1000);
    }

    @Test public void peaksAreBentNotCut() {
        float[] s = tone(3000, 44100, 3000, 0.1f);
        for (int i = 10000; i < 40000; i += 4000) s[i] = 0.9f; // clicks far above the rest
        int most = 0;
        for (short x : VoiceSound.finished(s)) most = Math.max(most, Math.abs(x));
        assertTrue("" + most, most > 25000 && most < 32768);
    }

    @Test public void aBreathBetweenSentences() {
        assertTrue(VoiceSound.pause("It rains.").length > VoiceSound.pause("Okay Boss,").length);
        assertTrue(VoiceSound.pause("Okay Boss,").length > VoiceSound.pause("and then").length);
    }

    @Test public void aSlowPhoneGetsFewerRounds() {
        assertEquals(VoiceModel.ROUNDS, VoiceModel.rounds(0));
        assertEquals(VoiceModel.ROUNDS, VoiceModel.rounds(0.5f));
        assertEquals(VoiceModel.ROUNDS - 1, VoiceModel.rounds(0.8f));
        assertEquals(VoiceModel.FEWEST, VoiceModel.rounds(1.2f));
    }

    // ---- Other people's words ----

    @Test public void wordsOfOthersAreMarked() {
        String t = "WhatsApp, Ravi: " + Quoted.by("Ravi", "on my way") + ". " + "Amma: " + Quoted.by("Amma", "come home") + ".";
        assertEquals("WhatsApp, Ravi: on my way. Amma: come home.", Quoted.plain(t));
        List<String> parts = new ArrayList<>();
        for (Quoted.Part p : Quoted.parts(t)) parts.add((p.who == null ? "-" : p.who) + "=" + p.words);
        assertEquals("[-=WhatsApp, Ravi: , Ravi=on my way, -=. Amma: , Amma=come home, -=.]", parts.toString());
        assertEquals("plain text stays as it is", "Hello.", Quoted.plain("Hello."));
        assertNull(Quoted.plain(null));
        assertEquals("", Quoted.by("Ravi", ""));
        assertEquals("a mark inside a message can't open another voice", "ab", Quoted.plain(Quoted.by("x", "a" + Quoted.by("y", "b"))));
        assertEquals(1, Quoted.parts(Quoted.by("x", "a" + Quoted.by("y", "b"))).size());
        assertEquals("one mark alone does no harm", "ab", Quoted.plain("a\u2069b"));
        assertEquals("cut off in the middle", "a b", Quoted.plain("a \u2068Ravi\u2063b"));
    }

    @Test public void theSameVoiceForTheSamePerson() {
        for (String who : new String[]{"Ravi", "Priya", "Boss", "+91 98765 43210", "Family", ""}) for (VoiceList.Voice v : VoiceList.ALL) {
            String other = Quoted.voice(who, v.id);
            assertNotEquals("never Jarvis's own", v.id, other);
            assertNotNull(VoiceList.byId(other));
            assertEquals(other, Quoted.voice(" " + who.toUpperCase(java.util.Locale.ROOT), v.id));
        }
        for (String who : new String[]{"Amma", "My Akka", "Lakshmi aunty"}) for (String now : new String[]{"mine", "sarah", "lily", "james"}) assertTrue(who, VoiceList.byId(Quoted.voice(who, now)).woman);
        for (String who : new String[]{"Nanna", "Ravi Anna", "Suresh uncle"}) for (String now : new String[]{"mine", "sam", "alex", "emily"}) assertFalse(who, VoiceList.byId(Quoted.voice(who, now)).woman);
    }

    @Test public void whoWroteIt() {
        assertEquals("Ravi", Quoted.name("Ravi"));
        assertEquals("Ravi", Quoted.name("Ravi (2 messages)"));
        assertEquals("Ravi", Quoted.name("Family: Ravi"));
        assertEquals("Ravi", Quoted.name("Family (3 messages): Ravi"));
    }

    @Test public void aChatReadAloud() {
        List<String[]> rows = Arrays.asList(new String[]{"Ravi", "where are you?"}, new String[]{"", "on the way"}, new String[]{"Ravi", "ok"});
        assertEquals("Ravi: where are you? You: on the way. Ravi: ok", OpenChat.say(rows, 5));
        List<String> who = new ArrayList<>();
        for (Quoted.Part p : Quoted.parts(OpenChat.marked(rows, 5))) if (p.who != null) who.add(p.who + "=" + p.words);
        assertEquals("[Ravi=where are you?, =on the way, Ravi=ok]", who.toString());
    }
}
