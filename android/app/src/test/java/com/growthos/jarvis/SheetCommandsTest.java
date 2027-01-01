package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/** The likeliest sentences about the sheet through the real entry, {@link VoiceCommand#parse}: no other rule may take them first. */
public class SheetCommandsTest {
    private static String said(String s) { VoiceCommand c = VoiceCommand.parse(s); return c.type + " " + c.target + " " + c.message; }

    @Test public void reachTheSheet() {
        String[] said = {
                "open my sheet", "open||",
                "open the google sheet", "open||",
                "open my sales sheet", "open|sales|",
                "sheet kholo", "open||",
                "sheet open cheyyi", "open||",
                "fill the sheet", "fill||",
                "fill my sales sheet", "fill|sales|",
                "update the google sheet", "fill||",
                "sheet bharo", "fill||",
                "sheet nimpu", "fill||",
                "sheet fill cheyyi", "fill||",
                "google sheet update karo", "fill||",
                "fill the sheet with sales 5000 and expenses 1200", "fill||sales 5000 and expenses 1200",
                "add sales 5000 to my sheet", "fill||sales 5000",
                "write 5000 in sales in the sheet", "fill||5000 in sales",
                "put present for today in the attendance sheet", "fill|attendance|present",
                "sheet lo sales 5000 rayi", "fill||sales 5000",
                "sheet mein sales 5000 likho", "fill||sales 5000",
                "change sales to 6000 in the sheet", "set||sales to 6000",
                "update sales to 6000 in my sheet", "set||sales to 6000",
                "add a new row to the sheet", "new||",
                "we need to update google sheet every day now", "remind||",
                "what's in my sheet today", "read||today",
                "read the last row", "read||last",
                "what are the columns in my sheet", "read||columns",
                "undo the sheet", "undo||",
                "remove what you wrote in the sheet", "undo||",
                "which sheets do you have", "list||",
                "use the sales sheet", "use|sales|",
                "forget the sales sheet", "forget|sales|",
                "delete the sheet", "nodelete||",
                "add this sheet", "give||",
                "this is my sheet", "give||",
                "use the january tab in the sheet", "tab||january",
                "connect google sheets", "setup||",
                "set up my sheet", "setup||",
                "remind me to fill the sheet every day at 9 pm", "remind||21:00;daily",
                "remind me at 9 pm to fill my sales sheet", "remind|sales|21:00;daily",
                "remind me to fill the sheet", "remind||",
                "daily 9 pm ki sheet fill cheyyamani gurtu cheyyi", "remind||21:00;daily",
                "roz raat 9 baje sheet bharne ki yaad dilana", "remind||21:00;daily",
                "remind me on weekdays at 8 pm to fill the sheet", "remind||20:00;weekdays",
                "stop the sheet reminder", "remindoff||",
                "don't remind me to fill the sheet", "remindoff||",
                "when is my sheet reminder", "remindwhen||",
                "hey jarvis please open my sheet", "open||"};
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < said.length; i += 2) if (!said(said[i]).equals("INFO moto14:sheet " + said[i + 1])) wrong.append("\n").append(said[i]).append(" -> ").append(said(said[i]));
        assertEquals("", wrong.toString());
    }

    /** Two columns said in one sentence are one job; a real second job still runs by itself. */
    @Test public void twoColumnsAreOneJob() {
        for (String t : new String[]{"sheet mein sales 5000 aur expenses 200 likho", "sheet lo sales 5000 mariyu expenses 200 rayi", "sheet lo sales 5000, expenses 200 mariyu notes good day rayi",
                "open the sheet and write sales 5000", "sheet kholo aur sales 5000 likho", "sheet open chesi sales 5000 rayi", "fill the sheet sales 5000 and expenses 200",
                "షీట్ లో సేల్స్ 5000 మరియు ఖర్చు 200 రాయి", "शीट में सेल्स 5000 और खर्च 200 लिखो"})
            assertEquals(t, "[]", MultiTask.parts(t).toString());
        assertEquals("fill||sales 5000", VoiceCommand.parse("sheet kholo aur sales 5000 likho").message);
        assertEquals("[sheet mein sales 5000 aur expenses 200 likho, amma ko call karo]", MultiTask.parts("sheet mein sales 5000 aur expenses 200 likho aur amma ko call karo").toString());
        assertEquals("[fill the sheet, open youtube]", MultiTask.parts("fill the sheet and open youtube").toString());
        assertEquals("[open the sheet, turn on the torch]", MultiTask.parts("open the sheet and turn on the torch").toString());
        assertEquals("[fill the sheet sales 5000, call amma]", MultiTask.parts("fill the sheet sales 5000 and call amma").toString());
    }

    @Test public void inHindiAndTeluguLetters() {
        assertEquals("INFO moto14:sheet open||", said("\u0936\u0940\u091f \u0916\u094b\u0932\u094b")); // sheet kholo
        assertEquals("INFO moto14:sheet fill||", said("\u0936\u0940\u091f \u092d\u0930\u094b")); // sheet bharo
        assertEquals("INFO moto14:sheet remind||21:00;daily", said("\u0930\u094b\u091c \u0930\u093e\u0924 9 \u092c\u091c\u0947 \u0936\u0940\u091f \u092d\u0930\u0928\u0947 \u0915\u0940 \u092f\u093e\u0926 \u0926\u093f\u0932\u093e\u0928\u093e")); // roz raat 9 baje sheet bharne ki yaad dilana
        assertEquals("INFO moto14:sheet fill||", said("\u0c37\u0c40\u0c1f\u0c4d \u0c28\u0c3f\u0c02\u0c2a\u0c41")); // sheet nimpu
        assertEquals("INFO moto14:sheet fill||sels 5000", said("\u0c37\u0c40\u0c1f\u0c4d \u0c32\u0c4b \u0c38\u0c47\u0c32\u0c4d\u0c38\u0c4d 5000 \u0c30\u0c3e\u0c2f\u0c3f")); // sheet lo sales 5000 rayi
    }

    @Test public void othersStayWhereTheyWere() {
        String[] others = {"open google sheets", "send the sheet to ravi", "remind me tomorrow at 9 to fill the sheet", "remind me to send the sheet to ravi at 5", "add bed sheet to my shopping list", "order a bedsheet", "what is a balance sheet", "search google sheets tutorial", "message ravi saying fill the sheet", "ravi ko bolo sheet bharo", "update google sheets", "how do i use google sheets", "play sheet music"};
        for (String s : others) assertNotEquals(s, "moto14:sheet", VoiceCommand.parse(s).target);
    }
}
