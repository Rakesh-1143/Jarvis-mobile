package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which sentences are about writing code, and that everything else stays with Jarvis's other commands. */
public class CodeAskTest {
    private static CodeAsk.What away(String s) { return CodeAsk.read(s, false, false, VoiceCommand.parse(s).type); }
    private static CodeAsk.What later(String s) { return CodeAsk.read(s, false, true, VoiceCommand.parse(s).type); }
    private static CodeAsk.What onScreen(String s) { return CodeAsk.read(s, true, true, VoiceCommand.parse(s).type); }

    @Test public void asksForNewCode() {
        for (String s : new String[]{"write a python program for prime numbers", "Write code for a calculator", "can you write a java program to reverse a string", "write code",
                "create a website for my shop", "make me a snake game", "build a simple login page", "generate a sql query to find duplicate rows", "please create an html page with a red button",
                "give me the code for bubble sort", "I want a python script that renames files", "write a function to check palindrome", "code me a tic tac toe",
                "calculator code raayi", "naaku python lo oka program raasi ivvu", "login page code raayandi", "snake game create cheyyi", "oka website tayaru cheyyi",
                "prime number ka code likho", "python mein calculator ka program likh do", "ek website bana do",
                "కాలిక్యులేటర్ కోడ్ రాయి", "నాకు ఒక వెబ్‌సైట్ తయారు చెయ్యి", "పైథాన్‌లో ప్రోగ్రామ్ రాసి ఇవ్వు", "कैलकुलेटर का कोड लिखो", "एक वेबसाइट बना दो"})
            assertEquals(s, CodeAsk.What.WRITE, away(s));
    }

    @Test public void leavesOtherCommandsAlone() {
        for (String s : new String[]{"write a message to ravi saying the code is ready", "note down the door code 1234", "what is the wifi code", "scan the qr code", "my pin code is 500081",
                "open youtube", "make a call to amma", "open whatsapp", "make the volume full", "play a game", "install a game", "create a reminder for the java class", "tell me about python snakes",
                "write hello in the search bar", "set an alarm for 6 am", "open the coding app", "close the app", "whatsapp app open cheyyi", "youtube app open karo", "add java to my shopping list",
                "make a note about the website", "send the code to ravi", "code is 4521", "make the game louder", "make game mode on", "create a folder for apps", "show me python for beginners",
                "ravi ko message likho", "undo", "copy", "save it", "make the button blue", "continue", "write down the wifi code", "generate a password", "search for java tutorials", "what is java",
                "డోర్ కోడ్ రాయి", "रवि को मैसेज लिखो"})
            assertEquals(s, CodeAsk.What.NONE, away(s));
    }

    @Test public void onTheCodeScreenPlainWordsChangeTheCode() {
        for (String s : new String[]{"make the button blue", "add a history below it", "change the background to black", "increase the font size", "add dark mode", "explain it", "convert it to java",
                "now write it in javascript", "how does this work", "add a login page", "create a start button for the game", "make it a two player game", "write a function for the score", "remove the title", "add a timer to the game",
                "make it count to ten", "idi em chestundi explain cheyyi", "button ni red cheyyi", "title marchu", "background kaala kar do", "what does this function do", "fix the error", "బటన్ నీలం రంగు చెయ్యి", "टाइटल बदलो"})
            assertEquals(s, CodeAsk.What.CHANGE, onScreen(s));
        assertEquals(CodeAsk.What.WRITE, onScreen("write a python program for prime numbers"));
    }

    @Test public void onTheCodeScreenThePhoneStillListens() {
        for (String s : new String[]{"open youtube", "call amma", "volume up", "increase the volume", "set an alarm for 6 am", "turn on the torch", "go back", "stop jarvis", "add milk to my shopping list",
                "what time is it", "okay", "hmm", "turn off wifi", "remind me at 8 pm to call ravi", "reduce the brightness"})
            assertEquals(s, CodeAsk.What.NONE, onScreen(s));
    }

    @Test public void shortCommandsForTheCode() {
        String[][] all = {{"copy", "COPY"}, {"copy it", "COPY"}, {"copy the code", "COPY"}, {"code copy karo", "COPY"}, {"share it", "SHARE"}, {"share the code with ravi", "SHARE"}, {"save", "SAVE"},
                {"save it to downloads", "SAVE"}, {"save the code", "SAVE"}, {"undo", "UNDO"}, {"undo that", "UNDO"}, {"undo the last change", "UNDO"}, {"go back to the old version", "UNDO"}, {"continue the code", "CONTINUE"},
                {"continue", "CONTINUE"}, {"finish the code", "CONTINUE"}, {"close the code", "CLOSE"}, {"close it", "CLOSE"}, {"show the code", "SHOW"}};
        for (String[] a : all) assertEquals(a[0], CodeAsk.What.valueOf(a[1]), onScreen(a[0]));
    }

    @Test public void awayFromTheScreenOnlySentencesThatNameTheCode() {
        assertEquals(CodeAsk.What.SHOW, later("open my code"));
        assertEquals(CodeAsk.What.SHOW, later("code chupinchu"));
        assertEquals(CodeAsk.What.CHANGE, later("change the code to use dark colours"));
        assertEquals(CodeAsk.What.CHANGE, later("update the program to handle negative numbers"));
        assertEquals(CodeAsk.What.CHANGE, later("how do i run the code"));
        assertEquals(CodeAsk.What.COPY, later("copy the code"));
        for (String s : new String[]{"make the button blue", "undo", "copy", "save it", "continue", "what is the door code", "add milk to my list"}) assertEquals(s, CodeAsk.What.NONE, later(s));
    }

    @Test public void theQuickLookNeverMissesARequest() {
        for (String s : new String[]{"make me a snake game", "open my code", "copy the code", "కోడ్ మార్చు", "undo the code"}) org.junit.Assert.assertTrue(s, CodeAsk.names(s));
        for (String s : new String[]{"open youtube", "undo", "call amma"}) org.junit.Assert.assertFalse(s, CodeAsk.names(s));
    }

    /** A message, a reminder or a note that speaks of code is not a request to write it. */
    @Test public void wordsForSomeoneElseAreNotCode() {
        for (String s : new String[]{"ravi ko bolo code likho", "tell ravi website bana do", "ravi ki cheppu code raayi ani", "kal 9 baje yaad dilana code likho", "note likho game app banao", "రవికి చెప్పు కోడ్ రాయి"})
            assertFalse(s, CodeAsk.writes(s));
        for (String s : new String[]{"notes app banao", "reminder app ka code likho", "login page ka code likho", "calculator code raayi", "కాలిక్యులేటర్ కోడ్ రాయి"}) assertTrue(s, CodeAsk.writes(s));
    }
}
