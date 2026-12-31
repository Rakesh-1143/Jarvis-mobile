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

    /** Each of these did something else before: typed "ravi ki ok", wrote to "paani peene" or to "is", searched YouTube. */
    @Test public void doneWrongBefore() {
        assertEquals("SEND_MESSAGE|ravi|ఓకే", p("రవికి ఓకే అని రిప్లై ఇవ్వు"));
        assertEquals("REPLY||ok", p("ok ani reply ivvu"));
        assertEquals("SEND_MESSAGE|ravi|ओके", p("रवि को ओके बोलकर रिप्लाई करो"));
        assertEquals("INFO|handy:every:2 hours|paani peene", p("mujhe paani peene ki yaad dilao har 2 ghante mein"));
        for (String t : new String[]{"isko telugu mein batao", "deenni telugu lo cheppu", "ఇది తెలుగులో చెప్పు", "इसको तेलुगु में बताओ"}) assertTrue(t + ": " + p(t), p(t).startsWith("SCREEN_LOOK|Translate the main text on this screen into Telugu"));
        assertEquals("INFO|repeat_song:one|", p("మళ్ళీ ఇదే పాట పెట్టు"));
        assertEquals("NEWS||", p("ఈ రోజు వార్తలు చెప్పు"));
        for (String t : new String[]{"roz subah 7 baje news sunao", "every day at 7 am news sunao"}) assertEquals(t, "AUTOMATION_SAVE|time:daily 07:00|news sunao", p(t));
        assertEquals("AUTOMATION_SAVE|time:daily 18:00|mausam batao", p("har shaam 6 baje mausam batao"));
        assertEquals("REMINDER_PLAN|tomorrow 10:00|డాక్టర్ దగ్గరికి వెళ్ళాలి", p("రేపు పది గంటలకు డాక్టర్ దగ్గరికి వెళ్ళాలి గుర్తు చెయ్యి"));
        assertEquals("TOGGLE|battery saver|on", p("save battery"));
        assertEquals("INFO|moto14:page|batteryuse", p("which app is using the most battery"));
    }

    @Test public void askedInTeluguAndHindi() {
        for (String t : new String[]{"నాకు ఎవరైనా మెసేజ్ చేశారా", "किसी ने मैसेज किया क्या"}) assertEquals(t, "READ_NOTIFICATIONS||", p(t));
        for (String t : new String[]{"వాట్సాప్ లో కొత్త మెసేజ్ లు ఉన్నాయా", "व्हाट्सएप पर नए मैसेज आए क्या"}) assertEquals(t, "READ_NOTIFICATIONS|whatsapp|", p(t));
        assertEquals("MISSED_CALLS||", p("मिस्ड कॉल है क्या"));
        assertEquals("TAP|like|", p("ये वीडियो लाइक करो"));
        assertEquals("READ_SCREEN||", p("స్క్రీన్ మీద ఏముంది"));
        assertEquals("SCREEN_LOOK||", p("ఇది ఏంటి చెప్పు"));
        assertEquals("EXPENSE_TOTAL|month|", p("ఈ నెల ఎంత ఖర్చు చేశాను"));
        assertEquals("ALARM_CONTROL|cancel:06:00|", p("ఆరు గంటల అలారం తీసెయ్యి"));
        assertEquals("SEARCH|youtube|अरिजीत सिंह", p("अरिजीत सिंह के गाने लगाओ"));
        assertEquals("MAP_SEARCH|dir:विजयवाड़ा|", p("विजयवाड़ा कितनी दूर है"));
        assertEquals("CALL_CONTROL|speaker_on|", p("లౌడ్ స్పీకర్ ఆన్ చెయ్యి"));
    }

    @Test public void cancelTheAlarmThatIsSet() {
        for (String t : new String[]{"cancel my alarm", "skip tomorrow's alarm", "cancel my next alarm", "delete alarm"}) assertEquals(t, AskMissing.Kind.CANCEL_ALARM, AskMissing.bare(t));
        assertEquals("Turn off your 5:30 AM alarm tomorrow, Boss? For another one, say its time.", AskMissing.thatAlarm("5:30 AM tomorrow"));
        assertEquals("ALARM_CONTROL|cancel:05:30|", p(AskMissing.thatOne("5:30 am", "yes")));
        assertNull(AskMissing.thatOne("5:30 am", "no"));
        assertNull(AskMissing.thatOne("5:30 am", "6 30"));
    }
}
