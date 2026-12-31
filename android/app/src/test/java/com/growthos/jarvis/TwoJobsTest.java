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

    private static String times(String said) {
        StringBuilder b = new StringBuilder();
        for (String one : MultiTask.parts(said)) { VoiceCommand v = VoiceCommand.parse(one); b.append(b.length() == 0 ? "" : ", ").append(v.target).append(' ').append(v.message); }
        return b.toString();
    }

    @Test public void theSameReminderAtEachTime() {
        String[] pairs = {"Remind me to take medicine at 8 am and 8 pm", "08:00 take medicine, 20:00 take medicine",
                "remind me to take medicine at 8 am and 8 pm every day", "daily 08:00 take medicine, daily 20:00 take medicine",
                "remind me every day at 8 am and 8 pm to take my tablets", "daily 08:00 take my tablets, daily 20:00 take my tablets",
                "remind me at 8 am, 2 pm and 8 pm to take medicine", "08:00 take medicine, 14:00 take medicine, 20:00 take medicine",
                "remind me at 8 am 2 pm and 8 pm to take medicine", "08:00 take medicine, 14:00 take medicine, 20:00 take medicine",
                "remind me to take medicine 8 am 2:30 pm and 9 pm daily", "daily 08:00 take medicine, daily 14:30 take medicine, daily 21:00 take medicine",
                "remind me at 8 am, 2 and 8 pm to take medicine", "08:00 take medicine, 14:00 take medicine, 20:00 take medicine",
                "remind me to drink water at 10, 12 and 4 pm", "10:00 drink water, 12:00 drink water, 16:00 drink water",
                "remind me to take medicine at 8 in the morning and 9 at night", "08:00 take medicine, 21:00 take medicine",
                "roz subah 8 baje aur raat 8 baje dawai lene ki yaad dilana", "daily 08:00 dawai lene, daily 20:00 dawai lene",
                "udayam 8 ki ratri 9 ki tablets vesukomani gurthu chey", "08:00 tablets vesukomani, 21:00 tablets vesukomani"};
        for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i], pairs[i + 1], times(pairs[i]));
        assertEquals("daily 08:00 take medicine, daily 14:00 take medicine, daily 21:00 take medicine", times("remind me to take medicine three times a day at 8, 2 and 9"));
        assertEquals("daily 08:00 dawai lene, daily 18:00 dawai lene", times("roz subah aur shaam dawai lene ki yaad dilana"));
        assertEquals("daily 08:00 tablets vesukomani, daily 18:00 tablets vesukomani", times("roju udayam sayantram tablets vesukomani gurthu chey"));
        assertEquals("daily 09:00 stretch, daily 18:00 stretch", times("remind me to stretch every day at 9 and 6"));
        jobs("remind me to call amma tomorrow morning and evening", "remind me to call amma tomorrow morning", "remind me to call amma tomorrow evening");
        jobs("remind me to take the tablet morning and night", "remind me to take the tablet in the morning", "remind me to take the tablet at night");
        jobs("remind me every morning and evening to pray", "remind me every morning to pray", "remind me every evening to pray");
        for (String one : new String[]{"remind me to meet ravi and 8 friends at 5 pm", "remind me at 5 and 6 people are coming", "remind me to buy 5 and 6 volt batteries at 7 pm", "remind me about the evening and morning shift at 5 pm", "remind me to say good morning and good night to amma at 9 pm", "remind me to take medicine at 8 am"})
            assertEquals(one, 0, MultiTask.parts(one).size());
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
