package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Whole conversations without a phone: each sentence is read after the one before it, as {@link Conversation} does. */
public class ThenThatTest {
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 31);

    /** The first sentence alone, then pairs of a follow-up and the commands it means ("-" for none: it is read as any other sentence). */
    private static void talk(String first, String... then) { spoken("", first, then); }

    private static void spoken(String spoken, String first, String... then) {
        VoiceCommand last = VoiceCommand.parse(first);
        String heard = first;
        for (int i = 0; i < then.length; i += 2) {
            VoiceCommand now = VoiceCommand.parse(then[i]), one = AfterThat.next(last, heard, then[i], now, spoken);
            List<VoiceCommand> all = one != null ? java.util.Collections.singletonList(one) : ThenThat.next(last, heard, then[i], now, spoken, THURSDAY);
            assertEquals(first + " … " + then[i], then[i + 1], all == null ? "-" : words(all));
            if (all == null) continue;
            last = all.get(all.size() - 1);
            heard = ThenThat.words(all.get(0), heard, then[i]);
        }
    }

    private static String words(List<VoiceCommand> all) {
        StringBuilder b = new StringBuilder();
        for (VoiceCommand v : all) b.append(b.length() == 0 ? "" : " + ").append(v.type).append(v.target.isEmpty() && v.message.isEmpty() ? "" : " " + v.target).append(v.message.isEmpty() ? "" : "|" + v.message);
        return b.toString();
    }

    @Test public void aShoppingList() {
        talk("add milk to my shopping list", "and eggs", "LIST_ADD shopping|eggs", "remove the milk", "LIST_REMOVE shopping|milk", "what's on it", "LIST_READ shopping", "clear it", "LIST_CLEAR shopping");
        talk("shopping list mein doodh add karo", "aur ande bhi", "LIST_ADD shopping|ande", "aur do kilo chawal", "LIST_ADD shopping|do kilo chawal", "doodh hata do", "LIST_REMOVE shopping|doodh", "isme kya kya hai", "LIST_READ shopping", "sab hata do", "LIST_CLEAR shopping");
        talk("shopping list lo paalu add chey", "guddlu kuda", "LIST_ADD shopping|guddlu", "paalu teesey", "LIST_REMOVE shopping|paalu", "andulo emunnayi", "LIST_READ shopping", "anni teesey", "LIST_CLEAR shopping");
        talk("add milk to my shopping list", "take the milk off", "LIST_REMOVE shopping|milk", "thanks", "-", "and call amma", "-", "remove the alarm", "-", "turn off the light", "-");
        spoken("Boss, your shopping list has 3 items: eggs, milk and bread.", "read my shopping list", "delete the second one", "LIST_REMOVE shopping|milk");
        spoken("Boss, your shopping list has 3 items: eggs, milk and bread.", "read my shopping list", "chivaridi teesey", "LIST_REMOVE shopping|bread");
    }

    @Test public void byAnHour() {
        talk("remind me at 5 pm to go to the gym", "postpone it by 1 hour", "INFO moto14:remmove|go to the gym|||by:60", "make it 10 minutes earlier", "INFO moto14:remmove|go to the gym|||by:-10");
        talk("remind me tomorrow at 5 pm to pay rent", "1 ghanta baad kar do", "INFO moto14:remmove|pay rent|||by:60");
        talk("remind me tomorrow at 5 pm to pay rent", "postpone it to 6", "REMINDER_DELETE pay rent|newest + REMINDER_PLAN tomorrow 18:00|pay rent");
        talk("remind me in 10 minutes to check the oven", "postpone it by 5 minutes", "REMINDER_DELETE check the oven|newest + REMINDER +900|check the oven");
        talk("set an alarm for 6 am", "postpone it by 30 minutes", "ALARM_CONTROL cancel:06:00 + ALARM 06:30", "ek ghanta aage kar do", "ALARM_CONTROL cancel:06:30 + ALARM 07:30", "push it to 9", "ALARM_CONTROL cancel:07:30 + ALARM 09:00");
        talk("set an alarm for 11 45 pm", "make it 30 minutes later", "ALARM_CONTROL cancel:23:45 + ALARM 00:15");
        talk("turn on the torch", "postpone it by 1 hour", "-");
    }

    @Test public void alarms() {
        talk("set an alarm for 6 am", "and another one at 6 30", "ALARM 06:30", "also at 7", "ALARM 07:00", "not 7 make it 7 30", "ALARM_CONTROL cancel:07:00 + ALARM 07:30",
                "every day", "ALARM_CONTROL cancel:07:30 + ALARM 07:30|daily", "make it 8", "ALARM_CONTROL cancel:07:30 + ALARM 08:00|daily", "cancel", "ALARM_CONTROL cancel:08:00");
        talk("subah 6 baje ka alarm lagao", "ek aur 7 30 baje ka", "ALARM 07:30", "8 baje ka bhi", "ALARM 08:00", "roz ka kar do", "ALARM_CONTROL cancel:08:00 + ALARM 08:00|daily", "cancel karo", "ALARM_CONTROL cancel:08:00");
        talk("udayam 6 gantalaku alarm pettu", "inkokati 7 30 ki pettu", "ALARM 07:30", "8 ki kuda pettu", "ALARM 08:00", "roju pettu", "ALARM_CONTROL cancel:08:00 + ALARM 08:00|daily", "cancel chey", "ALARM_CONTROL cancel:08:00");
        talk("set an alarm for 6 am", "on weekdays", "ALARM_CONTROL cancel:06:00 + ALARM 06:00|weekdays");
        talk("set an alarm for 6 am", "thanks", "-", "ok", "-", "never mind", "-");
        spoken("Boss, your next alarm is at 6:30 AM, Friday.", "when is my next alarm", "make it 7", "ALARM_CONTROL cancel:06:30 + ALARM 07:00");
        spoken("Boss, your next alarm is at 6:30 AM, Friday.", "when is my next alarm", "cancel it", "ALARM_CONTROL cancel:06:30");
    }

    @Test public void reminders() {
        talk("remind me tomorrow at 9 to pay the bill", "change it to 10", "REMINDER_DELETE pay the bill|newest + REMINDER_PLAN tomorrow 10:00|pay the bill", "change it to pay the electricity bill", "REMINDER_DELETE pay the bill|newest + REMINDER_PLAN tomorrow 10:00|pay the electricity bill",
                "every day", "REMINDER_DELETE pay the electricity bill|newest + REMINDER_PLAN daily 10:00|pay the electricity bill", "cancel it", "REMINDER_DELETE pay the electricity bill|newest");
        talk("remind me at 5 pm to call amma", "tomorrow instead", "REMINDER_DELETE call amma|newest + REMINDER_PLAN tomorrow 17:00|call amma", "make it monday", "REMINDER_DELETE call amma|newest + REMINDER_PLAN dow:1 17:00|call amma", "on weekdays only", "REMINDER_DELETE call amma|newest + REMINDER_PLAN on:12345 17:00|call amma");
        talk("remind me at 5 pm to call amma", "and tomorrow", "REMINDER_PLAN tomorrow 17:00|call amma");
        talk("remind me at 5 pm to call amma", "in 20 minutes instead", "REMINDER_DELETE call amma|newest + REMINDER +1200|call amma");
        talk("shaam 5 baje amma ko call karna yaad dilana", "kal kar do", "REMINDER_DELETE call amma|newest + REMINDER_PLAN tomorrow 17:00|call amma", "7 baje kar do", "REMINDER_DELETE call amma|newest + REMINDER_PLAN tomorrow 19:00|call amma", "roz yaad dilana", "REMINDER_DELETE call amma|newest + REMINDER_PLAN daily 19:00|call amma", "use hata do", "REMINDER_DELETE call amma|newest");
        talk("repu udayam 9 gantalaku bill kattamani gurtu chey", "10 ki marchu", "REMINDER_DELETE bill kattamani|newest + REMINDER_PLAN tomorrow 10:00|bill kattamani", "adi teesey", "REMINDER_DELETE bill kattamani|newest");
        talk("remind me at 5 pm to call amma", "thanks", "-", "how are you", "-", "every month", "-");
        talk("remind me to drink water every hour", "stop it", "REMINDER_DELETE drink water");
    }

    @Test public void remindersReadOut() {
        String two = "Boss, you have 2 reminders. Take tablets, every day at 8:00 AM. Take tablets, today at 9:00 PM.";
        spoken(two, "what are my reminders", "delete the second one", "REMINDER_DELETE take tablets|told:today at 9:00 PM", "the first one too", "REMINDER_DELETE take tablets|told:every day at 8:00 AM");
        spoken(two, "what are my reminders", "delete all of them", "REMINDER_DELETE |all");
        spoken(two, "what are my reminders", "cancel it", "REMINDER_DELETE"); // asks which one
        spoken(two, "naa reminders cheppu", "rendodi teesey", "REMINDER_DELETE take tablets|told:today at 9:00 PM");
        spoken(two, "mere reminders batao", "pehla wala hata do", "REMINDER_DELETE take tablets|told:every day at 8:00 AM");
        spoken("Boss, you have 1 reminder. Buy milk, eggs, tomorrow at 9:00 AM.", "what are my reminders", "delete that", "REMINDER_DELETE buy milk, eggs|told:tomorrow at 9:00 AM");
        spoken("Boss, you have 1 reminder. Your daily briefing, every day at 7:00 AM.", "what are my reminders", "delete that", "DAILY_BRIEFING off");
        spoken("Boss, you have no reminders. Say: remind me tomorrow at 9 to call Ravi.", "what are my reminders", "delete that", "-");
    }

    @Test public void theReminderThatIsMeant() throws Exception {
        JSONArray all = new JSONArray();
        long at = java.time.LocalDateTime.of(2027, 1, 1, 8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), now = at - 20 * 3_600_000L;
        for (int i = 0; i < 3; i++) all.put(new JSONObject().put("id", "r" + i).put("text", "take tablets").put("at", at + i * 6 * 3_600_000L).put("repeat", "none").put("createdAt", i == 1 ? 30 : 10 + i));
        assertEquals("r0", Reminders.toDelete(all, "take tablets", "", now).getString("id"));
        assertEquals("r1", Reminders.toDelete(all, "take tablets", ThenThat.NEWEST, now).getString("id"));
        assertEquals("r2", Reminders.toDelete(all, "take tablets", "told:tomorrow at 8:00 PM", now).getString("id"));
        assertEquals("r0", Reminders.toDelete(all, "take tablets", "told:some other time", now).getString("id"));
        assertNull(Reminders.toDelete(all, "call amma", ThenThat.NEWEST, now));
    }

    @Test public void money() {
        talk("i spent 200 on lunch", "and 50 on tea", "EXPENSE_ADD 50|tea", "no 40", "EXPENSE_UNDO + EXPENSE_ADD 40|tea", "delete that", "EXPENSE_UNDO");
        talk("200 rupaye lunch pe kharch kiye", "aur 50 chai pe", "EXPENSE_ADD 50|chai");
        talk("200 rupayalu lunch ki kharchu ayyindi", "inka 50 tea ki", "EXPENSE_ADD 50|tea");
        talk("i spent 200 on lunch", "and 5 minutes", "-", "make it 200", "-");
        talk("how much did i spend today", "and this month", "EXPENSE_TOTAL month", "ninna", "EXPENSE_TOTAL yesterday", "pichle hafte", "EXPENSE_TOTAL last week");
    }

    @Test public void volumeAndBrightness() {
        talk("volume 50", "too loud", "VOLUME down", "raise it", "VOLUME up", "make it full", "VOLUME max", "half", "VOLUME_SET 50", "mute it", "VOLUME mute", "unmute it", "VOLUME unmute", "it's fine", "-");
        talk("volume 50", "too bright", "BRIGHTNESS down", "too loud", "VOLUME down");
        talk("brightness 30 karo", "too loud", "VOLUME down", "too dark", "BRIGHTNESS up");
        talk("brightness 30 karo", "badhao", "BRIGHTNESS up", "kam karo", "BRIGHTNESS down", "full karo", "BRIGHTNESS max", "aadha kar do", "BRIGHTNESS set:50", "bahut zyada hai", "BRIGHTNESS down");
        talk("brightness 30 pettu", "penchu", "BRIGHTNESS up", "tagginchu", "BRIGHTNESS down", "chala ekkuva undi", "BRIGHTNESS down", "sagam pettu", "BRIGHTNESS set:50", "lowest", "BRIGHTNESS min");
    }

    @Test public void songsAndApps() {
        talk("play believer", "play it on spotify", "SEARCH spotify|believer", "venakki", "MEDIA previous", "agla", "MEDIA next");
        talk("believer bajao", "isko youtube pe chalao", "SEARCH youtube|believer", "spotify pe bajao", "SEARCH spotify|believer");
        talk("believer pata pettu", "idi youtube lo pettu", "SEARCH youtube|believer");
        talk("play believer", "i like it", "-", "who sang this", "-");
        talk("open instagram", "close it", "CLOSE_APP instagram", "open it again", "OPEN_APP instagram");
        talk("youtube open chey", "close chey", "CLOSE_APP youtube", "malli open chey", "OPEN_APP youtube");
        assertEquals("play believer on spotify", ThenThat.words(VoiceCommand.search("spotify", "believer"), "play believer", "on spotify"));
        assertEquals("on flipkart", ThenThat.words(VoiceCommand.search("flipkart", "shoes"), "search shoes", "on flipkart"));
    }

    @Test public void notesWordsAndFacts() {
        talk("take a note buy a gift for priya", "read it", "READ_NOTES last", "delete it", "CLEAR_NOTES last");
        talk("take a note buy a gift for priya", "change it to buy a watch for priya", "CLEAR_NOTES last! + NOTE |buy a watch for priya");
        talk("note rasuko priya ki gift konali", "adi chaduvu", "READ_NOTES last", "adi teesey", "CLEAR_NOTES last");
        talk("read my notes", "delete the second one", "CLEAR_NOTES 2");
        talk("spell necessary", "what does it mean", "INFO moto14:free|meaning|necessary", "spell it again", "SPELL necessary");
        talk("remember that my car is parked at b2", "forget that", "FORGET my car is parked at b2");
    }

    @Test public void directionsAndQuiet() {
        talk("navigate to charminar", "by bike", "NAVIGATE charminar by bike", "paidal", "NAVIGATE charminar on foot", "how far is it", "MAP_SEARCH dir:charminar on foot", "bus lo", "NAVIGATE charminar by bus", "stop it", "INFO " + StopWay.ID);
        talk("charminar ki daari chupinchu", "entha dooram", "MAP_SEARCH dir:charminar", "entha time padutundi", "MAP_SEARCH dir:charminar");
        talk("turn on do not disturb for 1 hour", "make it 2 hours", "QUIET_FOR dnd|+120", "2 gantalu chey", "QUIET_FOR dnd|+120", "band karo", "DND off");
        talk("set a timer for 5 minutes", "inka entha time undi", "INFO timer_left", "aapeyi", "ALARM_CONTROL timer");
        talk("take a photo", "one more", "AGAIN");
        talk("turn on the torch", "turn it on again", "TORCH on", "band karo", "TORCH off", "phir se on karo", "TORCH on");
    }

    @Test public void daysPlacesAndSubjects() {
        talk("what's on my calendar tomorrow", "and on sunday", "CALENDAR days|2027-01-03|1||".replace("days|2027-01-03", days(3)), "thanks", "-");
        talk("news", "what about sports", "NEWS sports", "and cricket", "NEWS cricket", "and call amma", "-");
        talk("what's the time in london", "new york lo", "WORLD_TIME new york", "dubai lo kuda", "WORLD_TIME dubai", "tokyo", "WORLD_TIME tokyo", "ok", "-", "and call amma", "-");
    }

    /** The calendar reads its days from the real date, so the expected one is worked out the same way. */
    private static String days(int ignored) {
        VoiceCommand v = VoiceCommand.parse("what's on my calendar on 3 january");
        return v.target + "|" + v.message.substring(0, v.message.indexOf('|'));
    }

    @Test public void theWeather() {
        talk("weather", "tomorrow", "WEATHER |tomorrow", "mumbai lo", "WEATHER mumbai|tomorrow", "and call amma", "-", "nice", "-", "what about you", "-");
        VoiceCommand rain = VoiceCommand.parse("will it rain tomorrow");
        List<VoiceCommand> then = ThenThat.sky(rain, "will it rain tomorrow", "on sunday", THURSDAY);
        assertEquals("INFO moto14:sky|on:2027-01-03|1|", words(then));
        then = ThenThat.sky(then.get(0), "on sunday", "vizag lo", THURSDAY);
        assertEquals("INFO moto14:sky|on:2027-01-03|1|vizag", words(then));
        assertEquals("INFO moto14:sky|at:2027-01-03 17-20|1|vizag", words(ThenThat.sky(then.get(0), "vizag lo", "in the evening", THURSDAY)));
        assertNull(ThenThat.sky(VoiceCommand.parse("what time is sunset"), "what time is sunset", "on sunday", THURSDAY));
    }

    @Test public void ownLettersStay() {
        VoiceCommand last = VoiceCommand.parse("షాపింగ్ లిస్ట్ లో పాలు యాడ్ చెయ్యి");
        String t = "పాలు తీసేయి";
        List<VoiceCommand> then = ThenThat.next(last, "", t, VoiceCommand.parse(t), "", THURSDAY);
        assertTrue(then == null || then.get(0).type == VoiceCommand.Type.LIST_REMOVE);
    }

    @Test public void onlyAfterSomething() {
        assertNull(ThenThat.next(null, "", "remove the milk", VoiceCommand.parse("remove the milk"), "", THURSDAY));
        assertNull(ThenThat.next(VoiceCommand.parse("open youtube"), "", "remove the milk", VoiceCommand.parse("remove the milk"), "", THURSDAY));
        assertNull(ThenThat.next(VoiceCommand.parse("set an alarm for 6 am"), "", "", VoiceCommand.parse(""), "", THURSDAY));
    }
}
