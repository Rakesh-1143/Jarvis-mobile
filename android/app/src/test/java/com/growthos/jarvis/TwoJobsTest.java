package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Several jobs in one sentence, with no clear "and" between them. */
public class TwoJobsTest {
    private static void jobs(String t, String... jobs) { assertEquals(t, java.util.Arrays.asList(jobs), trimmed(MultiTask.parts(t))); }

    private static java.util.List<String> trimmed(java.util.List<String> l) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String s : l) out.add(s.trim());
        return out;
    }

    @Test public void anAlarmForEachTime() {
        jobs("set two alarms one at 6 and one at 6 30", "set an alarm for 6", "set an alarm for 6:30");
        jobs("set alarms for 6, 6:15 and 6:30 am", "set an alarm for 6 am", "set an alarm for 6:15 am", "set an alarm for 6:30 am");
        jobs("wake me up at 6 and also at 6 30", "set an alarm for 6", "set an alarm for 6:30");
        jobs("set alarms for 6 and 7 every day", "set an alarm for 6 every day", "set an alarm for 7 every day");
        jobs("udayam 6 ki 6 30 ki alarm pettu", "udayam 6 baje alarm lagao", "udayam 6 30 baje alarm lagao");
        jobs("wake me up at 6 30");
        jobs("set an alarm for 6 30");
    }

    @Test public void twoReminders() {
        jobs("remind me at 5 to call ravi and at 6 to go to the gym", "remind me at 5 to call ravi", "remind me at 6 to go to the gym");
        jobs("remind me to call the bank at 11 and to pay the bill at 5", "remind me to call the bank at 11", "remind me to pay the bill at 5");
        jobs("remind me to call ravi at 5 and amma at 6", "remind me to call ravi at 5", "remind me to call amma at 6");
        jobs("5 baje ravi ko call karna aur 6 baje gym jana yaad dilana", "5 baje ravi ko call karna yaad dilana", "6 baje gym jana yaad dilana");
        jobs("remind me to buy milk and bread at 5");
    }

    @Test public void aMessageAndWhereIAm() {
        jobs("message ravi i'm on the way and share my location with him", "message ravi i'm on the way", "share my location with ravi");
        jobs("ravi ko message karo ki main late ho jaunga aur location bhej do", "ravi ko message karo ki main late ho jaunga", "share my location with ravi");
    }

    @Test public void aListReadOut() {
        jobs("add milk eggs and bread to my shopping list and read it out", "add milk eggs and bread to my shopping list", "read my shopping list");
    }

    @Test public void oneJobAfterTheOther() {
        jobs("battery entha undi time entha ayindi", "battery entha undi", "time entha ayindi");
        jobs("repu 6 gantalaku alarm pettu amma ki good night ani message pampu", "repu 6 gantalaku alarm pettu", "amma ki good night ani message pampu");
        jobs("lower the brightness turn on battery saver and turn off bluetooth", "lower the brightness", "turn on battery saver", "turn off bluetooth");
        jobs("message pampu ravi ki nenu vastunna ani amma ki call chey", "message pampu ravi ki nenu vastunna ani", "amma ki call chey");
        jobs("టార్చ్ ఆన్ చెయ్యి వాల్యూమ్ పెంచు", "టార్చ్ ఆన్ చెయ్యి", "వాల్యూమ్ పెంచు");
    }

    @Test public void laterInsideAMessage() {
        jobs("ravi ki message chey nenu tarvata call chesta ani");
        jobs("vaallaki message chey nenu tarvata call chesta ani");
        jobs("ravi ki message chey vastunna ani tarvata amma ki call chey", "ravi ki message chey vastunna ani", "amma ki call chey");
    }

    @Test public void stillOneJob() {
        for (String t : new String[]{"open youtube play believer", "play turn down for what", "ravi ko bolo torch band karo", "ravi ki torch off chey ani cheppu", "message ravi good morning turn on the torch", "note buy milk turn off the geyser", "what's the time in london",
                "gaana chalao arijit singh ka", "alarm band karo subah 6 baje ka", "call amma and turn on the speaker", "amma ko call karo speaker on karo", "search how to turn on wifi"}) jobs(t);
        assertEquals("amma", VoiceCommand.parse("call amma turn on the speaker").target);
    }
}
