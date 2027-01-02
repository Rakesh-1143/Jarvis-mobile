package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

/** "Change your voice", "use James", "talk in my voice", "har baar alag awaaz mein bolo", "naa gonthu tho matladu"... */
public class VoiceAskTest {
    private static void all(String want, String... said) {
        for (String t : said) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertEquals(t, VoiceCommand.Type.CHANGE_VOICE, c.type);
            assertEquals(t, want, c.target);
        }
    }

    @Test public void theNextVoice() {
        all(VoiceAsk.NEXT, "change your voice", "Please change your voice, Jarvis.", "can you change your voice", "use a different voice", "switch to another voice", "next voice", "try a new voice",
                "awaaz badlo", "apni awaaz badlo", "apni awaz change karo", "nee gonthu marchu", "nee voice marchu", "vere voice pettu", "आवाज़ बदलो", "अपनी आवाज़ बदल दो", "నీ గొంతు మార్చు", "వాయిస్ మార్చు");
    }

    @Test public void aVoiceByItsName() {
        all("james", "use James", "use James's voice", "use James voice please", "change your voice to James", "switch to James", "speak in James's voice", "james ki awaaz mein bolo", "james gonthu tho matladu", "use a deep voice");
        all("sarah", "change your voice to Sarah", "use Sara's voice", "talk in Sarah's voice from now on");
        all("lily", "use a cheerful voice", "use Lily");
        all("daniel", "use a soft voice", "speak in a warm voice");
        all("jessica", "talk like Jessica's voice", "use a news reader voice");
        for (VoiceList.Voice v : VoiceList.ALL) all(v.id, "use " + v.name, "use " + v.name + "'s voice", "change your voice to " + v.name);
    }

    @Test public void aWomanOrAMan() {
        all(VoiceAsk.WOMAN, "talk like a woman", "use a female voice", "switch to a woman's voice", "speak in a girl's voice", "ladki ki awaaz mein bolo", "लड़की की आवाज़ में बोलो", "ammayi gonthu tho matladu", "అమ్మాయి గొంతుతో మాట్లాడు");
        all(VoiceAsk.MAN, "talk like a man", "use a male voice", "speak in a man's voice", "aadmi ki awaaz mein bolo", "abbayi gonthu tho matladu");
    }

    @Test public void theOwnersVoice() {
        all(VoiceAsk.MINE, "speak in my voice", "talk in my voice from now on", "use my voice", "use my own voice", "talk like me", "answer in my voice", "change your voice to my voice",
                "meri awaaz mein baat karo", "मेरी आवाज़ में बोलो", "naa gonthu tho matladu", "naa voice lo matladu", "నా గొంతుతో మాట్లాడు");
    }

    @Test public void aCopyOfTheOwnersVoice() {
        all(VoiceAsk.COPY, "copy my voice", "clone my voice", "learn my voice", "copy my voice again", "make a copy of my voice", "make a new copy of my voice please", "meri awaaz copy karo", "meri awaaz seekho", "मेरी आवाज़ कॉपी करो",
                "naa gonthu copy chey", "naa gonthu nerchuko", "na voice copy cheyyi", "నా గొంతు కాపీ చెయ్యి", "నా గొంతు నేర్చుకో");
        for (String t : new String[]{"copy my number", "copy this message", "clone my phone", "learn my name", "copy the voice note"}) assertNotEquals(t, VoiceCommand.Type.CHANGE_VOICE, VoiceCommand.parse(t).type);
    }

    @Test public void thePhonesVoice() { all(VoiceAsk.NORMAL, "use your normal voice", "go back to your old voice", "use the phone's voice", "default voice", "normal awaaz mein bolo", "patha gonthu tho matladu"); }

    @Test public void aNewOneEveryTime() {
        all(VoiceAsk.EACH, "use a different voice every time", "use a new voice for every answer", "speak in different voices", "use different voices while talking", "keep changing your voice", "har baar alag awaaz mein bolo", "prati sari kotha gonthu tho matladu");
        all(VoiceAsk.SAME, "stop changing your voice", "don't change your voice", "use the same voice always", "keep this voice", "awaaz mat badlo", "gonthu marchaku");
    }

    @Test public void whichThereAre() {
        all(VoiceAsk.LIST, "which voices do you have", "what voices are there", "how many voices do you have", "list your voices", "which voice is this", "kaun si awaaz hai", "enni voices unnayi");
        all(VoiceAsk.OPEN, "open voice settings", "show me your voices", "open your voices", "choose a voice");
    }

    @Test public void otherSentencesKeepTheirMeaning() {
        for (String t : new String[]{"send a voice message to Ravi", "voice call Ravi", "awaaz badhao", "awaaz kam karo", "record my voice", "increase the voice", "turn on voice typing", "open voice recorder", "play the voice of India",
                "remember my voice", "what does my voice sound like", "change voice to text", "use headphones", "call James", "message Sarah I'm late", "open Alex's chat", "use my location", "talk to me", "speak faster", "speak louder",
                "who sang this voice", "is this Lily's number", "search for voice actors", "the voice", "james", "play Alex Warren"})
            assertNotEquals(t, VoiceCommand.Type.CHANGE_VOICE, VoiceCommand.parse(t).type);
        assertEquals(VoiceCommand.Type.VOLUME, VoiceCommand.parse("awaaz badhao").type);
        assertNull(VoiceAsk.parse(null));
        assertNull(VoiceAsk.parse(""));
    }

    @Test public void whatTheAiMeans() {
        assertEquals("next", VoiceAsk.target(""));
        assertEquals("next", VoiceAsk.target(null));
        assertEquals("default", VoiceAsk.target("Default"));
        assertEquals("mine", VoiceAsk.target("mine"));
        assertEquals("copy", VoiceAsk.target("copy"));
        assertEquals("each on", VoiceAsk.target("each on"));
        assertEquals("james", VoiceAsk.target("James"));
        assertEquals("woman", VoiceAsk.target("female"));
        assertEquals("next", VoiceAsk.target("something else"));
        assertEquals("james", BrainCommands.fromBrain("CHANGE_VOICE", "James", "").target);
        assertEquals("each off", BrainCommands.fromBrain("CHANGE_VOICE", "each off", "").target);
    }
}
