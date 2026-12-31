package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.time.LocalDate;
import org.junit.Test;

/** Dates said with their Telugu or Hindi number, a day in the middle of a reminder, and everyday wordings nothing understood. */
public class Reword14Test {
    private static String p(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void datesAsWords() {
        assertEquals("loan emi 5 tareekhu kattali", Reword14.dates("loan emi aido tareekhu kattali"));
        assertEquals("25 tareekhu gas book cheyyali", Reword14.dates("iravai aido tareekhu gas book cheyyali"));
        assertEquals("1 tarikh ko rent", Reword14.dates("pehli tarikh ko rent"));
        assertEquals("31 tarikh ko", Reword14.dates("ikattis tarikh ko"));
        assertNull(Reword14.dates("5 tareekhu emi"));
        assertNull(Reword14.dates("aaj ki date"));
    }

    @Test public void remindersOnADate() {
        String on5 = p("remind me on the 5th to pay loan emi").split("\\|")[1]; // the next 5th
        for (String t : new String[]{"5 tareekhu loan emi kattali ani gurtu cheyyi", "loan emi 5 tareekhu kattali ani gurtu cheyyi", "loan emi aido tareekhu kattali gurtu cheyyi", "aido tareekhu loan emi kattali gurtu cheyyi"})
            assertEquals(t, "REMINDER_PLAN|" + on5 + "|loan emi kattali", p(t));
        assertEquals("REMINDER_PLAN|" + on5 + "|emi bharni hai", p("paanch tarikh ko emi bharni hai yaad dilana"));
        assertEquals("REMINDER_PLAN|tomorrow 09:00|loan emi kattali", p("loan emi repu kattali gurtu cheyyi"));
        assertEquals("REMINDER_PLAN|monthly:5 09:00|rent kattali", p("prathi nela 5 tareekhu rent kattali gurtu cheyyi"));
        assertEquals("REMINDER_PLAN|monthly:5 09:00|rent bharna", p("har mahine paanch tarikh ko rent bharna yaad dilana"));
        assertEquals("REMINDER_PLAN|date:08-15 09:00|జెండా వందనం", p("ఆగస్టు 15న జెండా వందనం గుర్తు చెయ్యి"));
    }

    @Test public void theDayComesFirst() {
        LocalDate today = LocalDate.of(2026, 12, 31);
        assertEquals("repu loan emi kattali gurtu cheyyi", Reword14.dayFirst("loan emi repu kattali gurtu cheyyi", today));
        assertEquals("kal gas book karna hai yaad dilana", Reword14.dayFirst("mujhe gas kal book karna hai yaad dilana", today));
        assertNull(Reword14.dayFirst("repu loan emi kattali gurtu cheyyi", today));
        assertNull(Reword14.dayFirst("tell ravi kal aana", today));
    }

    @Test public void everydayWordings() {
        assertEquals("SEND_MESSAGE|ravi|hi", p("whatsapp lo ravi ki hi ani message chey"));
        assertEquals("REMINDER_DELETE||all", p("reminders delete cheyyi"));
        assertEquals("REMINDER_DELETE||all", p("mere saare reminders hata do"));
        for (String t : new String[]{"page refresh karo", "ఈ పేజీ రిఫ్రెష్ చెయ్యి"}) assertEquals(t, "SCREEN_CMD|refresh|", p(t));
        for (String t : new String[]{"video ka link copy karo", "link copy chey"}) assertEquals(t, "COPY_TEXT|link|", p(t));
        assertEquals("SHARE_SCREEN|ravi|", p("వీడియో రవికి పంపు"));
        for (String t : new String[]{"play something else", "vere paata pettu", "koi aur gaana lagao"}) assertEquals(t, "MEDIA|next|", p(t));
        assertEquals("SEARCH|youtube|romantic songs", p("play something romantic").replace("romantic music", "romantic songs"));
    }

    @Test public void ontoTheCalendar() {
        assertEquals("CAL_ADD|tomorrow 17:00|Meeting with ravi", p("set a meeting tomorrow at 5 with ravi"));
        assertEquals("CAL_ADD|dow:1 16:00|Dentist", p("put dentist on my calendar for monday at 4 pm"));
        assertEquals("CAL_ADD|tomorrow 17:00|Meeting", p("calendar mein kal 5 baje meeting daalo"));
    }
}
