package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/** Dictated messages lose "um" and accidental repeats, and nothing else ({@link MessageTidy}). */
public class MessageTidyTest {
    private static void tidy(String said, String sent) {
        assertEquals(said, sent, MessageTidy.clean(said));
        assertEquals("twice: " + said, sent, MessageTidy.clean(sent));
    }

    private static void same(String... said) { for (String s : said) assertEquals(s, MessageTidy.clean(s)); }

    @Test public void hesitationsGo() {
        tidy("um i will be late", "i will be late");
        tidy("Um, I will be, uh, 10 minutes late", "I will be 10 minutes late");
        tidy("Umm... okay", "Okay");
        tidy("main uh ghar pahunch gaya", "main ghar pahunch gaya");
        tidy("nenu umm repu vastanu", "nenu repu vastanu");
        tidy("मैं उम्म कल आऊंगा", "मैं कल आऊंगा");
        tidy("నేను ఉమ్ రేపు వస్తాను", "నేను రేపు వస్తాను");
    }

    @Test public void hesitationsThatMeanSomethingStay() {
        same("hmm", "uh huh", "uh oh i forgot", "tell uma i'm late", "hum log aa rahe hain", "हम आ रहे हैं", "अम्मा को बोलो", "అమ్మ వచ్చింది", "उम्र क्या है", "send 500 um 600");
    }

    @Test public void englishRepeatsGo() {
        tidy("i i will come", "i will come");
        tidy("I, I will come", "I will come");
        tidy("i will i will come tomorrow", "i will come tomorrow");
        tidy("i i will i will come", "i will come");
        tidy("can you can you call me", "can you call me");
        tidy("meet me at the at the station", "meet me at the station");
        tidy("he he is coming", "he is coming");
        tidy("i will will come", "i will come");
    }

    @Test public void hindiAndTeluguRepeatsGo() {
        tidy("main main aa raha hoon", "main aa raha hoon");
        tidy("mujhe mujhe 500 rupaye chahiye", "mujhe 500 rupaye chahiye");
        tidy("main kal main kal aaunga", "main kal aaunga");
        tidy("मैं मैं लेट हो जाऊंगा", "मैं लेट हो जाऊंगा");
        tidy("कल मुझे मुझे पैसे चाहिए", "कल मुझे पैसे चाहिए");
        tidy("nenu nenu repu vastanu", "nenu repu vastanu");
        tidy("nenu repu nenu repu vastanu", "nenu repu vastanu");
        tidy("నేను నేను రేపు వస్తాను", "నేను రేపు వస్తాను");
        tidy("నాకు నాకు 500 కావాలి", "నాకు 500 కావాలి");
        tidy("um nenu nenu office ki late avutha", "nenu office ki late avutha");
        tidy("i will i will reach by 6 aur aur dinner karke aaunga", "i will reach by 6 aur dinner karke aaunga");
    }

    @Test public void repeatsOnPurposeStay() {
        same("very very good", "bye bye", "no no", "ha ha", "he he funny", "feeling so so", "so so happy", "thank you thank you so much", "i love you i love you so much",
                "i know that that is true", "what it is is a problem", "log in in the morning", "come on on monday",
                "dheere dheere aao", "jaldi jaldi karo", "kabhi kabhi", "kya kya laana hai", "yeh yeh laana", "apna apna khana lao", "do do roti", "tu tu main main mat karo", "main main hoon",
                "धीरे धीरे आओ", "अलग अलग", "chinna chinna pillalu", "roju roju", "konchem konchem", "meeru meeru matladukondi", "చిన్న చిన్న", "రోజు రోజు");
    }

    @Test public void namesAndNumbersStay() {
        same("ravi ravi come here", "Will will come", "call me at 9876543210", "code is 5 5 0 0", "i paid one i paid one more", "i paid 500 i paid 500 more",
                "98765 43210 no 98765 43211", "street 5 no 12", "i paid 100 wait 5 minutes", "i have 5 actually 2 are broken", "i'll come by 5 sorry 10 minutes late", "total 1,50,000", "at 6:30 pm", "pay 99.50");
    }

    @Test public void wholeNumbersAreCorrected() {
        tidy("send 1,500 no 1,600", "send 1,600");
        tidy("pay 99.50 sorry 100", "pay 100");
        tidy("come at 6:30 no 7:30 pm", "come at 7:30 pm");
        tidy("come at 5, no, 6", "come at 6");
        tidy("Meet on Monday, sorry, Tuesday", "Meet on Tuesday");
    }

    @Test public void aMessageAboutDeletingOrCancellingStaysWhole() {
        same("please cancel that order", "can you delete that photo", "let's start over from monday", "did you cancel that booking", "you should delete that i think");
        tidy("i'm late cancel that i'm on my way", "i'm on my way");
        tidy("i'm late scratch that see you at 6", "see you at 6");
    }

    @Test public void oneBreathCommandsSendTheTidyMessage() {
        VoiceCommand c = VoiceCommand.parse("send a message to ravi saying um i will i will come at 6");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("ravi", c.target);
        assertEquals("i will come at 6", c.message);
        // In their own script, also when the repeat is in the middle.
        assertEquals("कल मुझे पैसे चाहिए", VoiceCommand.parse("पापा को बोलो कल मुझे मुझे पैसे चाहिए").message);
        assertEquals("मैं कल लेट हूँ", VoiceCommand.parse("पापा को बोलो मैं उम्म कल लेट हूँ").message);
    }

    /** The answer to "What should I say to Ravi?" is tidied in every place that asks. */
    @Test public void askedMessagesAreTidied() throws Exception {
        for (String f : new String[]{"PeopleActions", "ChatSend", "PhoneJobActions", "ScheduledMessageCommands"}) {
            Path p = Paths.get("src/main/java/com/growthos/jarvis/" + f + ".java");
            if (!Files.exists(p)) p = Paths.get("android/app").resolve(p);
            assertTrue(f, new String(Files.readAllBytes(p), StandardCharsets.UTF_8).contains("MessageTidy.clean("));
        }
    }

    @Test(timeout = 3000) public void aLongMessageIsQuick() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 400; i++) b.append("i will tell the driver to come ").append(i).append(" and then ");
        String s = b.toString().trim();
        for (int i = 0; i < 20; i++) assertEquals(s, MessageTidy.clean(s));
    }
}
