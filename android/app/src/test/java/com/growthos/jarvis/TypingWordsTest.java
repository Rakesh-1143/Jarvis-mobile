package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.growthos.jarvis.TypingWords.Say;
import org.junit.Test;

/** The words of live typing: what starts it, and which sentences are for the text instead of in it. */
public class TypingWordsTest {
    @Test public void starts() {
        for (String s : new String[]{"start typing", "Start typing.", "please start typing", "Jarvis start typing", "can you start typing", "begin typing", "start live typing", "start voice typing", "turn on voice typing",
                "open voice typing", "voice typing", "live typing on", "typing mode on", "start dictation", "take dictation", "take a dictation", "dictate", "I want to dictate", "start writing",
                "type what I say", "type whatever I say", "type everything I say", "type exactly what I say", "type as I speak", "type while I talk", "write what I say", "write down what I say", "keep typing what I say", "write what I tell you", "type what I'm saying here",
                "typing shuru karo", "voice typing chalu karo", "typing start karo", "jo main bolu wo type karo", "jo bhi main bolun woh likho", "main jo bolu wo type karo", "jo bolu type karo", "main bolta hoon tum likho", "bol ke type karo",
                "typing start cheyyi", "typing modalu pettu", "nenu cheppedi type cheyyi", "nenu cheppindi type chey", "nenu matladedi antha type cheyyi",
                "टाइपिंग शुरू करो", "जो मैं बोलूं वो टाइप करो", "స్టార్ట్ టైపింగ్", "టైపింగ్ స్టార్ట్ చెయ్యి", "నేను చెప్పేది టైప్ చెయ్యి"}) assertTrue(s, TypingWords.starts(s));
        for (String s : new String[]{null, "", "type hi", "type hello how are you", "type hi and send", "write a poem", "write a message to ravi", "start the timer", "start live mode", "stop typing", "typing", "type", "open typing master",
                "she is typing", "start writing a python program", "type what I say is a nice song", "what is voice typing", "note down what I say", "turn off typing", "typing sounds off"}) assertFalse(String.valueOf(s), TypingWords.starts(s));
    }

    @Test public void stops() {
        for (String s : new String[]{"stop typing", "Stop typing.", "stop dictation", "stop voice typing", "end dictation", "turn off live typing", "typing band karo", "typing aapu", "typing off", "I'm done typing", "stop typing please", "टाइपिंग बंद करो", "టైపింగ్ ఆపు"}) {
            assertTrue(s, TypingWords.stops(s));
            assertEquals(s, Say.STOP, TypingWords.read(s).what);
        }
        for (String s : new String[]{null, "", "stop", "stop the music", "stop typing so loudly", "start typing"}) assertFalse(String.valueOf(s), TypingWords.stops(s));
        assertEquals(Say.STOP, TypingWords.read("Stop.").what); // while typing, a bare "stop" is for it
    }

    private static void read(Say what, String... all) { for (String s : all) assertEquals(s, what, TypingWords.read(s).what); }

    @Test public void whatIsForTheText() {
        read(Say.NEW_LINE, "new line", "New line.", "next line", "go to the next line", "press enter", "okay new line", "Hey Jarvis, new line", "nayi line", "kotta line", "नई लाइन", "కొత్త లైన్");
        read(Say.NEW_PARAGRAPH, "new paragraph", "Next paragraph.", "start a new paragraph");
        read(Say.UNDO, "undo", "Undo that.", "bring it back", "wapas lao");
        read(Say.START, "Start typing.", "type what I say");
        read(Say.DELETE_LAST, "delete that", "Delete that.", "scratch that", "remove the last line", "delete the last sentence", "wo hata do", "hata do", "delete karo", "adi teesey", "teeseyi", "adi delete cheyyi", "वो हटा दो", "అది తీసెయ్");
        read(Say.DELETE_WORD, "delete the last word", "delete last word", "backspace", "last word hatao");
        read(Say.CLEAR, "clear everything", "delete everything", "clear", "delete all", "clear the text", "sab hata do", "sab delete karo", "motham teesey", "सब हटा दो", "మొత్తం తీసెయ్");
        read(Say.SEND, "send", "send it", "Send it.", "okay send it", "send the message", "send it now", "send it please", "bhej do", "isko bhejo", "send karo", "pampu", "pampinchu", "भेज दो", "సెండ్ చెయ్యి");
        read(Say.JARVIS, "Hey Jarvis", "Hey Jarvis, open YouTube", "stop jarvis", "okay jarvis what time is it", "see you tomorrow stop jarvis");
    }

    @Test public void theSameWordsInsideAMessage() {
        read(Say.TEXT, "", "Hello, how are you?", "please delete that photo", "send it to me tomorrow", "I'll send it", "the new line is ready", "stop the car at the corner", "tell her to stop typing", "you should stop typing", "clear skies today",
                "enter the building from the left", "undo the lock when you come", "remove the lid", "I love Jarvis", "next line manager is Ravi", "Hey, are you there?", "typing", "delete");
        assertEquals("Hello, how are you?", TypingWords.read(" Hello, how are you? ").text);
        assertEquals(Say.TEXT, TypingWords.read(null).what);
    }

    /** The last words and "stop typing" in one breath. */
    @Test public void stopAtTheEnd() {
        String[][] all = {{"See you tomorrow. Stop typing.", "See you tomorrow"}, {"See you tomorrow, stop typing", "See you tomorrow"}, {"I will come at 5 and stop typing", "I will come at 5"}, {"okay stop typing", ""},
                {"Bye. Okay, stop typing.", "Bye"}, {"నేను వస్తాను stop typing", "నేను వస్తాను"}};
        for (String[] a : all) {
            TypingWords.Said s = TypingWords.read(a[0]);
            assertEquals(a[0], Say.STOP, s.what);
            assertEquals(a[0], a[1], s.text);
        }
    }

    @Test public void written() {
        String[][] all = {
                {"Hello, how are you?", "Hello, how are you?"},
                {"um I will come tomorrow", "I will come tomorrow"},
                {"at 5 no 6", "at 6"},
                {"hello comma how are you question mark", "hello, how are you?"},
                {"Hello, comma, how are you? Question mark.", "Hello, how are you?"},
                {"I'll come tomorrow full stop see you there", "I'll come tomorrow. See you there"},
                {"i'll come tomorrow full stop see you there", "i'll come tomorrow. see you there"},
                {"Milk new line eggs new line bread", "Milk\nEggs\nBread"},
                {"Dear sir, new paragraph I am writing to you", "Dear sir\n\nI am writing to you"},
                {"We have a new line of products", "We have a new line of products"},
                {"There is a comma key", "There is a comma key"},
                {"Well done exclamation mark", "Well done!"},
                {"మీరు ఎలా ఉన్నారు?", "మీరు ఎలా ఉన్నారు?"},
                {"", ""}, {"um", ""}};
        for (String[] a : all) assertEquals(a[0], a[1], TypingWords.written(a[0]));
        assertEquals("", TypingWords.written(null));
    }
}
