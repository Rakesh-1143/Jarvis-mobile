package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

/** The copy of the owner's voice, all but the engine itself: how words are written for it, its pieces of words, and the sound in and out. */
public class CopyVoiceTest {
    // ---- English words in Telugu letters ----

    /** A few lines of the real list (voice-copy/words.txt), in the order of their letters. */
    private static final CopySpell SPELL = new CopySpell(ByteBuffer.wrap((
            "a\tఎ\nalarm\tఅలారం\nam\tఅ్యామ్\nan\tఅన్\nand\tఅండ్\napp\tఅ్యాప్\nat\tఎట్\nboss\tబాస్\ncall\tకాల్\nclass\tక్లాస్\ndon't\tడోంట్\nemail\tఈమెయిల్\nfor\tఫర్\nin\tఇన్\nis\tఇज़్\nit\tఇట్\nmeeting\tమీటింగ్\nokay\tఓకే\non\tఆన్\n"
                    + "otp\tఓటీపీ\npay\tపే\nper\tపర్\npercent\tపర్సెంట్\nphone\tఫోన్\nrupees\tరుపీస్\nsms\tఎస్ఎంఎస్\nthe\tద\nus\tఅస్\nyou\tయు\nzoom\tज़ూమ్\n").getBytes(StandardCharsets.UTF_8)));

    private static String en(String t) { return SPELL.ready(t, "en"); }
    private static String te(String t) { return SPELL.ready(t, "te"); }
    private static String hi(String t) { return SPELL.ready(t, "hi"); }

    @Test public void everyWordOfTheListIsFound() {
        assertEquals("ఎ", SPELL.find("a"));
        assertEquals("the one after a", "అలారం", SPELL.find("alarm"));
        assertEquals("అన్", SPELL.find("an"));
        assertEquals("అండ్", SPELL.find("and"));
        assertEquals("the last one", "ज़ూమ్", SPELL.find("zoom"));
        for (String none : new String[]{"", "aa", "andy", "al", "zoo", "zoomed", "Ravi", "0"}) assertNull(none, SPELL.find(none));
    }

    @Test public void englishInTeluguLetters() {
        assertEquals("ఓకే బాస్, ద ఫోన్ ఇज़్ ఆన్.", en("Okay Boss, the phone is on."));
        assertEquals("\"the\" before a vowel", "ది అలారం ఇज़్ ఇన్ ది అ్యాప్.", en("The alarm is in the app"));
        assertEquals("డోంట్ కాల్!", en("Don't call!"));
        assertEquals("a question stays one", "ఇज़్ ఇట్ ఆన్?", en("Is it on?"));
        assertEquals("quotes, brackets and dashes", "కాల్, ఆన్ ఇట్, ఇన్ ఇట్.", en("“Call” (on it) — in it…"));
        assertEquals("the country, not \"us\"", "ద యూఎస్.", en("the US"));
        assertEquals("but all in capitals is only loud", "ద ఫోన్ ఇज़్ ఆన్ అండ్ యు కాల్ అస్.", en("THE PHONE IS ON AND YOU CALL US."));
        assertEquals("two names in one word", "ఫోన్ పే.", en("PhonePe"));
        assertEquals("more than one, and what belongs to it", "ఫోన్స్, బాస్స్.", en("phones, boss's"));
        assertEquals("letters one by one", "హెచ్డీఎఫ్సీ.", en("HDFC"));
        assertEquals("Café is cafe", en("Cafe"), en("Café"));
        assertEquals("only marks: nothing to say", ".", en("..."));
    }

    @Test public void namesThatAreInNoList() {
        assertEquals("వెంకతేష్", CopySpell.sounds("venkatesh"));
        assertEquals("శ్రీలత", CopySpell.sounds("srilatha"));
        assertEquals("రెద్ది", CopySpell.sounds("reddy"));
        assertEquals("చైతన్య", CopySpell.sounds("chaitanya"));
        assertEquals("నాంపల్లి", CopySpell.sounds("naampally"));
    }

    @Test public void englishInAHindiSentence() {
        assertEquals("आपका फोन आन है।", hi("आपका phone on है।"));
        assertEquals("यह ऐप है.", hi("यह app है"));
        assertEquals("ज़ूम करो.", hi("zoom करो"));
    }

    @Test public void howLongASentenceMayTake() {
        assertEquals("a vowel by itself counts too", 6, CopySpell.beats("ద ఫోన్ ఇస్ ఆన్ లె"));
        assertEquals(4, CopySpell.beats("नमस्ते"));
        assertTrue(CopySpell.longest("అ, అ, అ.") > CopySpell.longest("అ అ అ."));
        assertTrue("half a minute is the most the engine keeps in mind", CopySpell.longest(new String(new char[60]).replace('\0', 'క')) < 400);
    }

    // ---- Telugu numbers ----

    @Test public void teluguNumbers() {
        String[][] all = {
                {"₹250 డెబిట్ అయ్యింది.", "రెండు వందల యాభై రూపాయలు డెబిట్ అయ్యింది."},
                {"₹1 మిగిలింది.", "ఒక రూపాయి మిగిలింది."},
                {"₹1,50,000 కావాలి.", "లక్షా యాభై వేల రూపాయలు కావాలి."},
                {"₹2 కోట్లు వచ్చాయి.", "రెండు కోట్ల రూపాయలు వచ్చాయి."},
                {"మీటింగ్ 7:30 PM కి ఉంది.", "మీటింగ్ రాత్రి ఏడున్నరకి ఉంది."},
                {"రైలు 5:45.", "రైలు ఐదు నలభై ఐదు."},
                {"7:00 గంటలకు రండి.", "ఏడు గంటలకు రండి."},
                {"1:00 కి భోజనం.", "ఒంటి గంటకి భోజనం."},
                {"8 am కి లేపు.", "ఉదయం ఎనిమిది గంటలకి లేపు."},
                {"ఈరోజు 1/1/2027.", "ఈరోజు జనవరి ఒకటి, రెండు వేల ఇరవై ఏడు."},
                {"2వ వరుస, 20వ తేదీ.", "రెండవ వరుస, ఇరవయ్యవ తేదీ."},
                {"1947 లో.", "పంతొమ్మిది వందల నలభై ఏడు లో."},
                {"200 మంది, 1 గంట, 21 కుర్చీలు.", "రెండు వందల మంది, ఒక గంట, ఇరవై ఒక్క కుర్చీలు."},
                {"15% ఉంది.", "పదిహేను శాతం ఉంది."},
                {"-5 డిగ్రీలు.", "మైనస్ ఐదు డిగ్రీలు."},
                {"10-15 నిమిషాలు.", "పది నుంచి పదిహేను నిమిషాలు."},
                {"3.5 kg బియ్యం.", "మూడు పాయింట్ ఐదు కిలోలు బియ్యం."},
                {"OTP 5521.", "OTP ఐదు ఐదు రెండు ఒకటి."},
                {"౫ రోజులు.", "ఐదు రోజులు."},
                {"ఏమీ లేదు.", "ఏమీ లేదు."},
        };
        for (String[] a : all) assertEquals(a[0], a[1], SayTelugu.numbers(a[0]));
        assertEquals("a phone number digit by digit", "తొమ్మిది ఎనిమిది ఏడు ఆరు ఐదు, నాలుగు మూడు రెండు ఒకటి సున్నా.", SayTelugu.numbers("9876543210."));
        for (long n = 0; n < 200_000_000; n = n < 2100 ? n + 1 : n * 7 / 5 + 3) for (boolean b : new boolean[]{false, true}) assertFalse("" + n, SayTelugu.words(n, b).isEmpty());
    }

    @Test public void englishWordsInATeluguSentence() {
        assertEquals("మీ మీటింగ్ పది గంటలకు, ఫోన్ నలభై ఐదు శాతం.", te("మీ meeting 10:00 గంటలకు, phone 45%."));
        assertEquals("ఓటీపీ ఐదు ఐదు రెండు ఒకటి.", te("OTP 5521"));
    }

    // ---- The pieces of words the engine knows ----

    /** A small copy_words.bin: numbers 3 and up are pieces, the lower the sooner two parts are joined. */
    private static File table(String... pieces) throws IOException {
        int n = pieces.length + 3, wide = CopyWords.WIDE;
        ByteBuffer b = ByteBuffer.allocate(12 + n * 32 + 4 * n + n * wide + 4 * (wide * CopyWords.SAID + CopyWords.SAID + wide)).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x3157434a).putInt(n).putInt(wide).put(new byte[3]);
        for (String p : pieces) { byte[] x = p.getBytes(StandardCharsets.UTF_8); b.put((byte) x.length).put(x); }
        for (int i = 0; i < n; i++) b.putFloat(i);
        for (int i = 0; i < n; i++) for (int k = 0; k < wide; k++) b.put((byte) (k % 100 - 50));
        for (int i = 0; i < wide * CopyWords.SAID + CopyWords.SAID + wide; i++) b.putFloat(i);
        File f = File.createTempFile("words", ".bin");
        f.deleteOnExit();
        Files.write(f.toPath(), Arrays.copyOf(b.array(), b.position()));
        return f;
    }

    @Test public void wordsAreCutAsTheEngineWasTaught() throws Exception {
        CopyWords w = new CopyWords(table("్\u200c", "lo", "▁h", "ell", "el", "▁", "h", "e", "l", "o", "మ", "ా", "మా", "ి", "▁hell"));
        assertArrayEquals("\"el\" is known, but \"lo\" comes first", new int[]{5, 7, 4}, w.ids("hello"));
        assertArrayEquals(new int[0], w.ids(" \n "));
        assertArrayEquals("one space before each word, however many there are", w.ids("he he"), w.ids("  he \t he "));
        assertArrayEquals("what it does not know is left out", w.ids("he"), w.ids("he✨"));
        assertArrayEquals("wide letters are the same letters", w.ids("he"), w.ids("ｈｅ"));
        assertArrayEquals(new int[]{8, 15}, w.ids("మా"));
        float[] rows = w.rows(new int[]{4, 5});
        assertEquals(2 * CopyWords.WIDE, rows.length);
        assertEquals(4 * -50f, rows[0], 0);
        assertEquals(5 * -49f, rows[CopyWords.WIDE + 1], 0);
        assertEquals(CopyWords.WIDE * CopyWords.SAID, w.first[0], 0);
        assertEquals(CopyWords.WIDE * CopyWords.SAID + CopyWords.SAID, w.before[0], 0);
    }

    @Test public void anotherFileIsRefused() throws Exception {
        File f = File.createTempFile("words", ".bin");
        f.deleteOnExit();
        Files.write(f.toPath(), new byte[64]);
        try { new CopyWords(f); fail(); } catch (IOException e) { assertNotNull(e.getMessage()); }
    }

    // ---- A recording ----

    private static final int RATE = CopyModel.RATE;

    /** Something like speech: syllables of a voice, with pauses. lengths = seconds of speech, silence, speech, ... */
    private static float[] talk(float loud, float noise, double... lengths) {
        List<float[]> out = new ArrayList<>();
        Random r = new Random(1);
        boolean speech = true;
        double at = 0;
        for (double l : lengths) {
            float[] s = new float[(int) (l * RATE)];
            for (int i = 0; i < s.length; i++) {
                s[i] = noise * (float) r.nextGaussian();
                at += 2 * Math.PI * 140 / RATE;
                if (speech) s[i] += loud * (float) ((0.75 + 0.25 * Math.sin(i * 2 * Math.PI * 4 / RATE)) * (Math.sin(at) + 0.5 * Math.sin(3 * at)));
            }
            out.add(s);
            speech = !speech;
        }
        return CopySound.join(out);
    }

    @Test public void partsOfARecording() {
        float[] s = talk(0.2f, 0.0005f, 2.1, 0.4, 2, 0.5, 1.8, 0.3, 2.4, 0.6, 2.2, 0.4, 1.9);
        List<float[]> parts = CopySound.parts(s, 8);
        assertTrue("" + parts.size(), parts.size() >= 3 && parts.size() <= 8);
        for (float[] p : parts) { float sec = p.length / (float) RATE; assertTrue("" + sec, sec >= 3.1 && sec <= 5.5); }
        assertEquals("no more than wanted", 2, CopySound.parts(s, 2).size());
        assertEquals("too short", 0, CopySound.parts(talk(0.2f, 0.0005f, 2.5), 8).size());
        assertEquals("only now and then a word", 0, CopySound.parts(talk(0.2f, 0.0005f, 0.3, 3, 0.3, 3, 0.3, 3, 0.3), 8).size());
        parts = CopySound.parts(talk(0.2f, 0.0005f, 16), 8);
        assertTrue("somebody who never pauses: several parts all the same, " + parts.size(), parts.size() >= 5);
        for (float[] p : parts) { float sec = p.length / (float) RATE; assertTrue("" + sec, sec >= 3.1 && sec <= 5.5); }
        assertFalse("even when it is short", CopySound.parts(talk(0.2f, 0.0005f, 5), 8).isEmpty());
        assertEquals(0, CopySound.parts(new float[0], 8).size());
        float[] harsh = talk(0.2f, 0.0005f, 4, 0.5, 4);
        for (int i = 0; i < 4 * RATE; i++) harsh[i] = Math.max(-1, Math.min(1, harsh[i] * 12));
        for (float[] p : CopySound.parts(harsh, 1)) for (float x : p) assertTrue("the part that was too loud for the microphone is not the first choice", Math.abs(x) < 0.9);
    }

    @Test public void anExampleForTheEngine() {
        for (float loud : new float[]{0.02f, 0.4f}) {
            float[] s = CopySound.example(talk(loud, 0, 4, 1));
            assertEquals("whole steps", 0, s.length % CopyModel.STEP);
            assertTrue("the silence behind it is gone, but for a moment", s.length < 4.3 * RATE && s.length > 4.05 * RATE);
            double sum = 0;
            for (int i = 0; i < 4 * RATE; i++) sum += s[i] * s[i];
            assertEquals(0.055, Math.sqrt(sum / (4 * RATE)), 0.004);
            assertEquals(0, s[s.length - 1], 0);
        }
        assertEquals("silence does not make a voice quieter", CopySound.level(talk(0.1f, 0, 3)), CopySound.level(talk(0.1f, 0, 1.5, 2, 1.5)), 0.003);
    }

    @Test public void oneRateFromAnother() {
        for (int[] r : new int[][]{{48_000, 24_000}, {44_100, 24_000}, {24_000, 44_100}, {16_000, 24_000}, {24_000, 16_000}}) {
            float[] s = new float[r[0]];
            for (int i = 0; i < s.length; i++) s[i] = (float) Math.sin(2 * Math.PI * 1000 * i / r[0]);
            float[] at = CopySound.resampled(s, r[0], r[1]);
            assertEquals(r[1], at.length, 1);
            for (int i = 200; i < at.length - 200; i++) assertEquals(r[0] + " to " + r[1] + " at " + i, Math.sin(2 * Math.PI * 1000 * i / r[1]), at[i], 0.002);
            CopySound.Rate p = new CopySound.Rate(r[0], r[1]);
            List<float[]> parts = new ArrayList<>();
            for (int i = 0; i < s.length; i += 777) parts.add(p.more(Arrays.copyOfRange(s, i, Math.min(s.length, i + 777)), false));
            parts.add(p.more(new float[0], true));
            assertArrayEquals("the same piece by piece", at, CopySound.join(parts), 1e-6f);
        }
        float[] high = new float[48_000];
        for (int i = 0; i < high.length; i++) high[i] = (float) Math.sin(2 * Math.PI * 15_000 * i / 48_000);
        high = CopySound.resampled(high, 48_000, 24_000);
        for (int i = 200; i < high.length - 200; i++) assertEquals("what the lower rate can't hold is gone, not folded back", 0, high[i], 0.002);
    }

    // ---- Reading a sentence aloud ----

    private static int heard(CopySound.Turn t, float[] s, int rate) {
        short[] pcm = CopySound.pcm(CopySound.resampled(s, RATE, rate));
        int step = rate / 20;
        for (int i = 0; i + step <= pcm.length; i += step) if (t.more(Arrays.copyOfRange(pcm, i, i + step), step)) return (i + step) * 1000 / rate;
        return -1;
    }

    @Test public void aSentenceEndsByItself() {
        for (int rate : new int[]{48_000, 44_100, 16_000}) {
            CopySound.Turn t = new CopySound.Turn(rate);
            int at = heard(t, talk(0.1f, 0.001f, 0, 0.8, 1.6, 0.6, 1.5, 3), rate);
            assertTrue("after 4.5 s of reading with a pause in it: " + at, at > 5400 && at < 6000);
            assertEquals(3.1f, t.speech(), 0.2f);
            assertTrue(t.clear() > 30);
            assertFalse(t.harsh());
            assertEquals("the sentence, and a little silence around it", 3.7f + 0.36f, t.sound().length / (float) RATE, 0.1f);
        }
        CopySound.Turn none = new CopySound.Turn(48_000);
        assertEquals("nobody speaks", -1, heard(none, talk(0, 0.003f, 8), 48_000));
        assertTrue("" + none.speech(), none.speech() < 1);
        CopySound.Turn loud = new CopySound.Turn(48_000);
        float[] s = talk(3f, 0.001f, 3, 2);
        for (int i = 0; i < s.length; i++) s[i] = Math.max(-1, Math.min(1, s[i]));
        heard(loud, s, 48_000);
        assertTrue(loud.harsh());
    }

    // ---- What is heard ----

    private static short[] played(float[] s, float speed, int piece) {
        CopySound.Heard h = new CopySound.Heard(CopySound.level(s), speed, true);
        List<short[]> out = new ArrayList<>();
        int n = 0;
        for (int i = 0; i < s.length; i += piece) { short[] x = h.more(Arrays.copyOfRange(s, i, Math.min(s.length, i + piece))); out.add(x); n += x.length; }
        short[] end = h.end();
        out.add(end);
        short[] all = new short[n + end.length];
        n = 0;
        for (short[] x : out) { System.arraycopy(x, 0, all, n, x.length); n += x.length; }
        return all;
    }

    /** How loud a tone is when it is heard, against how it was said. */
    private static double heard(int hertz) { return heard(hertz, true); }

    private static double heard(int hertz, boolean dull) {
        float[] s = new float[RATE];
        for (int i = 0; i < RATE; i++) s[i] = 0.05f * (float) Math.sin(2 * Math.PI * hertz * i / RATE);
        short[] out = new CopySound.Heard(VoiceSound.LOUD, 1, dull).more(s);
        double sum = 0;
        for (int i = VoiceModel.RATE / 5; i < VoiceModel.RATE * 4 / 5; i++) sum += (double) out[i] * out[i];
        return 20 * Math.log10(Math.sqrt(sum / (VoiceModel.RATE * 3 / 5)) / 32768 / (0.05 / Math.sqrt(2)));
    }

    @Test public void theVoiceIsAsClearAsItWas() {
        assertEquals("deep sounds stay as they are", 0, heard(200), 0.15);
        assertEquals(2, heard(2000), 0.2);
        assertEquals("the engine makes high ones too soft", 5.7, heard(8000), 0.3);
        assertEquals("but not the one that learned the owner's voice", 0, heard(8000, false), 0.3);
    }

    @Test public void silenceIsShortAndTheVoiceAsLoudAsTheOthers() {
        float[] s = talk(0.06f, 0, 0, 0.5, 1, 0.9, 1, 1.2);
        short[] out = played(s, 1, 7680);
        assertEquals("1 s, a third of a second in place of 0.9, 1 s, and a third behind it", 1 + 0.32 + 1 + 0.32 + 0.05, out.length / (double) VoiceModel.RATE, 0.08);
        double sum = 0;
        int from = VoiceModel.RATE / 5, to = VoiceModel.RATE * 9 / 10;
        for (int i = from; i < to; i++) sum += (double) out[i] * out[i];
        assertEquals(VoiceSound.LOUD, Math.sqrt(sum / (to - from)) / 32768, 0.02);
        assertEquals("no click at the end", 0, out[out.length - 1], 40);
        assertArrayEquals("however it comes, it sounds the same", out, played(s, 1, 1920));
        assertEquals("nothing said, nothing heard", 0, played(new float[RATE], 1, 7680).length);
    }

    @Test public void fasterAndSlower() {
        float[] s = talk(0.1f, 0, 3);
        for (float speed : new float[]{0.7f, 0.85f, 1.2f, 1.5f}) assertEquals(3 / speed, played(s, speed, 7680).length / (double) VoiceModel.RATE, 0.1);
    }

    // ---- What is kept of a voice ----

    @Test public void theCopiesAreKeptAsTheyAre() throws Exception {
        File f = File.createTempFile("own", ".bin");
        f.deleteOnExit();
        List<CopyVoice.Take> takes = new ArrayList<>();
        for (int k = 1; k <= 3; k++) { float[] rows = new float[k * 20 * CopyWords.WIDE]; Arrays.fill(rows, k / 7f); takes.add(new CopyVoice.Take(rows, 0.05f * k, 0.6f - k * 0.1f)); }
        CopyVoice.write(f, takes);
        List<CopyVoice.Take> back = CopyVoice.read(f);
        assertEquals(3, back.size());
        for (int k = 0; k < 3; k++) { assertArrayEquals(takes.get(k).rows, back.get(k).rows, 0); assertEquals(takes.get(k).level, back.get(k).level, 0); assertEquals(takes.get(k).like, back.get(k).like, 0); }
        for (byte[] bad : new byte[][]{new byte[0], new byte[100], Arrays.copyOf(Files.readAllBytes(f.toPath()), 5000)}) {
            Files.write(f.toPath(), bad);
            try { CopyVoice.read(f); fail(); } catch (IOException e) { assertNotNull(e.toString()); }
        }
        assertEquals("the same words are said the same way", CopyVoice.chance("Okay Boss.").nextLong(), CopyVoice.chance("Okay Boss.").nextLong());
    }
}
