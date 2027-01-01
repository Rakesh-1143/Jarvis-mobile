package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** What goes in which column of the sheet, and when Jarvis must rather ask than guess (see {@link SheetAnswer}). */
public class SheetAnswerTest {
    private static SheetAnswer.Column text(String name) { return new SheetAnswer.Column(name, "text", null); }
    private static final SheetAnswer.Column DATE = new SheetAnswer.Column("Date", "date", null), GYM_DONE = new SheetAnswer.Column("Gym", "check", null),
            STATUS = new SheetAnswer.Column("Status", "text", Arrays.asList("Present", "Absent", "Half day"));
    private static final List<SheetAnswer.Column> DAY = Arrays.asList(DATE, text("Sales"), text("Expenses"), text("Notes"), new SheetAnswer.Column("Total", "formula", null)),
            GYM = Arrays.asList(DATE, GYM_DONE, STATUS, text("Shop expenses"), text("Petrol (Rs)"), text("Remarks"), text("In time"), text("Out time"), text("Cash sales"), text("Online sales"), text("Phone number")),
            SHOP = Arrays.asList(text("Item"), text("Qty"), text("Rate"), text("Sales"), text("Sales 2"), text("Shift 2"), text("In"), text("Out")),
            WHO = Arrays.asList(text("Name"), text("Amount")), STEPS = Arrays.asList(DATE, text("Steps"));

    /** Pairs of what was heard (a " / " between the recognizer's guesses) and the columns it fills. */
    private static void fills(List<SheetAnswer.Column> columns, String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], SheetAnswer.match(Arrays.asList(pairs[i].split(" / ")), columns).toString());
    }

    private static void value(SheetAnswer.Column c, String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) {
            Object v = SheetAnswer.value(pairs[i], c);
            assertEquals(pairs[i], pairs[i + 1], v == null ? "null" : v.getClass().getSimpleName() + " " + v);
        }
    }

    /** An empty map means Jarvis asks column by column. */
    @Test public void aDayOfSales() {
        fills(DAY,
                "sales 5000 expenses 1200 notes good day", "{Sales=5000, Expenses=1200, Notes=Good day}",
                "5000 in sales and 1200 in expenses", "{Sales=5000, Expenses=1200}",
                "sales is 5000", "{Sales=5000}",
                "sales lo 5000", "{Sales=5000}",
                "sales mein 5000", "{Sales=5000}",
                "expenses zero", "{Expenses=0}",
                "sales 5000", "{Sales=5000}",
                "sales five thousand expenses twelve hundred", "{Sales=5000, Expenses=1200}",
                "sales 5,000 and expenses 1,200", "{Sales=5000, Expenses=1200}",
                "5000 sales 1200 expenses", "{Sales=5000, Expenses=1200}",
                "5000 sales and 1200 expenses and good day in notes", "{Sales=5000, Expenses=1200, Notes=Good day}",
                "5000 sales 1200", "{}",
                "sales 5000 1200", "{}",
                "sales 5000 200", "{}",
                "sales 5000 and 1200 in expenses", "{Sales=5000, Expenses=1200}",
                "sales to 6000", "{Sales=6000}",
                "sales to thousand", "{}",
                "sales paanch hazaar kharcha", "{}",
                "sales paanch hazaar expenses barah sau", "{Sales=5000, Expenses=1200}",
                "sales aidu velu expenses rendu vandalu", "{Sales=5000, Expenses=200}",
                "sails 5000", "{Sales=5000}",
                "sells 5000 expances 1200", "{Sales=5000, Expenses=1200}",
                "notes good sales today", "{}",
                "notes good day sales 5000", "{Notes=Good day, Sales=5000}",
                "sales 5000 notes sales were low", "{Sales=5000, Notes=Sales were low}",
                "sales 5000 profit 300", "{}",
                "sales 5000 expenses 1200 total 6200", "{Sales=5000, Expenses=1200}",
                "write sales 5000", "{Sales=5000}",
                "today's sales 5000 rupees", "{Sales=5000}",
                "sales rs 5000", "{Sales=5000}",
                "sales rs. 5000 expenses \u20b91200", "{Sales=5000, Expenses=1200}",
                "sales 5k", "{Sales=5000}",
                "sales 1.5 lakh", "{Sales=150000}",
                "sales two lakh fifty thousand", "{Sales=250000}",
                "5000", "{}",
                "5000 1200 300", "{Sales=5000, Expenses=1200, Notes=300}",
                "5000 and 1200 and good day", "{Sales=5000, Expenses=1200, Notes=Good day}",
                "5000, 1200, good day", "{Sales=5000, Expenses=1200, Notes=Good day}",
                "milk and bread", "{}",
                "good day", "{}",
                "sales 5000 no 6000", "{Sales=6000}",
                "sales", "{}",
                "sales 5000 expenses", "{}",
                "notes met 3 people", "{Notes=Met 3 people}",
                "sales 5000 cash", "{}",
                "note holiday", "{Notes=Holiday}",
                "sales 5 thousand expenses 2 thousand notes busy day and hot", "{Sales=5000, Expenses=2000, Notes=Busy day and hot}",
                "5000 in sales column", "{Sales=5000}",
                "sales 5000 hai expenses 1200 hai", "{Sales=5000, Expenses=1200}",
                "sales ki 5000 expenses ki 1200", "{Sales=5000, Expenses=1200}",
                "sales 5000 ayindi", "{Sales=5000}",
                "Notes Ravi came today", "{Notes=Ravi came today}",
                "expenses 1200 sales 5000", "{Expenses=1200, Sales=5000}",
                "notes shop closed and 500 in expenses", "{Notes=Shop closed, Expenses=500}",
                "five hundred and fifty", "{}",
                "sales five hundred and fifty expenses 20", "{Sales=550, Expenses=20}",
                "sales 50 000", "{Sales=50000}",
                "date 5 january sales 5000", "{Sales=5000}",
                "sale 4000 expense 300", "{Sales=4000, Expenses=300}",
                "put 5000 under sales", "{Sales=5000}",
                "sales equals 5000", "{Sales=5000}",
                "sales 0", "{Sales=0}",
                "sales 5000 and notes good", "{Sales=5000, Notes=Good}",
                "sales 5000 note good day", "{Sales=5000, Notes=Good day}",
                "sales 99.50", "{Sales=99.5}",
                "sales -", "{}",
                "sales minus 500", "{Sales=-500}",
                "sales 5000 then expenses 1200", "{Sales=5000, Expenses=1200}",
                "nothing", "{}",
                "sales nothing", "{}",
                "sels paanch hajar expenses barah sau", "{Sales=5000, Expenses=1200}",
                "\u0938\u0947\u0932\u094d\u0938 \u092a\u093e\u0902\u091a \u0939\u091c\u093e\u0930", "{Sales=5000}",
                "\u0c38\u0c47\u0c32\u0c4d\u0c38\u0c4d \u0c10\u0c26\u0c41 \u0c35\u0c47\u0c32\u0c41", "{Sales=5000}",
                "cells phone / sales 5000", "{Sales=5000}",
                "sales 5000 experience 1200 / sales 5000 expenses 1200", "{Sales=5000, Expenses=1200}",
                "sales 5000 1200 / sales 5000 expenses 1300", "{}",
                "5000 / sales 5000", "{Sales=5000}");
    }

    /** "expenses" is "Shop expenses" when no other column has the word; "sales" could be two. */
    @Test public void tickBoxesListsAndLongNames() {
        fills(GYM,
                "gym done status present", "{Gym=true, Status=Present}",
                "gym yes", "{Gym=true}",
                "gym no status absent petrol 300", "{Gym=false, Status=Absent, Petrol (Rs)=300}",
                "status half day", "{Status=Half day}",
                "present status", "{Status=Present}",
                "shop expenses 1200", "{Shop expenses=1200}",
                "expenses 1200", "{Shop expenses=1200}",
                "sales 5000", "{}",
                "cash sales 5000 online sales 2000", "{Cash sales=5000, Online sales=2000}",
                "petrol 300 remarks late", "{Petrol (Rs)=300, Remarks=Late}",
                "remarks late status present", "{Remarks=Late, Status=Present}",
                "in time 9 am out time 6 pm", "{In time=9 am, Out time=6 pm}",
                "in time 9 30 out time 6 15", "{In time=9 30, Out time=6 15}",
                "phone number 98480 12345", "{Phone number=9848012345}",
                "phone number 9848012345 petrol 200", "{Phone number=9848012345, Petrol (Rs)=200}",
                "gym ho gaya petrol teen sau", "{Gym=true, Petrol (Rs)=300}",
                "status leave", "{}",
                "in time 9 to 5", "{In time=9 to 5}",
                "remarks 5 kg rice", "{Remarks=5 kg rice}",
                "gym done and petrol 200 and status absent", "{Gym=true, Petrol (Rs)=200, Status=Absent}",
                "cash 5000", "{Cash sales=5000}",
                "petrol rs 250", "{Petrol (Rs)=250}",
                "remarks 3 customers came", "{Remarks=3 customers came}",
                "remarks sold 5 and bought 3", "{Remarks=Sold 5 and bought 3}",
                "status present gym yes", "{Status=Present, Gym=true}",
                "petrol 300 status is present and gym done", "{Petrol (Rs)=300, Status=Present, Gym=true}",
                "1200 in petrol and present in status", "{Petrol (Rs)=1200, Status=Present}");
    }

    /** "sales 2 lakh" is 2 lakh in Sales, not "lakh" in Sales 2. */
    @Test public void namesWithNumbersInThem() {
        fills(SHOP,
                "item rice qty 5 rate 60", "{Item=Rice, Qty=5, Rate=60}",
                "shift 2 500", "{Shift 2=500}",
                "sales 2 lakh", "{Sales=200000}",
                "sales 2 5000", "{Sales 2=5000}",
                "sales 2", "{Sales=2}",
                "in 5 out 6", "{In=5, Out=6}",
                "5000 in sales", "{Sales=5000}",
                "rice 5 60", "{}",
                "item rice and dal qty 2", "{Item=Rice and dal, Qty=2}",
                "5 kg rice", "{}");
    }

    /** An amount is never put under a name. */
    @Test public void inOrderWhenNoNameIsSaid() {
        fills(WHO,
                "name ravi amount 500", "{Name=Ravi, Amount=500}",
                "ravi and 500", "{Name=Ravi, Amount=500}",
                "ravi 500", "{}",
                "500 and ravi", "{}",
                "ravi kumar, 500", "{Name=Ravi kumar, Amount=500}",
                "amount 500 name ravi", "{Amount=500, Name=Ravi}",
                "ravi", "{}",
                "one thousand and fifty", "{}",
                "5000 200", "{}",
                "5000 6000", "{}");
    }

    /** But never two numbers. */
    @Test public void oneColumnTakesEverything() {
        fills(STEPS,
                "8000", "{Steps=8000}",
                "steps 8000", "{Steps=8000}",
                "eight thousand", "{Steps=8000}",
                "i did 8000", "{Steps=8000}",
                "8000 steps", "{Steps=8000}",
                "skip", "{}",
                "8000 9000", "{}",
                "8,000", "{Steps=8000}");
    }

    @Test public void numbersAndText() {
        value(text("Sales"),
                "five thousand", "Long 5000",
                "5,000 rupees", "Long 5000",
                "5k", "Long 5000",
                "1.5 lakh", "Long 150000",
                "aidu velu", "Long 5000",
                "ayidu velu", "Long 5000",
                "twelve hundred", "Long 1200",
                "10 to 5", "String 10 to 5",
                "9 am", "String 9 am",
                "9848012345", "String 9848012345",
                "040 2345", "String 0402345",
                "007", "String 007",
                "0", "Long 0",
                "zero", "Long 0",
                "it is 5000", "Long 5000",
                "about 5000", "Long 5000",
                "good day", "String Good day",
                "write good day", "String Good day",
                "it is good day", "String Good day",
                "dedh lakh", "Long 150000",
                "dhai hazaar", "Long 2500",
                "saade teen hazaar", "Long 3500",
                "sava lakh", "Long 125000",
                "paune do lakh", "Long 175000",
                "two and a half thousand", "Long 2500",
                "ek sau pachaas", "Long 150",
                "pachpan", "Long 55",
                "do hazaar", "Long 2000",
                "do", "Long 2",
                "5000 200", "null",
                "5000 6000", "null",
                "one lakh twenty thousand five hundred", "Long 120500",
                "25 percent", "String 25%",
                "5 kg", "String 5 kg",
                "twenty five", "Long 25",
                "forty two thousand", "Long 42000",
                "nuta iravai aidu", "Long 125",
                "rendu vela aidu vandalu", "Long 2500",
                "a thousand", "Long 1000",
                "thousand", "Long 1000",
                "to thousand", "null",
                "sales 5000", "Long 5000",
                "sale 200", "Long 200",
                "Ravi Kumar", "String Ravi Kumar",
                "met 3 people", "String Met 3 people",
                "5 point 5", "Double 5.5",
                "three point two five lakh", "Long 325000",
                "minus 50", "Long -50",
                "5000 no sorry 6000", "Long 6000",
                "10 20 30", "null",
                "yes", "String Yes",
                "no", "String No",
                "5000/-", "Long 5000",
                "Rs.500", "Long 500",
                "2 crore", "Long 20000000",
                "1,50,000", "Long 150000",
                "99.50", "Double 99.5",
                "half lakh", "Long 50000",
                "five thousand only", "Long 5000",
                "nine thousand nine hundred ninety nine", "Long 9999",
                "1 lakh 50 thousand", "Long 150000",
                "5 hundred 50", "Long 550",
                "twenty-five", "Long 25",
                "\u0c2a\u0c26\u0c3f \u0c35\u0c47\u0c32\u0c41", "Long 10000",
                "\u0936\u0941\u092d \u0926\u093f\u0928", "String \u0936\u0941\u092d \u0926\u093f\u0928",
                "iravai velu", "Long 20000",
                "enimidi vandala yabhai", "Long 850",
                "half an hour", "String Half an hour",
                "9:30", "String 9:30",
                "ek sau do", "Long 102",
                "teen sau likh do", "Long 300",
                "5 and half thousand", "null",
                "three hundred two", "Long 302",
                "paanch sau", "Long 500",
                "chaar hazaar paanch sau", "Long 4500",
                "veyyi", "Long 1000",
                "1000000", "Long 1000000",
                "12 lakh 34 thousand 567", "Long 1234567",
                "ten thousand and fifty", "Long 10050",
                "two zero five", "null",
                "one two three", "null",
                "fifteen hundred rupees", "Long 1500",
                "5 lakhs", "Long 500000",
                "saat", "Long 7",
                "aidu vandala yabhai", "Long 550",
                "naalugu velu", "Long 4000",
                "padihenu vandalu", "Long 1500",
                "sixty", "Long 60",
                "10th", "String 10th",
                "4 30 pm", "String 4 30 pm",
                "two thirty", "null",
                "five", "Long 5",
                "to", "null",
                "two", "Long 2");
    }

    @Test public void tickBox() {
        value(GYM_DONE,
                "yes", "Boolean true",
                "done", "Boolean true",
                "haan", "Boolean true",
                "avunu", "Boolean true",
                "no", "Boolean false",
                "nahi", "Boolean false",
                "ledu", "Boolean false",
                "not yet", "Boolean false",
                "ho gaya", "Boolean true",
                "maybe", "null",
                "kar diya", "Boolean true",
                "not done", "Boolean false",
                "tick", "Boolean true",
                "done boss", "Boolean true");
    }

    @Test public void dropDown() {
        value(STATUS,
                "present", "String Present",
                "Presents", "String Present",
                "absent", "String Absent",
                "half", "String Half day",
                "half day", "String Half day",
                "yes", "String Present",
                "write present", "String Present",
                "on leave", "String On leave",
                "presence", "String Presence",
                "abscent", "String Absent",
                "hof day", "String Hof day");
    }

    @Test public void wordsInsteadOfALetter() {
        SheetAnswer.Column pa = new SheetAnswer.Column("Attendance", "text", Arrays.asList("P", "A", "L")), yn = new SheetAnswer.Column("Paid", "text", Arrays.asList("Yes", "No"));
        value(pa, "present", "String P", "absent", "String A", "leave", "String L", "p", "String P");
        value(yn, "haan", "String Yes", "nahi", "String No", "avunu", "String Yes", "yes", "String Yes");
        value(text("Notes"), "3 customers came", "String 3 customers came", "500", "Long 500", "sales were 2 thousand less", "String Sales were 2 thousand less");
    }

    @Test public void skipsAndStops() {
        for (String s : new String[]{"skip", "Skip it", "nothing", "leave it", "blank", "next", "kuch nahi", "kuchh nahi", "chhodo", "vaddu", "em ledu", "leave it blank", "pata nahi", "not now", "\u0c35\u0c26\u0c4d\u0c26\u0c41"}) { assertTrue(s, SheetAnswer.skip(s)); assertFalse(s, SheetAnswer.stop(s)); }
        for (String s : new String[]{"stop", "cancel", "that's all", "that is all", "enough", "bas", "chalu", "Stop it boss", "nothing else", "aapu", "ruko", "\u092c\u0938"}) { assertTrue(s, SheetAnswer.stop(s)); assertFalse(s, SheetAnswer.skip(s)); }
        for (String s : new String[]{"yes", "no", "5000", "done", "good day", "zero", "next week", "stopped", "nothing much happened", "", "sales 5000"}) { assertFalse(s, SheetAnswer.skip(s)); assertFalse(s, SheetAnswer.stop(s)); }
        assertFalse(SheetAnswer.skip(null));
        assertFalse(SheetAnswer.stop(null));
    }

    @Test public void saysTheValues() {
        assertEquals("sales 5,000, expenses 1,200 and notes good day", SheetAnswer.words(SheetAnswer.match(Collections.singletonList("sales 5000 expenses 1200 notes good day"), DAY)));
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("Sales", 150000L);
        assertEquals("sales 1,50,000", SheetAnswer.words(v));
        v.put("Petrol", 99.5);
        assertEquals("sales 1,50,000 and petrol 99.50", SheetAnswer.words(v));
        v.put("Gym", true);
        v.put("Name", "Ravi");
        v.put("GST", -18L);
        v.put("Phone", "9848012345");
        assertEquals("sales 1,50,000, petrol 99.50, gym yes, name Ravi, GST minus 18 and phone 9848012345", SheetAnswer.words(v));
        assertEquals("", SheetAnswer.words(new LinkedHashMap<String, Object>()));
    }

    @Test public void changes() {
        String[] said = {"change sales to 6000", "{Sales=6000}", "sales to 6000", "{Sales=6000}", "sales 6000", "{Sales=6000}", "make sales 6000 not 5000", "{Sales=6000}", "sales from 5000 to 6000", "{Sales=6000}", "sales ko 6000", "{Sales=6000}",
                "sales 6000 ki", "{Sales=6000}", "sales ko 6000 karo", "{Sales=6000}", "notes to holiday", "{Notes=Holiday}", "Change Sales to 6000", "{Sales=6000}", "sales", "{}", "6000", "{}", "sales not 5000 6000", "{}", "replace sales with 6000", "{Sales=6000}", "change 5000 to 6000", "{}", "sales to thousand", "{}", "", "{}"};
        for (int i = 0; i < said.length; i += 2) assertEquals(said[i], said[i + 1], SheetAnswer.fixed(said[i], DAY).toString());
    }

    @Test public void nothingToRead() {
        assertTrue(SheetAnswer.match(null, DAY).isEmpty());
        assertTrue(SheetAnswer.match(Arrays.asList(null, "", " "), DAY).isEmpty());
        assertTrue(SheetAnswer.match(Collections.singletonList("sales 5000"), Collections.<SheetAnswer.Column>emptyList()).isEmpty());
        assertTrue(SheetAnswer.match(Collections.singletonList("5000"), Collections.singletonList(DATE)).isEmpty());
        for (String s : new String[]{null, "", "...", ",", "?"}) assertEquals(null, SheetAnswer.value(s, text("Sales")));
    }

    /** No sentence of these words may end the answer with an error, whatever the recognizer writes. */
    @Test public void neverFails() {
        String[] w = {"sales", "5000", "and", "in", "notes", "to", "thousand", "total", "date", ",", "half", "a", "point", "gym", "no", "present", "sava", "do", "sau", "-", "%", "98480", "2"};
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < 20000; i++) {
            StringBuilder b = new StringBuilder();
            for (int k = r.nextInt(7); k >= 0; k--) b.append(w[r.nextInt(w.length)]).append(' ');
            for (List<SheetAnswer.Column> c : Arrays.asList(DAY, GYM, SHOP, WHO, STEPS)) SheetAnswer.match(Collections.singletonList(b.toString()), c);
            SheetAnswer.value(b.toString(), STATUS);
            SheetAnswer.fixed(b.toString(), DAY);
        }
    }

    private static String plain(String said, String... names) {
        List<SheetAnswer.Column> c = new java.util.ArrayList<>();
        for (String n : names) c.add(new SheetAnswer.Column(n, "text", Collections.<String>emptyList()));
        return SheetAnswer.match(Collections.singletonList(said), c).toString();
    }

    @Test public void fromNameToNameInWords() {
        assertEquals("{Ravi=Present, Priya=Absent}", plain("ravi present priya absent", "Ravi", "Priya"));
        assertEquals("{Ravi=Present, Priya=Absent}", plain("ravi is present priya is absent", "Ravi", "Priya"));
        assertEquals("{Status=Done, Notes=Good}", plain("status done notes good", "Status", "Notes"));
        assertEquals("{Morning=Done, Evening=Not done}", plain("morning done evening not done", "Morning", "Evening"));
        assertEquals("{Customer=Ramesh, Village=Kothapet, Amount=2500}", plain("customer ramesh village kothapet amount 2500", "Customer", "Village", "Amount"));
        // unclear: he is asked one by one
        assertEquals("{}", plain("notes talked to customer ramesh", "Notes", "Customer"));
        assertEquals("{}", plain("notes good sales today", "Notes", "Sales"));
        assertEquals("{}", plain("sales good expenses bad", "Sales", "Expenses"));
        assertEquals("{}", plain("present ravi absent priya", "Ravi", "Priya"));
    }
}
