package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** Motorola-style helpers: catch me up, remember this, clean dictation. All light: no background work, no network. */
public class RoundFourteenMotoTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    @Test public void catchMeUpPhrases() {
        for (String s : new String[]{"what did i miss", "catch me up", "anything new", "any updates", "what's new", "jarvis what did i miss today", "kya miss hua", "maine kya miss kiya"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.INFO, c.type);
            assertEquals(s, "moto14:catchup", c.target);
        }
    }

    @Test public void catchMeUpGroupsByAppAndPerson() {
        List<String[]> calls = Arrays.asList(new String[]{"Mom", "1", "9:10 AM"}, new String[]{"Ravi", "2", "9:00 AM"}, new String[]{"Mom", "1", "8:00 AM"});
        List<String[]> items = Arrays.asList(new String[]{"WhatsApp", "Ravi", "3"}, new String[]{"WhatsApp", "Family", "1"}, new String[]{"Gmail", "Amazon", "1"});
        String r = Moto14.digest(calls, items, 1);
        assertEquals("Boss, here's what you missed. 3 missed calls, from Mom and Ravi. WhatsApp: 4 messages, from Ravi (3) and Family. "
                + "Gmail: 1 message, from Amazon. I skipped 1 private one, like codes or bank messages.", r);
    }

    @Test public void catchMeUpWithNothingOrNoPermission() {
        assertEquals("", Moto14.digest(new ArrayList<>(), new ArrayList<>(), 0));
        assertEquals("", Moto14.digest(null, new ArrayList<>(), -1));
        String many = Moto14.digest(null, Arrays.asList(new String[]{"A", "x", "1"}, new String[]{"B", "", "2"}, new String[]{"C", "y", "1"},
                new String[]{"D", "z", "1"}, new String[]{"E", "w", "1"}, new String[]{"F", "v", "1"}), 0);
        assertTrue(many, many.contains("B: 2 messages. "));
        assertTrue(many, many.endsWith("And 2 more apps."));
    }

    @Test public void rememberThisPhrases() {
        for (String s : new String[]{"remember this", "remember this screen", "remember what's on the screen", "save this screen", "ye yaad rakho", "yaad rakh lo", "idi gurtu pettuko"})
            assertEquals(s, "moto14:save", p(s).target);
        assertEquals(VoiceCommand.Type.TAP, p("save this").type); // still a tap on Save
        VoiceCommand f = p("what did i save about the hotel");
        assertEquals("moto14:find", f.target);
        assertEquals("hotel", f.message);
        assertEquals("moto14:find", p("show my saved screens").target);
        assertEquals("moto14:forget", p("forget what i saved").target);
        assertFalse("moto14:save".equals(p("remember that my wife's name is priya").target));
    }

    @Test public void rememberThisKeepsNoSecrets() {
        String kept = Moto14.keepable("Hotel Taj, room 304. Your OTP is 482913. Check in 2 PM. Password: hunter2. Card number 4111111111111111");
        assertEquals("Hotel Taj, room 304. Check in 2 PM.", kept);
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 100; i++) big.append("Line ").append(i).append(" of a long page. ");
        assertTrue(Moto14.keepable(big.toString()).length() <= Moto14.LETTERS);
    }

    @Test public void rememberThisFindsTheRightOneAndKeepsFifty() throws Exception {
        List<String[]> all = new ArrayList<>();
        Moto14.add(all, new String[]{"1000", "Chrome", "Hotel Taj, room 304"});
        Moto14.add(all, new String[]{"2000", "Maps", "Parking level 2, pillar B7"});
        Moto14.add(all, new String[]{"3000", "WhatsApp", "Dinner at 8 with Ravi"});
        assertEquals(0, Moto14.find(all, "hotel"));
        assertEquals(1, Moto14.find(all, "where is the parking"));
        assertEquals(2, Moto14.find(all, ""));
        assertEquals(-1, Moto14.find(all, "passport"));
        for (int i = 0; i < 60; i++) Moto14.add(all, new String[]{String.valueOf(i), "App", "note " + i});
        assertEquals(Moto14.MAX, all.size());
        assertEquals("note 59", all.get(all.size() - 1)[2]);

        File f = File.createTempFile("saved", ".tsv");
        Moto14.store(f, all);
        List<String[]> back = Moto14.load(f);
        assertEquals(all.size(), back.size());
        assertEquals("note 59", back.get(back.size() - 1)[2]);
        assertTrue(Files.size(f.toPath()) < 64 * 1024);
        f.delete();
        assertTrue(Moto14.findAnswer(new ArrayList<>(), "", 0).startsWith("Boss, you haven't saved any screens"));
    }

    @Test public void dictationDropsStuttersAndCorrections() {
        assertEquals("meet at 6", Moto14.dictation("meet at 5 no 6"));
        assertEquals("see you at 6 pm", Moto14.dictation("see you at 5 pm no 6 pm"));
        assertEquals("i will be there tuesday", Moto14.dictation("i i will be there monday sorry tuesday"));
        assertEquals("call me in the evening", Moto14.dictation("call me in the morning i mean evening"));
        assertEquals("i'm on my way", Moto14.dictation("i'm late scratch that i'm on my way"));
        assertEquals("send 600 rupees", Moto14.dictation("send 500 no wait 600 rupees"));
        // Ordinary words stay.
        assertEquals("no problem", Moto14.dictation("no problem"));
        assertEquals("i know that that is true", Moto14.dictation("i know that that is true"));
        assertEquals("bye bye see you at 5 no worries", Moto14.dictation("bye bye see you at 5 no worries"));
        assertEquals("very very good", Moto14.dictation("very very good"));
        // Twice changes nothing.
        String once = Moto14.dictation("the the meeting is at 4 sorry 5");
        assertEquals(once, Moto14.dictation(once));
    }

    @Test public void nextMoveLooksAtTheScreen() {
        for (String s : new String[]{"what can i do here", "what should i do next", "suggest next steps", "what can i do on this screen", "ab kya karu", "ippudu emi cheyali"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.SCREEN_LOOK, c.type);
            assertEquals(s, Moto14.NEXT_MOVE_ASK, c.target);
        }
        assertEquals(VoiceCommand.Type.READ_SCREEN, p("what is on the screen").type);
    }

    @Test public void musicForAMood() {
        String[][] cases = {{"play something relaxing", "relaxing music"}, {"play something for my workout", "workout music"}, {"play sad songs", "sad music"},
                {"i'm feeling sad play something", "sad music"}, {"i am tired play some music", "relaxing music"}, {"play some focus music", "focus music"}};
        for (String[] c : cases) {
            VoiceCommand v = p(c[0]);
            assertEquals(c[0], VoiceCommand.Type.SEARCH, v.type);
            assertEquals(c[0], c[1], v.message);
        }
        assertEquals("arijit", p("play arijit songs").message); // a singer stays a singer
    }

    @Test public void everydayWordingsAnsweredOnThePhone() { // no trip to the AI for these
        VoiceCommand g = p("search google for best phones under 20000");
        assertEquals("google", g.target);
        assertEquals("best phones under 20000", g.message);
        assertEquals(VoiceCommand.Type.WEATHER, p("do i need an umbrella").type);
        assertEquals("tomorrow", p("do i need an umbrella tomorrow").message);
        assertEquals("subscribe", p("subscribe to this channel").target);
        assertEquals("speaker_on", p("speaker on karo").target);
        assertEquals("speaker_off", p("speaker band karo").target);
        // "... band karo" for things that are not apps
        assertEquals("end", p("phone band karo").target);
        assertEquals("pause", p("reel band karo").target);
        assertEquals("skip", p("ad band karo").target);
        assertEquals(VoiceCommand.Type.RINGER, p("ringtone band karo").type);
        assertEquals("hide_keyboard", p("keyboard band karo").target);
        assertEquals("battery saver", p("power saving band karo").target);
        assertEquals(VoiceCommand.Type.CLOSE_APP, p("instagram band karo").type);
        assertEquals("last_app", p("open the last app").target);
        assertEquals(VoiceCommand.Type.OPEN_APP, p("take me to the play store").type); // not directions to a shop
        VoiceCommand i = p("install the hotstar app");
        assertEquals("play store", i.target);
        assertEquals("hotstar", i.message);
        assertEquals(VoiceCommand.Type.TAP, p("download this photo").type);
        assertFalse("play store".equals(p("download this app").target));
        assertEquals(VoiceCommand.Type.NOTIFICATIONS, p("expand notifications").type);
        assertEquals(VoiceCommand.Type.READ_NOTIFICATIONS, p("show notifications").type);
    }

    @Test public void everydayHindiAndTeluguAnsweredOnThePhone() {
        String[][] cases = {
                {"screen ki roshni badhao", "BRIGHTNESS", "up", ""}, {"video record karo", "VIDEO", null, null}, {"mere reminders batao", "REMINDER_LIST", null, null},
                {"aaj meri meetings kya hai", "CALENDAR", "today", null}, {"last call wapas karo", "CALL_BACK", null, null}, {"kisne call kiya tha", "MISSED_CALLS", null, null},
                {"ravi ka message padho", "MESSAGES_FROM", "ravi", null}, {"ravi ko bolo main late hoon", "SEND_MESSAGE", "ravi", "main late hoon"},
                {"ravi ko location bhejo", "OPEN_CHAT", "ravi", "location"}, {"peeche jao", "BACK", null, null}, {"home pe jao", "HOME", null, null},
                {"neeche scroll karo", "SCROLL", "down", null}, {"upar scroll karo", "SCROLL", "up", null}, {"100 ka 18 percent kitna hai", "CALCULATE", null, "18 percent of 100"},
                {"paas mein petrol pump dikhao", "MAP_SEARCH", "petrol pump", null}, {"airport ke liye uber book karo", "RIDE", "uber", "airport"},
                {"google pe search karo best phones", "SEARCH", "google", "best phones"}, {"meri notes padho", "READ_NOTES", null, null},
                {"maine lunch pe 200 kharch kiye", "EXPENSE_ADD", "200", "lunch"}, {"aaj kitna kharch hua", "EXPENSE_TOTAL", "today", null},
                {"brightness thaggincu", "BRIGHTNESS", "down", null}, {"volume thaggincu", "VOLUME", "down", null},
                {"time enta ayindi", "TIME", null, null}, {"repu weather ela untundi", "WEATHER", null, "tomorrow"}, {"evaru call chesaru", "MISSED_CALLS", null, null},
                {"ravi message chaduvu", "MESSAGES_FROM", "ravi", null}, {"google lo search cheyi best phones", "SEARCH", "google", "best phones"},
                {"hyderabad ki daari chupinchu", "NAVIGATE", "hyderabad", null}, {"reminder pettu 5 nimishallo neellu thagali", "REMINDER", "+300", "neellu thagali"},
                {"naa reminders chupinchu", "REMINDER_LIST", null, null}, {"note rasko paalu konali", "NOTE", null, "paalu konali"}};
        for (String[] c : cases) {
            VoiceCommand v = p(c[0]);
            assertEquals(c[0], c[1], v.type.name());
            if (c[2] != null) assertEquals(c[0], c[2], v.target);
            if (c[3] != null && !c[3].isEmpty()) assertEquals(c[0], c[3], v.message);
        }
    }

    @Test public void summarizeMessages() {
        VoiceCommand c = p("summarize my whatsapp chat with ravi");
        assertEquals(VoiceCommand.Type.MESSAGES_FROM, c.type);
        assertEquals("ravi", c.target);
        assertEquals("moto14:catchup", p("summarize my notifications").target);
    }

    @Test public void dictationReachesTheMessage() {
        assertEquals("meet at 6", p("send a message to ravi saying meet at 5 no 6").message);
        assertEquals("im on my way", p("whatsapp ravi im late scratch that im on my way").message);
        assertEquals("i will be there at 6", p("type i i will be there at 5 no 6").message);
    }

    @Test public void typeWithTheBoxNamedFirst() {
        for (String s : new String[]{"type in the search box hotels near me", "search box mein hotels near me type karo", "type hotels near me in the search box"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.TYPE_IN, c.type);
            assertEquals(s, "search", c.target);
            assertEquals(s, "hotels near me", c.message);
        }
    }

    @Test public void teachingStartsInPlainWords() {
        for (String s : new String[] {"let me teach you something", "learn this", "teach you a new command", "i want to teach you a new command", "learn something new"}) {
            Lessons.Talk t = Lessons.talk(s);
            assertTrue(s, t != null && t.ask == Lessons.Ask.TEACH && t.about.isEmpty());
        }
        // Not a lesson: an ordinary question, and the app's own "what have you learned".
        assertEquals(null, Lessons.talk("let me teach you how to cook"));
        assertEquals(null, Lessons.talk("what have you learned"));
    }

    @Test public void aNicknameIsTaughtNotSavedAsARoutine() {
        for (String s : new String[] {"when i say bro i mean ravi", "when i say bro it means ravi"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, VoiceCommand.Type.TEACH, c.type);
            assertEquals(s, "bro", c.target);
            assertEquals(s, "ravi", c.message);
        }
        assertEquals(VoiceCommand.Type.ROUTINE_SAVE, VoiceCommand.parse("when i say good night turn on do not disturb and set an alarm for 6 am").type);
    }

    @Test public void whatWasCopiedIsSentNotAScreenshot() {
        // Copied a minute ago: that text goes; asked for a copy with nothing fresh: "" (asks to copy first); else a screenshot.
        assertEquals("https://example.com/x", ScreenGestures.copiedText(false, "https://example.com/x", 60_000));
        assertEquals(null, ScreenGestures.copiedText(false, "https://example.com/x", 5 * 60_000));
        assertEquals("", ScreenGestures.copiedText(true, null, 0));
        assertEquals(null, ScreenGestures.copiedText(false, null, 0));
        for (String s : new String[] {"send the copied text to ravi", "send the copied link to ravi on whatsapp", "paste it in whatsapp to ravi",
                "paste it to ravi", "send what i copied to ravi", "share what you copied with ravi"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertEquals(s, VoiceCommand.Type.SHARE_SCREEN, c.type);
            assertEquals(s, "ravi", c.target);
        }
        assertEquals("paste:search", VoiceCommand.parse("paste it in the search bar").target);
    }

    @Test public void tappingByVoiceInHindiAndTelugu() {
        String[][] cases = {
                {"like pe click karo", "TAP", "like"}, {"subscribe button dabao", "TAP", "subscribe"}, {"next button pe tap karo", "TAP", "next"},
                {"search meeda tap cheyi", "TAP", "search"}, {"ok pe click karo", "TAP", "ok"}, {"ok button dabao", "TAP", "ok"},
                {"ok meeda click cheyi", "TAP", "ok"}, {"dislike this video", "TAP", "dislike"}, {"yeh video dislike karo", "TAP", "dislike"},
                {"pehla video chalao", "PLAY_ITEM", "1"}, {"doosri chat kholo", "PLAY_ITEM", "2"}, {"rendo video open cheyi", "PLAY_ITEM", "2"},
                {"pehla gaana chalao", "PLAY_ITEM", "1"},
        };
        for (String[] c : cases) {
            VoiceCommand v = VoiceCommand.parse(c[0]);
            assertEquals(c[0], c[1], v.type.name());
            assertEquals(c[0], c[2], v.target);
        }
        // A polite "ok" before a command stays polite.
        assertEquals(VoiceCommand.Type.TORCH, VoiceCommand.parse("ok turn on the torch").type);
    }

    @Test public void agentModeAsksForTheJob() {
        for (String s : new String[] {"start agent mode", "agent mode on", "turn on agent mode", "agent mode", "jarvis start the agent", "agent mode chalu karo", "agent mode start cheyi"})
            assertTrue(s, AgentRules.startsMode(s));
        for (String s : new String[] {"agent order milk on blinkit", "agent mode open youtube and play the first video", "order milk on blinkit", "open settings"})
            assertFalse(s, AgentRules.startsMode(s));
    }

    @Test public void countsSaidOtherWays() {
        assertEquals(Arrays.asList("next song", "next song", "next song"), VoiceCommand.stepTexts("skip 3 songs"));
        assertEquals(Arrays.asList("peeche jao", "peeche jao"), VoiceCommand.stepTexts("do baar peeche jao"));
        assertEquals(Arrays.asList("volume up", "volume up", "volume up"), VoiceCommand.stepTexts("volume up teen baar"));
        assertTrue(VoiceCommand.stepTexts("call ravi do baar").isEmpty()); // only harmless steps repeat
        assertEquals("skip this song", ScreenControl.repeatSaidOtherwise("skip this song"));
    }

    @Test public void hindiMessagesAndAppsAnsweredOnThePhone() {
        String[][] cases = {
                {"ravi ko whatsapp karo ki main aa raha hoon", "SEND_MESSAGE", "ravi", "main aa raha hoon"},
                {"ravi ko whatsapp pe message karo ki main late hoon", "SEND_MESSAGE", "ravi", "main late hoon"},
                {"ravi ko hello bhejo", "SEND_MESSAGE", "ravi", "hello"},
                {"amma ko good morning bhej do", "SEND_MESSAGE", "amma", "good morning"},
                {"sab apps band karo", "PHONE_ACTION", "close_all", ""},
                {"recent apps dikhao", "RECENTS", "", ""},
                {"screenshot teesko", "SCREENSHOT", "", ""},
                {"ravi ki whatsapp lo nenu late ani cheppu", "SEND_MESSAGE", "ravi", "nenu late"},
        };
        for (String[] c : cases) {
            VoiceCommand v = VoiceCommand.parse(c[0]);
            assertEquals(c[0], c[1], v.type.name());
            assertEquals(c[0], c[2], v.target);
            assertEquals(c[0], c[3], v.message);
        }
        // Money, photos and a bare "message" are never sent as message words.
        assertFalse(VoiceCommand.parse("ravi ko 500 rupaye bhejo").type == VoiceCommand.Type.SEND_MESSAGE);
        assertFalse(VoiceCommand.parse("ravi ko photo bhejo").type == VoiceCommand.Type.SEND_MESSAGE);
        assertEquals("", VoiceCommand.parse("amma ko whatsapp message bhejo").message);
    }

    @Test public void screenTimeDownloadsAndReplies() {
        assertEquals("screen_time", VoiceCommand.parse("show my screen time").target);
        assertEquals("screen_time", VoiceCommand.parse("how much time did i spend on my phone today").target);
        assertEquals("downloads", VoiceCommand.parse("open my last downloaded file").target);
        VoiceCommand r = VoiceCommand.parse("reply to the last message saying i'm busy");
        assertEquals(VoiceCommand.Type.REPLY, r.type);
        assertEquals("i'm busy", r.message);
    }

    @Test public void aPlaceInsideAnApp() {
        java.util.function.Predicate<String> isApp = w -> Arrays.asList("youtube", "whatsapp", "instagram", "settings", "spotify").contains(w);
        assertEquals(Arrays.asList("youtube", "shorts"), Arrays.asList(AppPlaces.split("youtube shorts", isApp)));
        assertEquals(Arrays.asList("whatsapp", "status"), Arrays.asList(AppPlaces.split("whatsapp status", isApp)));
        assertEquals(Arrays.asList("whatsapp", "groups"), Arrays.asList(AppPlaces.split("my whatsapp groups", isApp)));
        assertEquals(Arrays.asList("spotify", "liked songs"), Arrays.asList(AppPlaces.split("spotify liked songs", isApp)));
        // Never a step that does something, never a number, never a long sentence, never no app.
        assertEquals(null, AppPlaces.split("whatsapp pay", isApp));
        assertEquals(null, AppPlaces.split("whatsapp delete chat", isApp));
        assertEquals(null, AppPlaces.split("youtube video 2", isApp));
        assertEquals(null, AppPlaces.split("whatsapp and send hi to ravi now", isApp));
        assertEquals(null, AppPlaces.split("random words here", isApp));
        assertEquals(null, AppPlaces.split("youtube", isApp));
        assertEquals("app info for whatsapp", VoiceCommand.parse("whatsapp app info").target);
    }

    @Test public void scamCheckReplyIdeasAndExplainLookAtTheScreen() {
        String[][] cases = {
            {"is this a scam", Moto14.SCAM_ASK}, {"is this message real", Moto14.SCAM_ASK},
            {"is this link safe", Moto14.SCAM_ASK}, {"ye message fraud hai kya", Moto14.SCAM_ASK},
            {"idi scam aa", Moto14.SCAM_ASK},
            {"what should i reply", Moto14.REPLY_IDEAS_ASK}, {"suggest a reply", Moto14.REPLY_IDEAS_ASK},
            {"kya jawab du", Moto14.REPLY_IDEAS_ASK},
            {"what does this mean", Moto14.EXPLAIN_ASK}, {"explain this", Moto14.EXPLAIN_ASK},
            {"iska matlab kya hai", Moto14.EXPLAIN_ASK},
        };
        for (String[] k : cases) {
            VoiceCommand c = p(k[0]);
            assertEquals(k[0], VoiceCommand.Type.SCREEN_LOOK, c.type);
            assertEquals(k[0], k[1], c.target);
        }
        assertEquals(VoiceCommand.Type.REPLY, p("reply saying i am on the way").type);
    }

    @Test public void moreEverydayWordings() {
        VoiceCommand c = p("ravi ko ek message bhejo");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("ravi", c.target);
        assertEquals("", c.message);
        c = p("papa ko whatsapp karo");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("papa", c.target);
        assertEquals("hello", p("ravi ko hello bhejo").message);
        assertEquals(VoiceCommand.Type.READ_SCREEN, p("read this out").type);
        assertEquals(VoiceCommand.Type.READ_SCREEN, p("read it out loud to me").type);
        assertEquals(VoiceCommand.Type.OPEN_SCREEN, p("qr code scan karo").type);
        assertEquals(VoiceCommand.Type.OPEN_SCREEN, p("qr scan cheyi").type);
        assertEquals("play", p("video chalu karo").target);
        assertEquals(VoiceCommand.Type.MEDIA, p("gaana shuru karo").type);
        assertEquals(VoiceCommand.Type.PLAY_ITEM, p("video play cheyi").type);
        for (String s : new String[]{"meri last photo dikhao", "show the last photo", "last photo dikhao"})
            assertEquals(s, "gallery", p(s).target);
    }

    @Test public void whoIsCallingSaysTheRingingCaller() {
        for (String s : new String[]{"who is calling", "who's calling me", "kaun call kar raha hai", "kiska call hai", "evaru call chestunnaru"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.INFO, c.type);
            assertEquals(s, "moto14:caller", c.target);
        }
        assertEquals(VoiceCommand.Type.MISSED_CALLS, p("who called me").type);
        assertEquals("Boss, Ravi is calling. Say: answer the call, or reject the call.", Moto14.callerWords("Ravi"));
        assertTrue(Moto14.callerWords(null).startsWith("Boss, no call is ringing"));
    }

    @Test public void whatWasCopiedIsCalledOrSearched() {
        VoiceCommand c = ScreenGestures.useCopied(p("call it"), "+91 98765 43210");
        assertEquals(VoiceCommand.Type.CALL, c.type);
        assertEquals("+919876543210", c.target);
        assertEquals("it", ScreenGestures.useCopied(p("call it"), "see you at the hotel").target); // not a number: unchanged
        assertEquals("it", ScreenGestures.useCopied(p("call it"), null).target);
        assertEquals("this number", ScreenGestures.useCopied(new VoiceCommand(VoiceCommand.Type.CALL, "this number"), "98765 43210").target); // the screen's number
        c = ScreenGestures.useCopied(p("open it in maps"), "MG Road, Bengaluru");
        assertEquals(VoiceCommand.Type.SEARCH, c.type);
        assertEquals("MG Road, Bengaluru", c.message);
        assertEquals("hotel taj", ScreenGestures.useCopied(p("search it on google"), "hotel taj").message);
        assertEquals("hotel taj", ScreenGestures.useCopied(p("search the copied text"), "hotel taj").message);
        assertEquals("ravi", ScreenGestures.useCopied(p("call ravi"), "98765 43210").target);
        assertEquals("cricket score", ScreenGestures.useCopied(p("search cricket score on google"), "x").message);
    }

    @Test public void factsAndRoutinesTaughtInHindiAndTelugu() {
        String[][] facts = {
            {"yaad rakho ki meri gaadi level 2 pe hai", "meri gaadi level 2 pe hai"},
            {"yaad rakhna ravi ka birthday 5 march hai", "ravi ka birthday 5 march hai"},
            {"gurtupettuko naa car level 2 lo undi", "naa car level 2 lo undi"},
            {"naa car level 2 lo undi ani gurtupettuko", "naa car level 2 lo undi"},
            {"remember ravi's birthday is 5th march", "ravi's birthday is 5th march"},
        };
        for (String[] f : facts) {
            VoiceCommand c = p(f[0]);
            assertEquals(f[0], VoiceCommand.Type.REMEMBER, c.type);
            assertEquals(f[0], f[1], c.message);
        }
        for (String s : new String[]{"yaad rakho", "ye yaad rakho", "idi gurtu pettuko", "remember this"})
            assertEquals(s, "moto14:save", p(s).target);
        VoiceCommand r = p("jab main good night bolu to wifi band karo");
        assertEquals(VoiceCommand.Type.ROUTINE_SAVE, r.type);
        assertEquals("good night", r.target);
        assertEquals("wifi band karo", r.message);
        r = p("nenu good night ante wifi off cheyi");
        assertEquals(VoiceCommand.Type.ROUTINE_SAVE, r.type);
        assertEquals("good night", r.target);
        assertEquals("when i say bye, lock the phone", Hindi14.routineWords("jab main bye bolu to lock the phone"));
        assertEquals("nenu chala bore ga undi", Hindi14.routineWords("nenu chala bore ga undi"));
    }

    @Test public void videoFromTheStartAndComments() {
        for (String s : new String[]{"restart the video", "play it from the beginning", "play this video again from the start", "video shuru se chalao", "video modati nunchi play cheyi"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.MEDIA, c.type);
            assertEquals(s, "restart", c.target);
        }
        assertEquals(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, MediaKeys.keyCode("restart"));
        assertEquals(java.util.Collections.singletonList("com.google.android.youtube"),
                MediaKeys.targets(new java.util.ArrayList<>(), new java.util.ArrayList<>(), java.util.Arrays.asList("com.google.android.youtube", "x"), "restart"));
        for (String s : new String[]{"open comments", "show me the comments", "comments kholo"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.TAP, c.type);
            assertEquals(s, "comments", c.target);
        }
        assertEquals("previous", p("replay").target);
    }

    @Test public void chatWordingsThatWereMisread() {
        for (String s : new String[]{"reply to this message", "reply to the message"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.REPLY, c.type);
            assertEquals(s, "", c.message); // asks what to say; never sends the word "message"
        }
        for (String s : new String[]{"send my last photo to ravi", "share my last photo with ravi", "send the last screenshot to ravi"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.OPEN_CHAT, c.type); // the chat with the photo picker, not the words as a text
            assertEquals(s, "ravi", c.target);
            assertEquals(s, "photo", c.message);
        }
        VoiceCommand loc = p("send ravi my location");
        assertEquals(VoiceCommand.Type.OPEN_CHAT, loc.type);
        assertEquals("location", loc.message);
        for (String s : new String[]{"read the last message from ravi", "read ravi's last message"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.MESSAGES_FROM, c.type);
            assertEquals(s, "ravi", c.target);
        }
    }

    @Test public void alarmsAndLoudness() {
        assertEquals("all", p("cancel my alarms").target); // the Clock app asks before deleting them
        assertEquals("all", p("delete all my alarms").target);
        assertEquals("up", p("too quiet").target);
        assertEquals("up", p("it's too low").target);
        assertEquals("down", p("lower it").target);
    }

    @Test public void loudnessStorageAndCopyingInHindi() {
        assertEquals("up", p("awaaz bahut kam hai").target);
        assertEquals("down", p("awaaz bahut zyada hai").target);
        for (String s : new String[]{"storage full hai", "phone full ho gaya"}) assertEquals(s, VoiceCommand.Type.SETTINGS, p(s).type); // not a call
        assertEquals(VoiceCommand.Type.SCREEN_LOOK, p("ye kya hai").type);
        assertEquals(VoiceCommand.Type.SCREEN_LOOK, p("idi enti").type);
        assertEquals("link", p("link copy karo").target);
        assertEquals("number", p("number copy cheyi").target);
        assertEquals(VoiceCommand.Type.TEXT_EDIT, p("isko copy karo").type);
    }

    @Test public void phoneSentencesInHindiAreNotCalls() {
        String[][] cases = {
            {"phone garam ho raha hai", "INFO"}, {"phone kahan hai", "FIND_PHONE"}, {"phone dhundo", "FIND_PHONE"},
            {"naa phone ekkada undi", "FIND_PHONE"}, {"phone restart karo", "PHONE_ACTION"}, {"phone ka volume badhao", "VOLUME"},
            {"phone ki awaaz kam karo", "VOLUME"}, {"phone charge ho gaya kya", "BATTERY"},
            {"phone band karo", "CALL_CONTROL"}, {"phone lock karo", "LOCK"}, {"phone ravi", "CALL"},
        };
        for (String[] k : cases) assertEquals(k[0], k[1], p(k[0]).type.name());
    }

    @Test public void callsAnsweredAndAskedAboutInHindiAndTelugu() {
        for (String s : new String[]{"phone uthao", "call uthao", "call utha lo", "call ethu"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.CALL_CONTROL, c.type);
            assertEquals(s, "answer", c.target);
        }
        for (String s : new String[]{"call kisne kiya tha", "koi call aaya tha"}) assertEquals(s, VoiceCommand.Type.MISSED_CALLS, p(s).type);
        for (String s : new String[]{"message aaya kya", "koi message aaya", "whatsapp pe kya aaya"}) assertEquals(s, "moto14:catchup", p(s).target);
        assertEquals("speaker_on", p("speaker pe daalo").target);
        // After "Ravi is calling. Answer or reject?"
        for (String s : new String[]{"uthao", "haan utha lo", "ethu"}) assertEquals(s, "answer", ListenPolicy.callReply(s));
        for (String s : new String[]{"kaat do", "baad mein", "abhi nahi", "vaddu", "cut karo"}) assertEquals(s, "reject", ListenPolicy.callReply(s));
    }

    @Test public void powerSavingAndFreeingSpace() {
        VoiceCommand c = p("turn on power saving");
        assertEquals(VoiceCommand.Type.TOGGLE, c.type);
        assertEquals("on", c.message);
        assertEquals("off", p("turn off power saving").message);
        for (String s : new String[]{"free up space", "my phone is full", "clean up storage on my phone"}) {
            VoiceCommand v = p(s);
            assertEquals(s, VoiceCommand.Type.SETTINGS, v.type);
            assertEquals(s, "storage", v.target);
        }
    }

    @Test public void tomorrowsDateAndEverydayHindi() {
        for (String s : new String[]{"what date is tomorrow", "what day is it tomorrow", "kal kaunsa din hai", "kal ki date kya hai", "repu e roju"}) {
            VoiceCommand c = p(s);
            assertEquals(s, "extra12:dateon", c.target);
            assertEquals(s, "+1", c.message);
        }
        assertEquals("+2", p("parso kya date hai").message);
        assertEquals("+2", p("ellundi date enti").message);
        java.time.LocalDate mon = java.time.LocalDate.of(2026, 12, 14);
        assertEquals("Tomorrow is Tuesday, 15 December, Boss.", Extra12.dateOn("+1", mon));
        assertEquals("The day after tomorrow is Friday, 1 January 2027, Boss.", Extra12.dateOn("+2", java.time.LocalDate.of(2026, 12, 30)));
        // "kal kya din tha" is yesterday, which the date maths doesn't answer.
        assertEquals(VoiceCommand.Type.UNKNOWN, p("kal kya din tha").type);
        assertEquals("play", p("koi accha gaana chalao").target);
        assertEquals(VoiceCommand.Type.NEWS, p("aaj ki khabar").type);
        assertEquals(VoiceCommand.Type.NEWS, p("khabar sunao").type);
        assertEquals("wifi", p("wifi connect karo").target);
        assertEquals("bluetooth", p("bluetooth se connect karo").target);
    }

    @Test public void cameraQuietTimeAndPhotosInHindi() {
        assertEquals("photo", p("ek photo lo").target);
        assertEquals("photo", p("photo kheecho").target);
        assertEquals("selfie", p("selfie le lo").target);
        assertEquals("screen_record", p("screen record karo").target);
        VoiceCommand q = p("1 ghante ke liye silent karo");
        assertEquals(VoiceCommand.Type.QUIET_FOR, q.type);
        assertEquals("+60", q.message);
        assertEquals("+30", p("30 minute ke liye phone silent karo").message);
        assertEquals("dnd", p("1 ghante ke liye dnd on karo").target);
        VoiceCommand ph = p("ravi ko photo bhejo");
        assertEquals(VoiceCommand.Type.OPEN_CHAT, ph.type);
        assertEquals("photo", ph.message);
        // Money is never sent by voice.
        assertEquals(VoiceCommand.Type.UNKNOWN, p("ravi ko paise bhejo").type);
    }

    @Test public void whatJarvisRemembersAskedEveryWay() {
        for (String s : new String[]{"what did i ask you to remember", "what did you remember", "what have i taught you",
                "tumhe kya yaad hai", "tumhe mere baare mein kya yaad hai", "maine kya yaad rakhne ko kaha tha", "neeku emi gurtundi"}) {
            assertEquals(s, VoiceCommand.Type.READ_MEMORY, p(s).type);
        }
    }

    @Test public void searchInsideAnAppInHindi() {
        VoiceCommand a = p("amazon pe shoes dhundo");
        assertEquals("amazon", a.target);
        assertEquals("shoes", a.message);
        assertEquals("flipkart", p("flipkart pe iphone search karo").target);
        assertEquals("petrol pump", p("maps mein petrol pump dhundo").message);
        assertEquals("play store", p("play store pe whatsapp dhundo").target);
        VoiceCommand t = p("instagram lo virat search cheyi");
        assertEquals("instagram", t.target);
        assertEquals("virat", t.message);
        assertEquals("amazon", p("amazon lo shoes vethuku").target);
    }

    @Test public void howLongToGetThereInHindiAndTelugu() {
        assertEquals("dir:office", p("office jaane mein kitna time lagega").target);
        for (String s : new String[]{"ghar kitni door hai", "ghar pahunchne mein kitna time lagega", "intiki entha time"}) assertEquals(s, "dir:home", p(s).target);
        assertEquals("dir:hyderabad", p("hyderabad kitni door hai").target);
        // "How far is it now" has no place, so it isn't sent to the map.
        for (String s : new String[]{"ye kitna door hai", "abhi kitna door hai", "wo kitni door hai"}) assertEquals(s, VoiceCommand.Type.UNKNOWN, p(s).type);
    }

    @Test public void pauseLikeAndShareInHindiAndTelugu() {
        for (String s : new String[]{"pause karo", "video pause karo", "pause cheyi"}) assertEquals(s, "pause", p(s).target);
        for (String s : new String[]{"play karo", "resume karo", "play cheyi"}) assertEquals(s, "play", p(s).target);
        assertEquals("next", p("skip karo").target);
        for (String[] x : new String[][]{{"like karo", "like"}, {"is video ko like karo", "like"}, {"subscribe karo", "subscribe"},
                {"share karo", "share"}, {"video save karo", "save"}, {"full screen karo", "full screen"}, {"like", "like"}, {"subscribe", "subscribe"}}) {
            VoiceCommand c = p(x[0]);
            assertEquals(x[0], VoiceCommand.Type.TAP, c.type);
            assertEquals(x[0], x[1], c.target);
        }
    }

    @Test public void chatStepsInHindiAndTelugu() {
        // "Reply karo" used to reply with the word "karo".
        for (String s : new String[]{"reply karo", "reply cheyi"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.REPLY, c.type);
            assertEquals(s, "", c.message);
        }
        assertEquals("main aa raha hu", p("reply karo ki main aa raha hu").message);
        assertEquals("ok", p("jawab do ok").message);
        for (String s : new String[]{"send karo", "bhej do", "pampu"}) assertEquals(s, "send", p(s).target);
        // "Copy karo" used to copy the word "karo".
        assertEquals("copy", p("copy karo").target);
        assertEquals("paste", p("paste karo").target);
        assertEquals("select_all", p("sab select karo").target);
        VoiceCommand chat = p("ravi ki chat kholo");
        assertEquals(VoiceCommand.Type.OPEN_CHAT, chat.type);
        assertEquals("ravi", chat.target);
        assertEquals("voice", p("ravi ko voice message bhejo").message);
    }

    @Test public void aCallWithNoNameAsksWho() {
        // "Make a call" used to add a calendar event called "Call".
        for (String s : new String[]{"make a call", "i want to make a call", "call", "call karo", "call lagao"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.CALL, c.type);
            assertTrue(s, PeopleActions.noOneNamed(c.target));
        }
        assertFalse(PeopleActions.noOneNamed(p("call amma").target));
        assertFalse(PeopleActions.noOneNamed(p("amma ko call karo").target));
    }

    @Test public void quietAgainThemeAndCallsInHindi() {
        for (String s : new String[]{"chup karo", "chup ho jao", "matladaku"}) assertEquals(s, VoiceCommand.Type.CANCEL, p(s).type);
        for (String s : new String[]{"dobara karo", "phir se karo", "malli cheyi"}) assertEquals(s, VoiceCommand.Type.AGAIN, p(s).type);
        assertEquals("on", p("night mode on karo").message);
        assertEquals("off", p("light mode on karo").message);
        assertEquals("off", p("turn on light mode").message);
        for (String s : new String[]{"amma ki call karo", "amma ku call cheyi"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.CALL, c.type);
            assertEquals(s, "amma", c.target);
        }
    }

    @Test public void aBitBrighterOrLouder() {
        assertEquals("up", p("make the screen a bit brighter").target);
        assertEquals("down", p("make the screen a little darker").target);
        assertEquals(VoiceCommand.Type.BRIGHTNESS, p("increase brightness a little").type);
        VoiceCommand v = p("make it a bit louder");
        assertEquals(VoiceCommand.Type.VOLUME, v.type);
        assertEquals("up", v.target);
    }

    @Test public void teluguRemindersWeatherAndLocation() {
        for (String s : new String[]{"naaku gurtu cheyi 5 ki", "naaku 5 ki gurtu cheyi"}) {
            VoiceCommand c = p(s);
            assertEquals(s, VoiceCommand.Type.REMINDER, c.type);
            assertEquals(s, "05:00", c.target);
        }
        assertEquals("amma ki call cheyali", p("5 ki gurtu cheyi amma ki call cheyali ani").message);
        assertEquals("medicine veskovali", p("5 ki medicine veskovali ani gurtu cheyi").message);
        assertEquals("tomorrow", p("repu varsham padutunda").message);
        assertEquals("tomorrow", p("repu weather ela undi").message);
        // "ee roju" (today) used to be looked up as a place.
        assertEquals("", p("ee roju weather").target);
        VoiceCommand loc = p("naa location pampu ravi ki");
        assertEquals(VoiceCommand.Type.OPEN_CHAT, loc.type);
        assertEquals("location", loc.message);
    }

    @Test public void aPlainReminderAfterAWhile() {
        for (String[] x : new String[][]{{"remind me in 10 minutes", "+600"}, {"remind me in an hour", "+3600"}, {"remind me after 2 hours", "+7200"},
                {"10 minute baad yaad dilana", "+600"}, {"2 ghante baad yaad dilana", "+7200"}, {"5 baje yaad dilana", "05:00"}, {"yaad dila dena 5 baje", "05:00"}}) {
            VoiceCommand c = p(x[0]);
            assertEquals(x[0], VoiceCommand.Type.REMINDER, c.type);
            assertEquals(x[0], x[1], c.target);
            assertEquals(x[0], Reminders.NO_TASK, c.message);
        }
        assertEquals("drink water", p("remind me in 10 minutes to drink water").message);
    }

    @Test public void repeatingAlarms() {
        for (String[] x : new String[][]{{"set an alarm for 6 every day", "06:00", "daily"}, {"set a weekday alarm for 7 am", "07:00", "weekdays"},
                {"set an alarm for 6:30 am on weekdays", "06:30", "weekdays"}, {"alarm at 9 on weekends", "09:00", "weekends"},
                {"wake me up at 6 every day", "06:00", "daily"}, {"har roz 6 baje alarm lagao", "06:00", "daily"}, {"roju 6 ki alarm pettu", "06:00", "daily"}}) {
            VoiceCommand c = p(x[0]);
            assertEquals(x[0], VoiceCommand.Type.ALARM, c.type);
            assertEquals(x[0], x[1], c.target);
            assertEquals(x[0], x[2], c.message);
        }
        assertEquals("", p("set an alarm for 6").message);
        assertEquals(" every day", PhoneActions.repeatWords("daily"));
        assertEquals("", PhoneActions.repeatWords(""));
    }

    @Test public void hindiRulesThatCanStartWithAnyWordStillMatch() {
        // These rules are skipped unless the sentence has their key word; the key words must not lose a match.
        assertEquals("hyderabad", p("hyderabad ki daari chupinchu").target);
        assertEquals("ravi", p("ravi ko bolo main late hoon").target);
        assertEquals("open chat with ravi", Hindi14.rewrite("ravi ki chat kholo"));
        assertEquals("call amma", Hindi14.rewrite("amma ki call karo"));
        assertEquals("how far is hyderabad", Hindi14.rewrite("hyderabad kitni door hai"));
    }

    @Test public void quickQuestionsAboutThePhone() {
        for (String[] x : new String[][]{{"am i on wifi", "net"}, {"is my data on", "net"}, {"is the internet working", "net"}, {"net chal raha hai kya", "net"},
                {"net unda", "net"}, {"how much ram is free", "ram"}, {"ram kitni free hai", "ram"}, {"what android version is this", "version"},
                {"which phone is this", "model"}, {"ye kaunsa phone hai", "model"}}) {
            VoiceCommand c = p(x[0]);
            assertEquals(x[0], "moto14:status", c.target);
            assertEquals(x[0], x[1], c.message);
        }
        assertEquals(VoiceCommand.Type.TOGGLE, p("turn on wifi").type);
        assertEquals("Boss, you're online on Wi-Fi.", PhoneStatus14.netWords("wifi"));
        assertEquals("Boss, the phone isn't connected to the internet right now.", PhoneStatus14.netWords("none"));
        assertEquals("Boss, about 2.5 GB of 8 GB memory is free.", PhoneStatus14.ramWords(2_500_000_000L, 7_800_000_000L));
        assertEquals("motorola edge 50", PhoneStatus14.modelName("motorola", "motorola edge 50"));
        assertEquals("Samsung SM-A155F", PhoneStatus14.modelName("samsung", "SM-A155F"));
    }

    @Test
    public void hindiCalendarNotificationAndNoteQuestions() {
        assertEquals("NOTIF_CLEAR", p("notification clear karo").type.name());
        assertEquals("NOTIF_CLEAR", p("sab notification hata do").type.name());
        assertEquals("MISSED_CALLS", p("kitne missed call hai").type.name());
        assertEquals("MISSED_CALLS", p("how many missed calls").type.name());
        assertEquals("today", p("aaj ka schedule batao").target);
        assertEquals("today", p("do i have a meeting today").target);
        assertEquals("tomorrow", p("kal ka plan kya hai").target);
        assertEquals("kal bank jana hai", p("note likho kal bank jana hai").message);
        assertEquals("moto14:catchup", p("kitne message aaye").target);
    }

    @Test
    public void hindiGoToAppAndTypeWords() {
        assertEquals("settings", p("settings mein jao").target);
        assertEquals("youtube", p("youtube pe jao").target);
        assertEquals("HOME", p("home pe jao").type.name());
        assertEquals("UNKNOWN", p("ghar pe jao").type.name());
        assertEquals("hello", p("hello likho").message);
        assertEquals("TYPE", p("good morning type karo").type.name());
        assertEquals("NOTE", p("note likho kal bank jana hai").type.name());
    }

    @Test
    public void sendAMessageWithNoNameAsksWho() {
        for (String s : new String[] {"send a message", "send a whatsapp message", "text someone", "send a text", "message bhejo", "whatsapp message bhejo", "i want to send a message"}) {
            assertEquals(s, "SEND_MESSAGE", p(s).type.name());
            assertTrue(s, PeopleActions.noOneNamed(p(s).target));
        }
        assertTrue(PeopleActions.noOneNamed(p("message likho").target));
        assertFalse(PeopleActions.noOneNamed(p("message ravi").target));
    }

    @Test
    public void soundDndBrightnessAndChargeTimeQuestions() {
        assertEquals("sound", p("what's the volume").message);
        assertEquals("sound", p("phone silent pe hai kya").message);
        assertEquals("dnd", p("dnd on hai kya").message);
        assertEquals("brightness", p("brightness kitni hai").message);
        assertEquals("chargetime", p("how long until fully charged").message);
        assertEquals("chargetime", p("full charge kab hoga").message);
        assertEquals("VOLUME", p("volume up").type.name());
        assertEquals("DND", p("turn on dnd").type.name());
        assertEquals("storage", p("storage kitna bacha hai").target);
        assertEquals("BATTERY", p("kya phone charge ho raha hai").type.name());
        assertEquals("Boss, the phone is on silent. Media volume is 40%.", PhoneStatus14.soundWords(android.media.AudioManager.RINGER_MODE_SILENT, 0, 40));
        assertEquals("Boss, the ringer is at 60% and media volume is 40%.", PhoneStatus14.soundWords(android.media.AudioManager.RINGER_MODE_NORMAL, 60, 40));
        assertEquals("Boss, brightness is at about 50%, set to automatic.", PhoneStatus14.brightnessWords(PhoneStatus14.percent(128, 255), true));
        assertEquals("Boss, it's at 60% and should be full in about 1 hour 5 minutes.", PhoneStatus14.chargeTimeWords(true, 60, 65 * 60000L));
        assertEquals("Boss, the phone isn't charging right now. Battery is at 30%.", PhoneStatus14.chargeTimeWords(false, 30, -1));
        assertEquals("Boss, the battery is already full.", PhoneStatus14.chargeTimeWords(true, 100, 0));
    }

    @Test
    public void torchBrightnessScreenOffAndNotificationWords() {
        assertEquals("low", p("dim the torch").message);
        assertEquals("low", p("torch thoda kam karo").message);
        assertEquals("high", p("torch full karo").message);
        assertEquals("high", p("make the flashlight brighter").message);
        assertEquals("TORCH", p("turn on the torch").type.name());
        assertEquals(10, PhoneActions.torchStep(10, true));
        assertEquals(3, PhoneActions.torchStep(10, false));
        assertEquals(1, PhoneActions.torchStep(2, false));
        assertEquals("LOCK", p("screen band karo").type.name());
        assertEquals("READ_NOTIFICATIONS", p("notification dikhao").type.name());
        assertEquals("NOTIF_CLEAR", p("sab notification hata do").type.name());
    }

    @Test
    public void hindiSumsCoinTossUmbrellaAndWhatsappCallOrder() {
        assertEquals("25 times 4", p("25 guna 4 kitna hota hai").message);
        assertEquals("100 plus 50", p("100 aur 50 kitna hota hai").message);
        assertEquals("100 divided by 4", p("100 bata 4 kitna hai").message);
        assertEquals("100 minus 30", p("100 minus 30").message);
        assertEquals("CHANCE", p("sikka uchalo").type.name());
        assertEquals("CHANCE", p("toss karo").type.name());
        assertEquals("WEATHER", p("umbrella le jau kya").type.name());
        assertEquals("WEATHER", p("should i take an umbrella").type.name());
        assertEquals("video", p("whatsapp pe video call karo ravi ko").message);
        assertEquals("ravi", p("whatsapp pe video call karo ravi ko").target);
        assertEquals("Boss, that's 100.", Calc.answer("25 times 4"));
    }

    @Test
    public void hindiShoppingAndRideJobsInPlainWords() {
        assertEquals("order pizza on swiggy", AgentRules.appTask("swiggy pe pizza order karo"));
        assertEquals("order pizza on swiggy", AgentRules.appTask("pizza swiggy se mangwao"));
        assertEquals("book a cab to airport on uber", AgentRules.appTask("uber pe airport ke liye cab book karo"));
        assertEquals("order biryani on zomato", AgentRules.appTask("zomato lo biryani order cheyi"));
        assertEquals(null, AgentRules.hindiTask("swiggy kholo"));
        assertEquals("pizza", p("swiggy pe pizza order karo").message);
        assertEquals("RIDE", p("ola se station tak auto book karo").type.name());
        String[] r = EverydayJobs.rideApp("", "the airport on uber");
        assertEquals("uber", r[0]);
        assertEquals("the airport", r[1]);
        assertEquals("ola", EverydayJobs.rideApp("ola", "station")[0]);
        assertEquals("the mall", EverydayJobs.rideApp("", "the mall")[1]);
    }

    @Test
    public void hoursOfSleepBeforeTheAlarm() {
        assertEquals("daily12:sleep", p("how much sleep will i get").target);
        assertEquals("daily12:sleep", p("abhi soun to kitne ghante ki neend milegi").target);
        assertEquals("daily12:sleep", p("ippudu padukunte enni gantalu nidra").target);
        assertEquals("NEXT_ALARM", p("kitne baje alarm hai").type.name());
        assertEquals("NEXT_ALARM", p("mere alarm dikhao").type.name());
        long now = 1_000_000_000_000L;
        assertTrue(Daily12.sleep(now + (7 * 60 + 20) * 60_000L, now), Daily12.sleep(now + (7 * 60 + 20) * 60_000L, now).startsWith("Boss, if you sleep now you'll get about 7 hours 20 minutes before your alarm at "));
        assertEquals("Boss, you have no alarm set, so you can sleep as long as you like.", Daily12.sleep(0, now));
    }

    @Test
    public void slowPhoneDeveloperOptionsAndTeluguAlarmOrder() {
        for (String s : new String[] {"my phone is slow", "phone slow hai", "phone hang ho raha hai", "ram clear karo", "speed up my phone", "phone slow avutundi"})
            assertEquals(s, "slow", p(s).message);
        assertEquals("developer options", p("developer options kholo").target);
        assertEquals("about phone", p("about phone").target);
        assertEquals("sound", p("sound settings").target);
        assertEquals("close_all", p("background apps band karo").target);
        assertEquals("06:00", p("repu alarm 6 ki pettu").target);
        assertTrue(PhoneStatus14.slowWords(500_000_000L, 8_000_000_000L, false).contains("close all apps"));
        assertTrue(PhoneStatus14.slowWords(4_000_000_000L, 8_000_000_000L, false).contains("memory isn't the problem"));
    }

    @Test
    public void answerLanguageChoiceAndTeluguSongRequests() {
        assertEquals("hi", p("speak in hindi").message);
        assertEquals("hi", p("mujhse hindi mein baat karo").message);
        assertEquals("te", p("telugu lo matladu").message);
        assertEquals("en", p("back to english").message);
        assertEquals("REPLY", p("reply in english").type.name());
        assertEquals("", AnswerLanguage.noteFor(""));
        assertTrue(AnswerLanguage.noteFor("hi").contains("Hindi"));
        assertEquals("sid sriram", p("sid sriram songs play cheyi").message);
        assertEquals("naatu naatu", p("naatu naatu paata play cheyyi").message);
        assertEquals("spotify", p("spotify lo arijit songs pettu").target);
    }

    @Test
    public void busyReplyAndMicMuteWords() {
        for (String s : new String[] {"reject and send a message", "reject the call and text them", "busy hoon bolo", "bolo ki main busy hoon", "nenu busy ani cheppu", "reject with message"})
            assertEquals(s, BusyReply.DEFAULT, p(s).message);
        assertEquals("I'm driving", p("reject the call and say i'm driving").message);
        assertEquals("end", p("cut the call").target);
        assertEquals("UNKNOWN", p("say hello").type.name());
        assertEquals("mute", p("call mute karo").target);
        assertEquals("mute", p("mic band karo").target);
        assertEquals("unmute", p("mic on karo").target);
        assertEquals("mute", p("mute the call").target);
    }

    @Test
    public void hindiMessageQuestionsPhotoSendingAndSayAgain() {
        assertEquals("whatsapp", p("whatsapp messages padho").target);
        assertEquals("ravi", p("ravi ne kya bola").target);
        assertEquals("MESSAGES_FROM", p("mummy ne kya bheja").type.name());
        assertEquals("READ_NOTIFICATIONS", p("kisi ka message aaya kya").type.name());
        assertEquals("READ_NOTIFICATIONS", p("naku evaraina message chesara").type.name());
        assertEquals("ravi", p("ye photo ravi ko bhejo").target);
        assertEquals("SHARE_SCREEN", p("is screenshot ko ravi ko bhejo").type.name());
        assertEquals("REPEAT", p("tumne kya bola").type.name());
        assertEquals("REPEAT", p("nuvvu emi annavu").type.name());
        assertEquals("fun:last_asked", p("maine kya bola").target);
    }

    @Test
    public void closingTheAppOnScreenInHindiAndTelugu() {
        for (String s : new String[] {"is app ko band karo", "ye app band karo", "ee app close cheyi", "app se bahar niklo", "app band karo"}) {
            assertEquals(s, "CLOSE_APP", p(s).type.name());
            assertEquals(s, "", p(s).target);
        }
        assertEquals("youtube", p("youtube band karo").target);
    }

    @Test
    public void linksNumbersAndCopyPasteOnScreenInHindiAndTelugu() {
        assertEquals("SHARE_LINK", p("is link ko ravi ko bhejo").type.name());
        assertEquals("ravi", p("is link ko ravi ko bhejo").target);
        for (String s : new String[] {"is number pe call karo", "ye number lagao", "ee number ki call cheyi"}) {
            assertEquals(s, "CALL", p(s).type.name());
            assertEquals(s, "this number", p(s).target);
        }
        assertEquals("ravi", p("ravi ki call cheyi").target);
        for (String s : new String[] {"ye number save karo", "is number ko save kar lo", "ee number save cheyi"}) {
            assertEquals(s, "save_number", p(s).target);
        }
        assertEquals("[copy this, open whatsapp, paste it]", MultiTask.parts("ye copy karke whatsapp mein paste karo").toString());
        assertEquals("[copy this, open whatsapp, paste it]", MultiTask.parts("idi copy chesi whatsapp lo paste cheyi").toString());
        assertEquals("[copy this, open whatsapp, paste it]", MultiTask.parts("copy this and paste it in whatsapp").toString());
    }

    @Test
    public void readingTheScreenTranslatingAndParkingInPlainWords() {
        for (String s : new String[] {"ye page padho", "ye padho", "screen padho", "ye kya likha hai", "what's written here", "what does this say"}) {
            assertEquals(s, "READ_SCREEN", p(s).type.name());
        }
        assertEquals("READ_NOTIFICATIONS", p("message padho").type.name());
        assertEquals("SCREEN_LOOK", p("is page ka summary do").type.name());
        assertTrue(p("isko hindi mein translate karo").target.contains("into Hindi"));
        assertEquals("i parked at level 2", p("i parked at level 2").message);
        assertEquals("i parked near gate 3", p("i've parked my car near gate 3").message);
        assertEquals("i parked at b2", p("gaadi b2 pe park ki hai").message);
        assertEquals("parked", p("gaadi kahan park ki thi").target);
        assertEquals("RECALL", p("where did i park").type.name());
    }

    @Test
    public void photosAnySongWifiSharingAndAlarmForMe() {
        assertEquals("selfie", p("selfie teesuko").target);
        assertEquals("photo", p("oka photo teeyi").target);
        assertEquals("photo", p("photo khincho").target);
        assertEquals("selfie", p("ek selfie le lo").target);
        assertEquals("play", p("edaina paata pettu").target);
        assertEquals("play", p("emaina song play cheyi").target);
        assertEquals("naatu naatu", p("naatu naatu paata pettu").message);
        for (String s : new String[] {"share wifi password", "show wifi qr code", "wifi password batao"}) {
            assertEquals(s, "SETTINGS", p(s).type.name());
            assertEquals(s, "wifi", p(s).target);
        }
        assertEquals("06:00", p("naaku 6 ki alarm pettu").target);
        assertEquals("REMINDER", p("naku 6 gurtu cheyi").type.name());
    }

    @Test
    public void meetingFocusAndBedtimeModesEndByThemselvesOrByWord() {
        for (String s : new String[] {"meeting mode", "turn on focus mode", "i'm in a meeting", "meeting mein hoon", "focus mode on karo", "nenu meeting lo unna"}) {
            assertEquals(s, "QUIET_FOR", p(s).type.name());
            assertEquals(s, "+60", p(s).message);
        }
        assertEquals("+120", p("i'm in a meeting for 2 hours").message);
        for (String s : new String[] {"turn off focus mode", "meeting mode off", "the meeting is over", "meeting khatam ho gayi", "focus mode band karo"}) {
            assertEquals(s, "DND", p(s).type.name());
            assertEquals(s, "off", p(s).target);
        }
        assertEquals("on", p("bedtime mode on").target);
        for (String s : new String[] {"i'm going to sleep", "sone ja raha hoon", "nenu padukuntunna"}) {
            assertEquals(s, "daily12:night", p(s).target);
        }
    }

    @Test
    public void callingBackInHindiAndTelugu() {
        for (String s : new String[] {"missed call wale ko call karo", "jisne abhi call kiya usko call karo", "last number pe call karo",
                "dobara call karo", "wapas call karo", "malli call cheyi", "missed call ki call cheyi"}) {
            assertEquals(s, "CALL_BACK", p(s).type.name());
        }
        assertEquals("ravi", p("ravi ko dobara call karo").target);
        assertEquals("ravi", p("ravi ki malli call cheyi").target);
        assertEquals("CALL", p("ravi ki malli call cheyi").type.name());
    }

    @Test
    public void gstSumsAddedOrTakenOutWithoutTheInternet() {
        for (String s : new String[] {"what's 18% gst on 5000", "18 percent gst on 5000", "5000 pe 18 gst", "5000 par 18 percent gst kitna hoga",
                "5,000 plus 18% gst", "5000 ki meeda 18 gst entha"}) {
            assertEquals(s, "moto14:gst", p(s).target);
            assertEquals(s, "add|5000|18", p(s).message);
        }
        for (String s : new String[] {"5900 including 18% gst", "5900 mein 18 gst kitna hai", "remove 18% gst from 5900"}) {
            assertEquals(s, "inc|5900|18", p(s).message);
        }
        assertEquals("add|1200|5", p("gst on 1200 at 5%").message);
        assertEquals("Boss, 18% GST on 5000 is 900, so the total is 5900.", Gst.answer("add|5000|18"));
        assertEquals("Boss, 5900 including 18% GST is 5000 plus 900 GST.", Gst.answer("inc|5900|18"));
        assertEquals("Boss, 28% GST on 999 is 279.72, so the total is 1278.72.", Gst.answer("add|999|28"));
        assertEquals(null, Gst.parse("what is gst"));
        assertEquals(null, Gst.parse("5000 pe 180 gst"));
    }

    @Test
    public void tipWithNoRateAndHindiBillSplit() {
        assertEquals("more:tip:10:1500", p("tip for 1500").target);
        assertEquals("more:split:1200:4", p("1200 ko 4 mein baanto").target);
        assertEquals("more:split:1200:3", p("1200 rupaye 3 mein baant do").target);
    }

    @Test
    public void phoneHeatQuestionsReadTheBatteryTemperature() {
        for (String s : new String[] {"is my phone hot", "phone temperature", "battery temperature", "battery health", "why is my phone so hot",
                "my phone is heating up", "phone garam ho raha hai", "phone heat avutundi"}) {
            assertEquals(s, "moto14:status", p(s).target);
            assertEquals(s, "heat", p(s).message);
        }
        assertEquals("BATTERY", p("battery kitni hai").type.name());
        assertEquals("Boss, the battery is 33 degrees, that's normal.", PhoneStatus14.heatWords(33.2, false));
        assertTrue(PhoneStatus14.heatWords(39.6, false).contains("40 degrees, a bit warm"));
        assertTrue(PhoneStatus14.heatWords(45, false).contains("hot. Let it cool"));
        assertTrue(PhoneStatus14.heatWords(30, true).contains("hot"));
        assertTrue(PhoneStatus14.heatWords(-100, false).contains("can't read"));
    }

    @Test
    public void searchingInShoppingAndSocialAppsInHindi() {
        assertEquals("myntra|t shirt", p("myntra pe t shirt dikhao").target + "|" + p("myntra pe t shirt dikhao").message);
        assertEquals("makemytrip|flight", p("makemytrip pe flight dhundo").target + "|" + p("makemytrip pe flight dhundo").message);
        assertEquals("instagram|ravi", p("instagram pe ravi ki profile kholo").target + "|" + p("instagram pe ravi ki profile kholo").message);
        assertEquals("SEARCH", p("blinkit pe milk dikhao").type.name());
    }

    @Test
    public void qrScanWithoutAnArticleAndEyeComfortMode() {
        for (String s : new String[] {"scan qr code", "scan barcode", "open qr code reader", "qr code scan karo"}) assertEquals(s, "qr", p(s).target);
        assertEquals("on", p("eye comfort on karo").message);
        assertEquals("night light", p("turn on eye protection mode").target);
        assertEquals("off", p("eye comfort off").message);
    }
}
