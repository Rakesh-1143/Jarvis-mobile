package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What starts and stops the live translator, and between which languages. */
public class InterpretWordsTest {
    /** The languages these words start it with, for an owner who speaks English and talked with someone in Hindi last; "" when they don't. */
    private static String start(String words) { return start(words, "en", "hi"); }

    private static String start(String words, String mine, String theirs) {
        String[] two = InterpretWords.start(words, mine, theirs);
        return two == null ? "" : two[0] + " " + two[1];
    }

    @Test public void saidInManyWays() {
        for (String w : new String[]{"start live translation", "Translate live.", "live translate", "live translator", "live translation mode", "be my interpreter", "Please be my translator", "start the translator",
                "turn on translator mode", "translator on", "translator mode", "interpreter mode on", "open live translator", "start translating", "keep translating what he says", "translate what they are saying",
                "translate everything he says", "translate this conversation", "translate our conversation with this man", "translate for me", "Jarvis, can you translate live", "translator chalu karo", "live translate karo",
                "translator on cheyyi", "live translation cheyyi", "translate karte raho", "translate everything", "translate in real time", "start real-time translation", "translate chesthu undu",
                "translator", "translator please", "translate this live", "translate me live", "translate everything live", "translate live start", "translate live karo", "translator kholo", "translated live", "translator live"})
            assertEquals(w, "en hi", start(w));
    }

    @Test public void theLanguagesThatAreSaid() {
        assertEquals("en te", start("translate live to Telugu"));
        assertEquals("en ta", start("help me talk to him in Tamil"));
        assertEquals("en kn", start("I want to talk to the driver in Kannada"));
        assertEquals("en bn", start("start the interpreter in Bengali"));
        assertEquals("en te", start("telugu lo live translate cheyyi"));
        assertEquals("en ml", start("be my Malayalam interpreter".replace("my Malayalam interpreter", "my interpreter in Malayalam")));
        assertEquals("one said language that is the owner's own", "en hi", start("translate what he is saying to English"));
        assertEquals("the owner's own stays theirs", "te hi", start("translate live between Hindi and Telugu", "te", "en"));
        assertEquals("te hi", start("translate live between Telugu and Hindi"));
        assertEquals("te hi", start("translate between Telugu and Hindi"));
        assertEquals("spoken in Hindi, wanted in Telugu", "te hi", start("translate Hindi to Telugu live"));
        assertEquals("spoken by the owner", "en te", start("live translate English to Telugu"));
        assertEquals("te en", start("live translation English to Telugu", "te", "hi"));
        assertEquals("en fr", start("translate this speech from French to English"));
        assertEquals("en zh-Hans", start("translate live into Mandarin"));
        assertEquals("without \"and\"", "te hi", start("translate live Telugu Hindi"));
        assertEquals("te hi", start("live translation Telugu and Hindi"));
        assertEquals("te hi", start("live translate hindi se telugu mein"));
        assertEquals("the same twice says nothing new", "en hi", start("translate live from Tamil to Tamil"));
    }

    /** What speech recognizers make of it, as told by people's phones: "live" sounds like "life" and "leave". */
    @Test public void misheard() {
        for (String w : new String[]{"translate life", "Translate life.", "translate leave", "translate alive", "translate lives", "life translator", "start life translation", "life translate", "open life translator"})
            assertEquals(w, "en hi", start(w));
        assertEquals("te hi", start("translate life between Telugu and Hindi"));
        assertEquals("en te", start("life translate English to Telugu"));
        for (String w : new String[]{"translate life to Hindi", "translate leave into Telugu", "translate life in Hindi", "leave the translator", "leave translation", "life is good", "what is life", "translate the life of pi"}) assertEquals(w, "", start(w));
    }

    /** "Stop translating" comes in the letters of the language that is being translated. */
    @Test public void writtenInOtherLetters() {
        for (String w : new String[]{"ट्रांसलेट लाइव", "लाइव ट्रांसलेट करो", "लाइव ट्रांसलेशन चालू करो", "ट्रांसलेटर चालू करो", "లైవ్ ట్రాన్స్‌లేట్", "లైవ్ ట్రాన్స్లేషన్ స్టార్ట్ చెయ్యి", "ట్రాన్స్‌లేటర్ ఆన్ చెయ్యి"})
            assertEquals(w, "en hi", start(TeluguScript.latin(HindiScript.latin(w))));
        for (String w : new String[]{"स्टॉप ट्रांसलेटिंग", "ट्रांसलेशन बंद करो", "ट्रांसलेटर बंद करो", "अनुवाद बंद करो", "స్టాప్ ట్రాన్స్‌లేటింగ్", "ట్రాన్స్‌లేషన్ ఆపు", "ట్రాన్స్‌లేటర్ ఆపు", "అనువాదం ఆపు"})
            assertTrue(w, InterpretWords.stop(TeluguScript.latin(HindiScript.latin(w))));
    }

    /** What the service is told to expect, and what it then says was spoken. */
    @Test public void theLanguagesOfTheTwo() {
        assertEquals(java.util.Arrays.asList("te-IN", "hi-IN", "en-IN"), InterpretWords.expected("te", "hi"));
        assertEquals("English only once", java.util.Arrays.asList("en-IN", "hi-IN"), InterpretWords.expected("en", "hi"));
        assertEquals(java.util.Arrays.asList("fr", "pt-BR", "en-IN"), InterpretWords.expected("fr", "pt-BR"));
        assertEquals("their letters are surer than what the service says", Boolean.FALSE, InterpretWords.spokenIn("आप कैसे हैं?", "en-IN", "en", "hi"));
        assertEquals("Hindi in English letters", Boolean.FALSE, InterpretWords.spokenIn("aap kaise hain", "hi-IN", "en", "hi"));
        assertEquals("the same letters in both", Boolean.FALSE, InterpretWords.spokenIn("Bonjour", "fr-FR", "en", "fr"));
        assertEquals(Boolean.TRUE, InterpretWords.spokenIn("Good morning", "en-US", "en", "pt-BR"));
        assertEquals(Boolean.FALSE, InterpretWords.spokenIn("Bom dia", "pt", "en", "pt-BR"));
        assertEquals("nothing else known", Boolean.TRUE, InterpretWords.spokenIn("Good morning", "", "en", "hi"));
        assertNull("a third language", InterpretWords.spokenIn("Bonjour", "fr", "hi", "te"));
        assertNull(InterpretWords.spokenIn("Bonjour", "", "en", "fr"));
    }

    @Test public void otherSentencesAreNotForIt() {
        for (String w : new String[]{"translate good morning to Hindi", "translate this to Telugu", "translate this page", "how do you say thank you in Tamil", "translate how are you into French", "open google translate",
                "what is the translation of water in Hindi", "message amma translate this", "speak in Telugu", "talk in Hindi", "start live mode", "live mode on", "translate", "", "who is the interpreter of the president",
                "play live in Mumbai", "remind me to translate the letter", "translate it", "live cricket score", "turn on the translator lamp please and the fan"})
            assertEquals(w, "", start(w));
        assertNull(InterpretWords.start(null, "en", "hi"));
    }

    @Test public void stopping() {
        for (String w : new String[]{"stop translating", "Stop translating.", "okay Jarvis stop translating", "stop the translator", "stop live translation", "turn off the interpreter", "translator off", "translation band karo", "translator band kar do",
                "thank you, that was all, stop translating now", "stop the translation please", "end translation", "translate cheyadam aapu", "translator off cheyyi", "no more translating", "close the live translator"})
            assertTrue(w, InterpretWords.stop(w));
        for (String w : new String[]{"stop", "he told me to stop translating the book", "translate live", "please stop the car", "don't stop", "", "I never stop"})
            assertFalse(w, InterpretWords.stop(w));
    }

    @Test public void lettersTellTheLanguage() {
        assertEquals(Boolean.TRUE, InterpretWords.writtenIn("మీరు ఎలా ఉన్నారు? OK", "te", "hi"));
        assertEquals(Boolean.FALSE, InterpretWords.writtenIn("आप कैसे हैं?", "te", "hi"));
        assertEquals("a Hindi sentence full of English words", Boolean.FALSE, InterpretWords.writtenIn("यह Android phone का charger है", "en", "hi"));
        assertEquals("a Telugu one", Boolean.TRUE, InterpretWords.writtenIn("ఈ meeting ఎప్పుడు start అవుతుంది", "te", "en"));
        assertEquals(Boolean.TRUE, InterpretWords.writtenIn("How much is this?", "en", "ja"));
        assertNull("the same letters", InterpretWords.writtenIn("Bonjour", "en", "fr"));
        assertNull("the same letters", InterpretWords.writtenIn("आप कैसे हैं?", "hi", "mr"));
        assertNull("neither", InterpretWords.writtenIn("How are you?", "te", "hi"));
        assertNull(InterpretWords.writtenIn("", "te", "hi"));
        assertNull(InterpretWords.writtenIn("500", "te", "hi"));
    }

    @Test public void everyLanguageHasAName() {
        for (String[] l : InterpretWords.LANGUAGES) {
            assertTrue(l[0], l.length >= 3 && !l[1].isEmpty() && !l[2].isEmpty());
            assertEquals(l[0], InterpretWords.code(l[1]));
            assertEquals(l[1], InterpretWords.name(l[0]));
            assertTrue(InterpretWords.knows(l[0]));
            assertEquals(l[0], "en " + ("en".equals(l[0]) ? "hi" : l[0]), start("translate live to " + l[1]));
        }
        assertFalse(InterpretWords.knows("xx"));
        assertNull(InterpretWords.code("klingon"));
    }
}
