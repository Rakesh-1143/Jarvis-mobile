package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** The owner's sheets: their links, names and columns, the reminder's days, and the words Jarvis says after a job. */
public class SheetBookTest {
    private static final String ID = "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789abcdefg";

    private static SheetBook.Sheet sheet(String id, String name, String title) { SheetBook.Sheet s = new SheetBook.Sheet(id); s.name = name; s.title = title; return s; }
    private static String called(String said, SheetBook.Sheet... all) { List<String> n = new ArrayList<>(); for (SheetBook.Sheet s : SheetBook.called(Arrays.asList(all), said)) n.add(s.id); return String.join(",", n); }

    @Test public void linksOfASheet() {
        for (String l : new String[]{"https://docs.google.com/spreadsheets/d/" + ID + "/edit?usp=sharing", "https://docs.google.com/spreadsheets/u/0/d/" + ID + "/edit#gid=0", "https://docs.google.com/a/shop.in/spreadsheets/d/" + ID + "/",
                "Sales\nhttps://docs.google.com/spreadsheets/d/" + ID + "/edit?usp=drivesdk thanks", "https://docs.google.com/spreadsheets/d/" + ID}) assertEquals(l, ID, SheetBook.sheetIn(l));
        for (String l : new String[]{null, "", "https://docs.google.com/document/d/" + ID + "/edit", "https://docs.google.com/spreadsheets/d/e/2PACX-1vQabcdefghijklmnopqrst/pubhtml", "https://docs.google.com/spreadsheets/u/0/", "https://evil.example/spreadsheets/d/" + ID,
                "https://docs.google.com.evil.example/spreadsheets/d/" + ID}) assertNull(l, SheetBook.sheetIn(l));
    }

    @Test public void addressOfTheHelper() {
        String a = "https://script.google.com/macros/s/AKfycbx_0123456789-abcdefghijklmnop/exec";
        assertEquals(a, SheetBook.helperIn("here: " + a));
        assertEquals("https://script.google.com/a/macros/shop.in/s/AKfycbx_0123456789-abcdefghijklmnop/exec", SheetBook.helperIn("https://script.google.com/a/macros/shop.in/s/AKfycbx_0123456789-abcdefghijklmnop/exec"));
        for (String l : new String[]{null, "https://script.google.com/home/projects/1abcdefghijklmnopqrstuv/edit", a.replace("/exec", "/dev"), a.replace("https:", "http:"), a.replace("script.google.com", "script.google.com.evil.example"), "https://evil.example/?u=" + a.substring(8)}) assertNull(l, SheetBook.helperIn(l));
        assertTrue(SheetBook.wrongHelper(a.replace("/exec", "/dev")));
        assertFalse(SheetBook.wrongHelper(a));
        assertFalse(SheetBook.wrongHelper("https://example.com"));
    }

    @Test public void whichSheetIsMeant() {
        SheetBook.Sheet sales = sheet("s", "", "Shop Sales 2027"), att = sheet("a", "Attendance", "Sheet of July"), exp = sheet("e", "Expenses", ""), sm = sheet("m", "Sales Mumbai", "");
        assertEquals("s", called("sales", sales, att, exp));
        assertEquals("a", called("attendance sheet", sales, att, exp));
        assertEquals("a", called("attendence", sales, att, exp));
        assertEquals("e", called("expense", sales, att, exp));
        assertEquals("s", called("my shop sales sheet", sales, att, exp));
        assertEquals("s", called("sels", sheet("s", "Sales", ""), att));
        assertEquals("", called("stock", sales, att, exp));
        assertEquals("", called("", sales, att));
        assertEquals("both can be meant: Jarvis asks", "s,m", called("sales", sales, sm));
        assertEquals("the exact one wins", "x", called("sales", sheet("x", "Sales", ""), sm));
        assertEquals("", called("may", sheet("d", "day", "")));
        assertEquals("s", called("సేల్స్", sheet("s", "Sales", ""), att));
    }

    @Test public void aNameForANewSheet() {
        assertEquals("Shop Sales", SheetBook.nameFrom("Shop Sales - Google Sheets", 0));
        assertEquals("Shop Sales", SheetBook.nameFrom("Shop Sales", 0));
        assertEquals("Sheet 1", SheetBook.nameFrom("", 0));
        assertEquals("Sheet 3", SheetBook.nameFrom("https://docs.google.com/spreadsheets/d/" + ID, 2));
        assertEquals("sheet", sheet("x", "", "").said());
        assertEquals("Sheet 1", sheet("x", "Sheet 1", "").said());
        assertEquals("Sales sheet", sheet("x", "Sales", "other").said());
    }

    @Test public void keptAndReadAgain() throws Exception {
        SheetBook.Sheet s = sheet(ID, "Sales", "Shop \"2027\""); s.tab = "Jan"; s.used = 5;
        s.columns = SheetBook.columns(new JSONArray("[{\"name\":\"Date\",\"kind\":\"date\"},{\"name\":\"Sales\",\"kind\":\"text\"},{\"name\":\"Status\",\"kind\":\"text\",\"choices\":[\"Present\",\"Absent\"]},{\"name\":\"Total\",\"kind\":\"formula\"}]"));
        SheetBook.Sheet r = SheetBook.read(SheetBook.write(Collections.singletonList(s))).get(0);
        assertEquals("Sales|Shop \"2027\"|Jan|5|4", r.name + "|" + r.title + "|" + r.tab + "|" + r.used + "|" + r.columns.size());
        assertEquals(Arrays.asList("Present", "Absent"), r.columns.get(2).choices);
        assertEquals("Sales and Status", SheetBook.names(SheetBook.open(r.columns), 8));
        assertTrue(SheetBook.read("broken").isEmpty());
    }

    @Test public void manyColumnsAreNotAllReadOut() {
        List<SheetAnswer.Column> c = new ArrayList<>();
        for (int i = 1; i <= 10; i++) c.add(new SheetAnswer.Column("C" + i, "text", new ArrayList<>()));
        assertEquals("C1, C2, C3 and 7 more", SheetBook.names(c, 3));
        assertEquals("only one more is simply named", 10, SheetBook.names(c, 9).split(", | and ").length);
    }

    @Test public void reminderDays() throws Exception {
        assertEquals("every day at 9:00 PM", SheetReminder.every("21:00", "daily"));
        assertEquals("every weekday at 6:30 AM", SheetReminder.every("06:30", "weekdays"));
        assertEquals("on:12345", SheetReminder.repeat("mon,tue,wed,thu,fri")[0]);
        assertEquals("weekly/5", String.join("/", SheetReminder.repeat("fri")));
        assertEquals("every Monday and Thursday at 9:00 PM", SheetReminder.every("21:00", "mon,thu"));
        assertEquals("daily", SheetReminder.repeat("mon,tue,wed,thu,fri,sat,sun")[0]);
        assertEquals("daily", SheetReminder.repeat("whatever")[0]);
        TimeZone india = TimeZone.getTimeZone("Asia/Kolkata");
        long now = 1798792800000L; // Fri 1 Jan 2027, 15:10 in India
        assertEquals("21:00", ClockTimes.clockOf(SheetReminder.item("x", "sales sheet", "21:00", "daily", now, india).getLong("at"), india));
        JSONObject mon = SheetReminder.item("x", "sales sheet", "09:00", "mon", now, india);
        assertEquals(1, ClockTimes.weekdayOf(mon.getLong("at"), india));
        assertTrue(mon.getLong("at") > now && mon.getLong("at") < now + 4 * 86_400_000L);
        for (String d : new String[]{"daily", "weekdays", "mon,wed", "sun"}) assertTrue(d, ClockTimes.repeats(SheetReminder.item("x", "s", "21:00", d, now, india)));
    }

    @Test public void whatHeSaysAfterwards() throws Exception {
        assertEquals("Done Boss. Sales 5,000 and expenses 1,200 are in the sales sheet. Notes is still empty.", SheetJobs.doneWords(new JSONObject("{\"ok\":true,\"wrote\":{\"Sales\":\"5,000\",\"Expenses\":\"1,200\"},\"left\":[\"Notes\"]}"), "sales sheet", false).replace("Expenses 1,200 and sales 5,000", "Sales 5,000 and expenses 1,200"));
        assertEquals("Done Boss. Sales 6,000 is in the sales sheet. Before, it was sales 4,000.", SheetJobs.doneWords(new JSONObject("{\"ok\":true,\"wrote\":{\"Sales\":\"6,000\"},\"old\":{\"Sales\":\"4,000\"},\"left\":[]}"), "sales sheet", false));
        assertEquals("Done Boss. Sales 6 is in the sales sheet.", SheetJobs.doneWords(new JSONObject("{\"ok\":true,\"wrote\":{\"Sales\":\"6\"},\"old\":{\"Sales\":\"\"}}"), "sales sheet", false));
        assertEquals("Done Boss. Item tea is in a new row of the sales sheet.", SheetJobs.doneWords(new JSONObject("{\"ok\":true,\"wrote\":{\"Item\":\"tea\"}}"), "sales sheet", true));
        assertEquals("Boss, that's already in the sales sheet.", SheetJobs.doneWords(new JSONObject("{\"ok\":true,\"wrote\":{}}"), "sales sheet", false));
    }

    @Test public void undoThatTakesTheSheetWordsBack() {
        VoiceCommand fill = VoiceCommand.parse("add sales 5000 to my shop sheet");
        assertEquals("fill|shop|sales 5000", fill.message);
        assertEquals("undo|shop|", Refer.undo(fill, null, null).message);
        assertNull(Refer.undo(VoiceCommand.parse("open my shop sheet"), null, null));
    }

    @Test public void theAiCanNameASheetJob() {
        assertEquals("fill||sales 5000", BrainCommands.fromBrain("SHEET", "fill", "sales 5000").message);
        assertEquals("read||today", BrainCommands.fromBrain("sheet", "read", "").message);
        assertEquals("open||", BrainCommands.fromBrain("SHEET", "Open", "x").message);
        assertNull(BrainCommands.fromBrain("SHEET", "delete", ""));
        assertNull(BrainCommands.fromBrain("SHEET", "fill", "a|b"));
    }
}
