package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Review of batch H: payments said other ways are refused, messages about money stay messages, codes never read. */
public class ReviewBatchHTest {
    private static final int[] WIN = {0, 0, 1080, 2400};

    private static VoiceCommand v(String s) { return VoiceCommand.parse(s); }

    @Test public void aPaymentSaidInWordsOrWithPayIsRefusedNeverTexted() {
        for (String s : new String[] {"send 2 thousand rupees to rahul", "send two thousand rupees to rahul", "send five hundred rupees to rahul",
                "send 1 lakh to rahul", "send 5k to rahul", "send fifty rupees to mom", "pay 500 to rahul", "pay 500 rupees to rahul",
                "pay rahul 500", "pay rahul 1,500 rupees", "transfer rahul 500", "gpay 500 to rahul", "google pay 500 to rahul", "phonepe rahul 500"}) {
            VoiceCommand c = v(s);
            assertEquals(s, VoiceCommand.Type.MONEY, c.type);
            assertTrue(s, c.target.startsWith("rahul") || c.target.equals("mom"));
        }
    }

    @Test public void aPaymentWithANoteHoldingANumberIsStillAPayment() {
        // These used to become a message to a person called "rahul saying thanks for 2 tickets" with the words "500 rupees".
        for (String s : new String[] {"send 500 rupees to rahul saying thanks for 2 tickets", "send 2,000 to papa that is for the 3 tickets", "send 500 to rahul saying 500 for dinner"})
            assertEquals(s, VoiceCommand.Type.MONEY, v(s).type);
    }

    @Test public void theRefusalNamesOnlyThePerson() {
        VoiceCommand c = v("send 1,500 rupees to rahul on gpay");
        assertEquals("rahul", c.target);
        assertEquals("Boss, I never send money. Open Google Pay, PhonePe or Paytm and pay rahul yourself.", Everyday.moneyWords(c.target, c.message));
        assertEquals("papa", v("send 1,500 rupees to papa saying happy birthday").target);
        assertEquals("a bill is refused", VoiceCommand.Type.MONEY, v("pay the electricity bill").type);
        assertNotEquals(VoiceCommand.Type.MONEY, v("upi pin 1234").type);
    }

    @Test public void aMessageAboutMoneyStaysAMessageWithItsWords() {
        VoiceCommand c = v("send a message to papa saying i sent 1,500 rupees");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("i sent 1,500 rupees", c.message);
        c = v("send rahul a message that i sent 1,500 rupees");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("i sent 1,500 rupees", c.message);
        c = v("send a thousand thanks to rahul");
        assertNotEquals(VoiceCommand.Type.MONEY, c.type);
        assertEquals("a thousand thanks", c.message);
        assertNotEquals(VoiceCommand.Type.MONEY, v("send 2 photos to rahul").type);
        assertNotEquals(VoiceCommand.Type.MONEY, v("send a hundred hearts to rahul").type);
    }

    @Test public void aMessageWhoseWordsAskForMoneyIsAMessageNotAQuestionForTheAi() {
        String[][] cases = {{"text rahul send me 500 rupees", "rahul", "send me 500 rupees"}, {"message rahul pay 500 to papa", "rahul", "pay 500 to papa"},
                {"text papa paid 1,500", "papa", "paid 1,500"}, {"whatsapp papa send 1,500 rupees to rahul", "papa", "send 1,500 rupees to rahul"},
                {"text priya pay me back", "priya", "pay me back"}};
        for (String[] k : cases) {
            VoiceCommand c = v(k[0]);
            assertEquals(k[0], VoiceCommand.Type.SEND_MESSAGE, c.type);
            assertEquals(k[0], k[1], c.target);
            assertEquals(k[0], k[2], c.message);
        }
        assertNotEquals(VoiceCommand.Type.SEND_MESSAGE, v("message google pay 500").type);
        assertNotEquals(VoiceCommand.Type.SEND_MESSAGE, v("tell me pay something").type);
    }

    @Test public void anExpenseSaidWithACommaIsKept() {
        VoiceCommand c = v("i spent 1,500 on lunch");
        assertEquals(VoiceCommand.Type.EXPENSE_ADD, c.type);
        assertEquals("1500", c.target);
        assertEquals("lunch", c.message);
        assertEquals("2000", v("paid 2,000 for groceries").target);
        assertEquals("3499", v("i bought shoes for 3,499").target);
        assertEquals("500", v("i spent 500 on lunch").target);
    }

    private static ScreenReading.Piece p(String text, int l, int t, int r, int b) { return new ScreenReading.Piece(text, new int[] {l, t, r, b}, -1, false, false); }

    private static ScreenReading.Piece web(String text, int l, int t, int r, int b) { return new ScreenReading.Piece(text, new int[] {l, t, r, b}, -1, true, true); }

    @Test public void aCodeShownApartFromItsWordsIsNeverSaid() {
        List<ScreenReading.Piece> ps = Arrays.asList(p("Your verification code", 40, 300, 700, 360), p("482913", 40, 380, 400, 460), p("Expires in 10 minutes", 40, 480, 700, 530));
        String said = ScreenReading.speak(ScreenReading.sentences(ps, WIN), ScreenReading.MAX_CHARS);
        assertFalse(said, said.contains("482913"));
        assertTrue(said, said.contains("[code]"));
        List<ScreenReading.Piece> after = Arrays.asList(p("4829 13", 40, 300, 400, 360), p("is your one-time password", 40, 380, 700, 430));
        assertFalse(ScreenReading.sentences(after, WIN).toString().contains("4829"));
        List<ScreenReading.Piece> inWeb = Arrays.asList(web("Your OTP is", 40, 600, 300, 650), web("482913", 310, 600, 480, 650));
        assertEquals(Arrays.asList("Your OTP is [code]"), ScreenReading.sentences(inWeb, WIN));
        // A plain number on its own is still read.
        assertEquals(Arrays.asList("Steps today", "4829"), ScreenReading.sentences(Arrays.asList(p("Steps today", 40, 300, 400, 360), p("4829", 40, 380, 400, 460)), WIN));
    }

    @Test public void oneCellOfARowOfCodeBoxesIsNeverRead() {
        assertTrue(ScreenReading.codeCell("4", 1));
        assertTrue(ScreenReading.codeCell("48", 2));
        assertFalse(ScreenReading.codeCell("", 1));
        assertFalse(ScreenReading.codeCell("Rahul", -1));
        assertFalse(ScreenReading.codeCell("hello", 100));
    }

    @Test public void theLastListRowNearTheBottomIsReadNotTakenForATabBar() {
        List<ScreenReading.Piece> ps = new ArrayList<>();
        ps.add(p("Recents", 40, 150, 400, 220));
        // One list row low on the screen: a name, a label and a time, all one tappable row.
        ps.add(new ScreenReading.Piece("Amma", new int[] {200, 2150, 400, 2200}, 4, true, false));
        ps.add(new ScreenReading.Piece("Mobile", new int[] {450, 2150, 650, 2200}, 4, true, false));
        ps.add(new ScreenReading.Piece("10:42 AM", new int[] {850, 2150, 1040, 2200}, 4, true, false));
        assertEquals(Arrays.asList("Recents", "Amma, Mobile, 10:42 AM"), ScreenReading.sentences(ps, WIN));
        // Separate tabs (each its own item) are still a bar.
        List<ScreenReading.Piece> bar = new ArrayList<>();
        bar.add(p("Hello", 40, 400, 400, 460));
        for (int i = 0; i < 4; i++) bar.add(new ScreenReading.Piece("Tab" + i, new int[] {40 + i * 260, 2250, 200 + i * 260, 2300}, 10 + i, true, false));
        assertEquals(Arrays.asList("Hello"), ScreenReading.sentences(bar, WIN));
    }
}
