package com.growthos.jarvis;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Carries out one understood command (VoiceCommand) for {@link WakeWordService}: the big "what to do" switch,
 * the Gemini brain for everything the phone rules don't know, and owner-made routines.
 * Runs on the service's main thread only.
 */
final class CommandRunner {
    private final WakeWordService s;

    private final PlanRunner plans;

    CommandRunner(WakeWordService s) { this.s = s; this.plans = new PlanRunner(s, this); }

    /**
     * In a call: speaker or mute. Android doesn't let other apps switch these for a phone call, so with Jarvis control
     * on Jarvis presses the call screen's own Speaker or Mute button, only when it is in the wrong state.
     */
    private void callButton(String heard, String what) {
        AudioManager am = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        if (am == null || !ListenPolicy.inCall(am.getMode())) { s.remember(heard, what + ": no call"); s.say("Boss, there is no call going on.", s::endInteraction); return; }
        if (!WhatsAppSender.running()) { s.remember(heard, what + ": Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
        boolean speaker = what.startsWith("speaker");
        boolean want = what.equals("speaker_on") || what.equals("mute");
        @SuppressWarnings("deprecation") boolean now = speaker ? am.isSpeakerphoneOn() : am.isMicrophoneMute();
        if (now == want) { s.remember(heard, what + ": already"); s.endInteraction(); return; }
        String hit = WhatsAppSender.tap(speaker ? "speaker" : "mute");
        s.remember(heard, hit == null ? what + ": button not found: " + WhatsAppSender.describeScreen() : what + " (" + hit + ")");
        if (hit == null) s.say("Boss, I can't see the " + (speaker ? "speaker" : "mute") + " button. Open the call screen and ask again.", s::endInteraction);
        else s.endInteraction();
    }

    /** Runs search once the app that was just opened is in front. On a slow phone it waits a second time, then runs tooSlow instead. */
    private void searchOnceOpen(String pkg, String before, boolean again, Runnable search, Runnable tooSlow) {
        final int turn = s.turn;
        ScreenSettle.afterLaunch(s.main, pkg, again ? 6000 : 3000, 1000, () -> {
            if (turn != s.turn || s.mode != WakeWordService.Mode.RESPONDING) return; // stopped meanwhile
            if (SearchHop.opened(pkg, before, WhatsAppSender.foregroundApp())) search.run();
            else if (again) tooSlow.run();
            else searchOnceOpen(pkg, before, true, search, tooSlow);
        });
    }

    /**
     * "play believer": starts it instead of only showing results. YouTube Music or Spotify take Android's "play from
     * search" request and start the song themselves; on YouTube, Jarvis control taps the first video once the results
     * for this search are on screen. False when nothing here can start it (the caller then just searches).
     */
    private boolean play(String heard, VoiceCommand c, String pkg, String query) {
        String player = Searches.isPlayer(pkg) ? pkg : null;
        boolean youtube = Searches.YOUTUBE.equals(pkg);
        // "play believer" named no app (YouTube was a guess): without Jarvis control a music app can still start it.
        if (player == null && youtube && c.loose && !WhatsAppSender.running()) player = Searches.player(s);
        if (player != null) {
            Intent pi = Searches.playFromSearch(s, player, query);
            if (pi != null) {
                String label = s.appLabel(player);
                s.remember(heard, "play from search on " + label + ": " + query);
                QuickAct.open(s, "Playing " + query + " on " + label + ".", pi);
                return true;
            }
        }
        if (!youtube || !WhatsAppSender.running()) return false;
        Intent search = Searches.intent(s, pkg, query);
        if (search == null) return false;
        s.remember(heard, "play on YouTube: " + query);
        QuickAct.open(s, "Playing " + query + ".", search, () -> { s.endInteraction(); PlayVideos.first(s, heard, query); });
        return true;
    }

    private void playing(String heard, int n, String title) {
        s.remember(heard, "played video " + n + ": " + title);
        s.say("Playing " + (title.isEmpty() ? "the video" : title) + ".", s::endInteraction);
    }

    /** "Play the second video", "open the first one". below = with only an advert on this screen of YouTube, look under it. */
    private void playItem(String heard, VoiceCommand c, boolean below) {
        if (!WhatsAppSender.running()) { s.remember(heard, "play: Jarvis control is off"); s.say("Boss, turn on Jarvis control under Basics to get started in Jarvis setup so I can play videos.", s::endInteraction); return; }
        int n = Integer.parseInt(c.target);
        String noun = c.message.isEmpty() ? "one" : c.message;
        if (noun.matches("one|item|message|result|email|mail") && MailJobs.inboxShown()) { s.mail.run(heard, new VoiceCommand(VoiceCommand.Type.MAIL, "open:" + n)); return; } // after the mail titles
        String title = noun.matches("one|video|result") ? WhatsAppSender.playVideo(n) : null; // YouTube only
        if (title != null) { playing(heard, n, title); return; }
        if (below && noun.matches("one|video|result") && WhatsAppSender.countVideos() == 0) { PlayVideos.below(s, n, t -> { if (t == null) playItem(heard, c, false); else playing(heard, n, t); }); return; }
        if (noun.equals("link")) { // a web link written on screen (in a chat, a page): open it in the browser
            String link = ScreenControl.linkOn(ScreenGestures.shownText(), n);
            if (link != null) {
                s.remember(heard, "opened link " + n);
                AppOpener.open(s, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                s.endInteraction();
                return;
            }
        }
        // Any other list: the n-th chat, result, product, song, setting...
        String row = WhatsAppSender.nthLabel(n);
        if (row == null) {
            s.remember(heard, "no item " + n + "; screen: " + WhatsAppSender.describeScreen());
            s.say(n == 1 ? "Boss, I can't see a list on the screen." : "Boss, I can't see " + n + " " + (noun.equals("one") ? "items" : noun + "s") + " here.", s::endInteraction);
            return;
        }
        Runnable tapIt = () -> {
            String hit = WhatsAppSender.tapNth(n);
            s.remember(heard, hit == null ? "could not tap item " + n : "tapped item " + n + ": " + hit);
            if (hit == null) s.say("Boss, I couldn't open it.", s::endInteraction); else s.endInteraction();
        };
        if (row.length() <= 30 && (ScreenSteps.risky(row) || AgentRules.sensitive(row))) { // a button like Delete or Pay: ask first
            s.say("Tap " + row + ", Boss?", () -> s.listen(r -> {
                for (String g : r) if (g != null && VoiceCommand.isYes(g)) { tapIt.run(); return; }
                s.remember(heard, "not tapped " + row + " (no yes)");
                s.say("Okay Boss, not tapped.", s::endInteraction);
            }));
            return;
        }
        tapIt.run();
    }

    /** Runs a saved routine's steps one after another (the same queue as multi-step commands). */
    void runRoutine(String heard, List<String> stepTexts, List<String> guesses) {
        List<VoiceCommand> steps = new ArrayList<>();
        for (String st : stepTexts) {
            VoiceCommand v = VoiceCommand.parse(st);
            if (v.type != VoiceCommand.Type.UNKNOWN && v.type != VoiceCommand.Type.ROUTINE_SAVE && v.type != VoiceCommand.Type.ROUTINE_DELETE) steps.add(v);
        }
        if (steps.isEmpty()) { s.remember(heard, "routine has no usable steps"); s.say("Boss, I can't do that routine's steps any more. Please make it again.", s::endInteraction); return; }
        s.remember(heard, "routine with " + steps.size() + (steps.size() == 1 ? " step" : " steps"));
        s.pending.clear();
        for (int i = 1; i < steps.size(); i++) s.pending.add(steps.get(i));
        s.pendingHeard = heard; s.pendingGuesses = guesses;
        execute(stepTexts.get(0), steps.get(0), java.util.Collections.singletonList(stepTexts.get(0)), null, true);
    }

    /** The online AI can be asked what the words mean. */
    private boolean aiReady() { return GeminiClient.hasKey(s) && GeminiClient.online(s); }

    /** Runs one allowed command. fromBrain = the command came from Gemini's reading of the words. */
    void execute(final String heard, VoiceCommand asHeard, List<String> guesses, List<AppMatcher.App> apps, boolean fromBrain) {
        // "remind me about this", "note this down", "add this to my list": "this" is what's on screen.
        // "amma ki nanna ki hi pampu": "hi" to both, not "nanna ki hi" to Amma.
        final VoiceCommand c = HimWords.named(s.people.everyName(s.screens.aboutScreen(asHeard)), s.recentPerson());
        if (apps == null) apps = s.launcherApps();
        s.lastStep = c.type;
        if (VoiceCommand.isPrivate(c.type) && s.phoneLocked()) {
            s.remember(heard, "refused on lock screen: " + c.type);
            s.say(VoiceUnlock.MODE_OFF.equals(VoiceUnlock.mode(s)) ? "Boss, please unlock your phone first. I don't do that on the lock screen."
                    : "Boss, please unlock your phone first. Say: unlock my phone.", s::endInteraction);
            return;
        }
        if (HimWords.unnamed(c)) { final List<AppMatcher.App> known = apps; s.people.askWho("Who do you mean, Boss?", heard, name -> execute(heard + " " + name, HimWords.named(c, name), guesses, known, fromBrain)); return; } // "message him at 5" with nobody named before
        // Remember what was done, for "do it again", "undo that" and "turn it off" (not during automations).
        if (VoiceCommand.remembered(c.type) && !s.quietRun && !"automation".equals(s.pendingHeard)) { s.lastAction = c; s.lastActionHeard = heard; s.lastActionAt = SystemClock.elapsedRealtime(); }
        if (s.lastAction == c) FixLast.before(s, c); // the level before a volume or brightness change, for "undo"
        // A command understood on the phone is told to the AI's conversation too, so "make it 7" or "call him" right
        // after is read with it. Only plain, non-private commands (no message text, notes or reminders).
        if (!fromBrain && FollowUps.shareWithAi(c.type) && heard != null && !AgentRules.looksSecret(heard)) GeminiClient.noteLocal(heard, c.type.name(), c.target, "");
        if (OrganizerCommands.handles(c.type)) { s.organizer.run(heard, c, guesses, apps, fromBrain); return; }
        if (ScheduledMessageCommands.handles(c.type)) { s.later.run(heard, c, guesses); return; }
        switch (c.type) {
            case AGAIN: case UNDO: case IT_SWITCH: {
                VoiceCommand last = SystemClock.elapsedRealtime() - s.lastActionAt < WakeWordService.LAST_ACTION_MS ? s.lastAction : null;
                VoiceCommand next = last == null ? null : c.type == VoiceCommand.Type.AGAIN ? last
                        : c.type == VoiceCommand.Type.UNDO ? FixLast.undo(last) : VoiceCommand.withState(last, "on".equals(c.target));
                s.remember(heard, c.type + (next == null ? ": nothing" : " -> " + next.type + " " + next.target));
                if (next == null) {
                    s.say(last == null ? "Boss, I haven't done anything just now." : c.type == VoiceCommand.Type.UNDO ? "Boss, I can't undo that one."
                            : c.type == VoiceCommand.Type.AGAIN ? "Boss, I can't repeat that." : "Boss, what should I turn " + c.target + "? Say it with the name, like: turn off the torch.", s::endInteraction);
                    return;
                }
                execute(c.type == VoiceCommand.Type.AGAIN ? s.lastActionHeard : heard, next, guesses, apps, true);
                return;
            }
            case BRIEFING: {
                s.remember(heard, "briefing");
                final String base = Extras.briefing(s, WakeWordService.prefs(s).getString(WakeWordService.KEY_NAME, "Boss"));
                if (!GeminiClient.online(s)) { s.say(base, s::endInteraction); return; }
                s.updateNotification("Preparing your briefing…", false);
                final String city = WakeWordService.prefs(s).getString(WakeWordService.KEY_CITY, "Hyderabad");
                NetAnswer.ask(s, "jarvis-briefing", () -> Weather.now(city), w -> s.say(base + " " + (w == null ? "I couldn't get the weather, the internet is too slow." : w), s::endInteraction));
                return;
            }
            case DAILY_BRIEFING: {
                if ("off".equals(c.target)) {
                    boolean had = DailyBriefing.cancel(s);
                    s.remember(heard, "daily briefing off");
                    s.say(had ? "Okay Boss, no more daily briefings." : "Boss, there was no daily briefing set.", s::endInteraction);
                    return;
                }
                String[] hm = c.target.split(":");
                int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
                String when = DailyBriefing.spokenTime(h, mi);
                boolean exact;
                try { exact = DailyBriefing.set(s, h, mi); }
                catch (Exception e) { s.remember(heard, "daily briefing failed: " + e); s.say("Boss, I couldn't set the daily briefing.", s::endInteraction); return; }
                s.remember(heard, "daily briefing " + when);
                s.say("Okay Boss, I'll brief you every day at " + when + "."
                        + (exact ? "" : " It may be a few minutes late until you allow alarms and reminders under Always on in Jarvis setup."), s::endInteraction);
                return;
            }
            case NEXT_ALARM: { String r = Extras.nextAlarm(s); s.remember(heard, "next alarm"); s.say(r, s::endInteraction); return; }
            case CALENDAR: {
                String r = "next".equals(c.target) ? NextEvent.say(s, c.message) : "before".equals(c.target) ? Plans.set(s, heard, c.message) : CalendarDays.say(s, c.target, c.message);
                s.remember(heard, "calendar " + c.target);
                if (r != null) s.say(r, s::endInteraction);
                return;
            }
            case BRIGHTNESS: case ROTATE: case SCREEN_TIMEOUT: {
                String r = c.type == VoiceCommand.Type.BRIGHTNESS ? DeviceControl.brightness(s, c.target)
                        : c.type == VoiceCommand.Type.ROTATE ? DeviceControl.rotate(s, "on".equals(c.target))
                        : DeviceControl.timeout(s, c.target);
                s.remember(heard, c.type + " " + c.target + (r == null ? " (needs permission)" : ""));
                if (r != null) { s.say(r, s::endInteraction); return; }
                QuickAct.open(s, "Boss, allow KALKI to modify system settings once, then ask me again. Opening the page.",
                        DeviceControl.writeSettingsPage(s));
                return;
            }
            case VOLUME_SET: { s.remember(heard, "volume " + c.target + "%"); s.say(DeviceControl.volume(s, Integer.parseInt(c.target)), s::endInteraction); return; }
            case TOGGLE: {
                final boolean on = "on".equals(c.message);
                final String name = Toggles.spoken(c.target);
                s.remember(heard, "switch " + c.target + " " + c.message);
                if (s.phoneLocked()) { s.say("Boss, please unlock your phone first, then ask me again.", s::endInteraction); return; }
                if (!WhatsAppSender.running()) {
                    QuickAct.open(s, "Boss, Android doesn't let apps switch " + name + " by themselves. Opening it now. Turn on Jarvis control under Basics to get started in Jarvis setup and I'll flip it for you next time.",
                            Toggles.page(c.target));
                    return;
                }
                final int myTurn = s.turn;
                s.main.removeCallbacks(s.watchdog);
                s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
                Toggles.flip(s, c.target, on, r -> { if (s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn) s.say(r, s::endInteraction); });
                return;
            }
            case WHY_STOPPED: {
                android.os.PowerManager pm = (android.os.PowerManager) s.getSystemService(android.content.Context.POWER_SERVICE);
                boolean unrestricted = pm != null && pm.isIgnoringBatteryOptimizations(s.getPackageName());
                String why = PhoneTips.stopReason(Readiness.powerSave(s), unrestricted, Readiness.dataSaverBlocks(s), JarvisVoiceInteractionService.isDefaultAssistant(s));
                s.remember(heard, "why stopped: " + (why == null ? "nothing wrong found" : why));
                s.say(why != null ? why : "Everything looks right, Boss: battery unrestricted, Battery Saver off, and I can restart by myself. "
                        + "If I still stop, open Jarvis setup and check Always on.", s::endInteraction);
                return;
            }
            case READINESS: SpokenHelpJobs.readiness(s, heard, c); return; // "is everything set up", "open jarvis setup", "finish the setup"
            case OPEN_NOTIF: {
                if (s.phoneLocked()) { s.say("Boss, please unlock your phone first.", s::endInteraction); return; }
                String opened = JarvisNotifications.open(s, c.target);
                s.remember(heard, opened == null ? "open notification: reading is off" : opened.isEmpty() ? "no notification for " + c.target : "opened notification " + opened);
                if (opened == null) s.say(JarvisNotifications.unavailable(s), s::endInteraction);
                else if (opened.isEmpty()) s.say(c.target.isEmpty() ? "Boss, there's no notification to open." : "Boss, I don't see a notification from " + c.target + ".", s::endInteraction);
                else s.endInteraction();
                return;
            }
            case SHARE_SCREEN: { String copied = ScreenGestures.copiedFor(heard); if (copied != null) { if (copied.isEmpty()) s.say("Boss, copy something first, like: copy the link.", s::endInteraction); else execute(heard, VoiceCommand.message(c.target, copied), guesses, apps, true); return; } // "copy the link and send it to Ravi"
                if (!WhatsAppSender.running()) { s.remember(heard, "share screen: Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                if (s.phoneLocked()) { s.say("Boss, please unlock your phone first.", s::endInteraction); return; }
                if (ShareLink.send(s, heard, c.target)) return; // a video, a post, a page: the link goes, not a picture of it
                if (Build.VERSION.SDK_INT < 30) { s.say("Boss, sending the screen needs Android 11 or newer.", s::endInteraction); return; }
                s.people.shareScreen(heard, c.target);
                return;
            }
            case OPEN_CHAT: {
                if (s.phoneLocked()) { s.say("Boss, please unlock your phone first.", s::endInteraction); return; }
                String who = c.target.matches("(?:him|her|them)") ? s.recentPerson() : c.target, hint = Everyday.attachHint(c.message);
                if (who == null) { s.remember(heard, "nobody known for " + c.target); s.say("Boss, I don't know who you mean. Please say the name.", s::endInteraction); return; }
                if (!hint.isEmpty() && who.equals(WhatsAppChats.openPerson())) { s.remember(heard, "the chat with " + who + " is open"); s.say(hint, s::endInteraction); return; }
                s.people.openChat(heard, who, hint);
                return;
            }
            case MONEY: {
                s.remember(heard, "refused to send money");
                s.say(Everyday.moneyWords(c.target, c.message), s::endInteraction);
                return;
            }
            case SHARE_LINK: {
                if (WhatsAppSender.running() && !s.phoneLocked() && ShareLink.send(s, heard, c.target)) return;
                String link = WhatsAppSender.running() && !s.phoneLocked() ? ScreenControl.linkOn(ScreenGestures.shownText()) : null;
                if (link == null) { s.remember(heard, "share link: none on screen"); s.say("Boss, I don't see a link on the screen.", s::endInteraction); return; }
                execute(heard, VoiceCommand.message(c.target, link), guesses, apps, true); // the usual "Send it?" first
                return;
            }
            case TYPE_IN: case SCREEN_CMD: case COPY_TEXT: case SCREEN_LOOK: {
                if (!WhatsAppSender.running()) { s.remember(heard, c.type + ": Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                if (s.phoneLocked()) { s.say("Boss, please unlock your phone first.", s::endInteraction); return; }
                if (WhatsAppSender.controlRoot() == null) { s.remember(heard, c.type + ": app not allowed"); s.say(WebGuard.why("Boss, I don't touch this app."), s::endInteraction); return; }
                s.remember(heard, c.type + " " + c.target);
                final List<AppMatcher.App> appsNow = apps;
                s.screens.screenJob(heard, c, what -> execute(heard, VoiceCommand.tap(what), guesses, appsNow, false));
                return;
            }
            case FIND_PHONE: {
                s.remember(heard, "find my phone");
                s.say("I'm here, Boss!", () -> { SystemControl.ringPhone(s); s.endInteraction(); });
                return;
            }
            case ALARM_CONTROL: {
                TimerLeft.remember(s, heard, "alarm " + c.target); // "stop the timer" also forgets the kept timer line
                AppOpener.open(s, SystemControl.alarmIntent(c.target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); // first: a ringing alarm stops at once
                s.say(SystemControl.alarmWords(c.target), s::endInteraction);
                return;
            }
            case NOTIF_CLEAR: {
                int n = JarvisNotifications.clearAll();
                s.remember(heard, "cleared notifications " + n);
                s.say(n < 0 ? JarvisNotifications.unavailable(s) : n == 0 ? "Boss, there are no notifications to clear."
                        : "Cleared " + n + (n == 1 ? " notification" : " notifications") + ", Boss.", s::endInteraction);
                return;
            }
            case STREAM_VOLUME: { s.remember(heard, "volume " + c.target); s.say(SystemControl.volume(s, c.target), s::endInteraction); return; }
            case TEXT_EDIT: {
                if (!WhatsAppSender.running()) { s.remember(heard, "text edit: Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                if (s.phoneLocked()) { s.say("Boss, please unlock your phone first.", s::endInteraction); return; }
                String r = ScreenGestures.edit(c.target);
                s.remember(heard, "text " + c.target + ": " + r);
                if (r.equals("ok") && (c.target.equals("backspace") || c.target.equals("delete_word"))) { s.endInteraction(); return; } // you see it go
                String done = c.target.equals("select_all") ? "Selected all the text" : c.target.equals("copy") ? "Copied" : c.target.equals("cut") ? "Cut"
                        : c.target.equals("paste") ? "Pasted" : "Cleared the text";
                s.say(r.equals("empty") ? "Boss, the box is already empty." : r.equals("ok") ? done + ", Boss." : r.equals("none") ? "Boss, there's no text box on the screen." : r.equals("password") ? "Boss, I don't touch password boxes."
                        : "Boss, that didn't work in this app.", s::endInteraction);
                return;
            }
            case PHONE_ACTION: {
                if (!WhatsAppSender.running()) { s.remember(heard, "phone action: Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                if (s.phoneLocked() && !c.target.equals("power_menu")) { s.say("Boss, please unlock your phone first.", s::endInteraction); return; }
                s.remember(heard, "phone " + c.target);
                int A_QUICK = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, A_POWER = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG,
                        A_SPLIT = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN, A_RECENTS = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS;
                switch (c.target) {
                    case "quick_settings": s.say(WhatsAppSender.global(A_QUICK) ? "Here are your quick settings, Boss." : "Boss, Android didn't let me open them.", s::endInteraction); return;
                    case "power_menu": s.say(WhatsAppSender.global(A_POWER) ? "Power menu, Boss." : "Boss, Android didn't let me open it.", s::endInteraction); return;
                    case "split_screen": s.say(WhatsAppSender.global(A_SPLIT) ? "Split screen, Boss. Pick the second app." : "Boss, this app or phone doesn't allow split screen.", s::endInteraction); return;
                    case "last_app":
                        WhatsAppSender.global(A_RECENTS);
                        s.main.postDelayed(() -> { WhatsAppSender.global(A_RECENTS); s.say("Switched, Boss.", s::endInteraction); }, 400);
                        return;
                    default: { // close_all: recent apps, then its "Clear all" button (scrolling to it if needed)
                        WhatsAppSender.global(A_RECENTS);
                        final int myTurn = s.turn;
                        s.screens.clearAllStep(0, myTurn);
                        return;
                    }
                }
            }
            case CLOSE_APP: {
                String pkg; String label;
                if (c.target.isEmpty()) { pkg = WhatsAppSender.foregroundApp(); label = pkg == null ? null : s.appLabel(pkg); }
                else { AppMatcher.App a = AppMatcher.match(c.target, s.launcherApps()); pkg = a == null ? null : a.packageName; label = a == null ? null : a.label; }
                if (pkg == null && !c.target.isEmpty() && !fromBrain && aiReady()) { brain(heard, guesses, apps); return; } // "close the comments" is no app
                s.remember(heard, "close " + (pkg == null ? c.target : pkg));
                if (pkg == null) { s.say(c.target.isEmpty() ? "Boss, turn on Jarvis control so I can see which app is open." : "Boss, I couldn't find an app called " + c.target + ".", s::endInteraction); return; }
                if (pkg.equals(s.getPackageName())) { s.say("Boss, I can't close myself. Say: stop listening.", s::endInteraction); return; }
                final String p = pkg, l = label;
                if (WhatsAppSender.running() && Build.VERSION.SDK_INT >= 34) {
                    // Android 14+ only lets apps end their own processes, so remove the app's card from recent apps instead.
                    WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS);
                    final int myTurn = s.turn;
                    s.main.postDelayed(() -> {
                        if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
                        boolean ok = ScreenGestures.dismissRecent(l);
                        WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
                        s.say(ok ? "Closed " + l + ", Boss." : "Boss, I sent " + l + " to the background. Your phone didn't let me close it fully.", s::endInteraction);
                    }, 1200);
                    return;
                }
                if (WhatsAppSender.running()) WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
                else AppOpener.open(s, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                s.main.postDelayed(() -> s.say(SystemControl.close(s, p) ? "Closed " + l + ", Boss." : "Boss, I sent " + l + " to the background.", s::endInteraction), 800);
                return;
            }
            case CHANCE: s.remember(heard, "chance " + c.target); s.say(Quick.play(c.target, new java.util.Random()), s::endInteraction); return;
            case SPELL: s.remember(heard, "spelled " + c.target); s.say(Quick.spell(c.target), s::endInteraction); return;
            case NOTE_FIND: {
                List<String[]> found = Quick.findNotes(Notes.all(s), c.target);
                s.remember(heard, "found " + found.size() + " notes");
                if (found.isEmpty()) { s.say("Boss, I didn't find a note about " + c.target + ".", s::endInteraction); return; }
                StringBuilder b = new StringBuilder("Boss, ");
                for (String[] n : found) b.append(n[1]).append(". Saved ").append(n[0]).append(". ");
                s.say(b.toString().trim(), s::endInteraction);
                return;
            }
            case BATTERY_ALERT: {
                if ("off".equals(c.target)) {
                    boolean had = WakeWordService.prefs(s).contains(BatteryAlert.KEY);
                    WakeWordService.prefs(s).edit().remove(BatteryAlert.KEY).apply();
                    s.remember(heard, "battery alert off");
                    s.say(had ? "Okay Boss, battery alert cancelled." : "Boss, there was no battery alert set.", s::endInteraction);
                    return;
                }
                int now = s.batteryPercent();
                if (BatteryAlert.reached(c.target, now)) { s.remember(heard, "battery alert already reached"); s.say("Boss, the battery is already at " + now + " percent.", s::endInteraction); return; }
                WakeWordService.prefs(s).edit().putString(BatteryAlert.KEY, c.target).apply();
                s.remember(heard, "battery alert " + c.target);
                s.say(BatteryAlert.confirm(c.target) + (WakeWordService.isEnabled(s) ? "" : " Keep Hey Jarvis on so I can watch the battery."), s::endInteraction);
                return;
            }
            case QUIET_FOR: {
                String r = "dnd".equals(c.target) ? Extras.dnd(s, true) : Extras.ringer(s, c.target);
                if (r == null) {
                    s.remember(heard, "quiet time needs access");
                    QuickAct.open(s, "Boss, turn on notification reading under Basics to get started in Jarvis setup so I can switch Do Not Disturb. Opening the setting now.",
                            new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    return;
                }
                long now = System.currentTimeMillis(), end = Quiet.endAt(c.message, now);
                try {
                    AutomationStore.put(s, new org.json.JSONObject().put("id", Quiet.ID).put("text", "Quiet time ends").put("at", end)
                            .put("repeat", "none").put("kind", Quiet.KIND).put("mode", c.target).put("createdAt", now));
                } catch (Exception e) { s.remember(heard, "quiet end not saved: " + e); s.say(r + " But I couldn't set the end time, so please turn it off yourself.", s::endInteraction); return; }
                s.remember(heard, "quiet " + c.target + " " + c.message);
                s.say(Quiet.modeWords(c.target) + " " + Quiet.describe(c.message, end) + ", Boss. I'll turn the sound back on then.", s::endInteraction);
                return;
            }
            case DND: {
                boolean on = "on".equals(c.target);
                if (!on) AutomationStore.remove(s, Quiet.ID); // ended by hand: no restore later
                String r = Extras.dnd(s, on);
                s.remember(heard, "do not disturb " + c.target + (r == null ? " (needs access)" : ""));
                if (r != null) { s.say(r, s::endInteraction); return; }
                QuickAct.open(s, "Boss, turn on notification reading under Basics to get started in Jarvis setup so I can switch Do Not Disturb. Opening the setting now.",
                        new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                return;
            }
            case RINGER: {
                if ("normal".equals(c.target)) AutomationStore.remove(s, Quiet.ID);
                String r = Extras.ringer(s, c.target);
                s.remember(heard, "ringer " + c.target + (r == null ? " (needs access)" : ""));
                s.say(r != null ? r : "Boss, Android needs Do Not Disturb access for that. Turn on notification reading under Basics to get started in Jarvis setup.", s::endInteraction);
                return;
            }
            case CALCULATE: {
                String r = Calc.answer(c.message);
                s.remember(heard, "calculated " + c.message);
                s.say(r == null ? "Boss, I couldn't work that out." : r, s::endInteraction);
                return;
            }
            case MISSED_CALLS: { String r = Extras.speakMissed(s); s.notePerson(Extras.onlyMissed(s)); s.remember(heard, "missed calls"); s.say(r, s::endInteraction); return; }
            case CALL_BACK: {
                if (!Extras.has(s, Manifest.permission.READ_CALL_LOG)) { s.remember(heard, "call history permission needed"); s.say("Boss, please allow call history under Basics to get started in Jarvis setup first.", s::endInteraction); return; }
                String[] last = Extras.lastCaller(s);
                if (last == null) { s.remember(heard, "no recent caller"); s.say("Boss, I don't see any recent calls.", s::endInteraction); return; }
                s.people.callNumber(heard, last[0], last[1]); SpeakerAfterCall.armIf(s, s.main, heard);
                return;
            }
            case REMEMBER: {
                try {
                    boolean ok = Memory.add(s, c.message);
                    s.remember(heard, ok ? "remembered a fact" : "refused to store a secret");
                    s.say(ok ? "Okay Boss, I'll remember that." : "Boss, I don't store passwords, PINs, codes or bank details.", s::endInteraction);
                } catch (Exception e) { s.remember(heard, "memory failed: " + e); s.say("Boss, I couldn't save that.", s::endInteraction); }
                return;
            }
            case FORGET: {
                if ("everything".equals(c.target)) {
                    s.say("Forget everything you told me to remember, Boss?", () -> s.listen(r -> {
                        boolean yes = false; for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                        if (yes) { Memory.clear(s); GeminiClient.forgetConversation(); s.remember(heard, "memory cleared"); s.say("Done, Boss. I've forgotten everything.", s::endInteraction); }
                        else { s.remember(heard, "memory kept"); s.say("Okay Boss, I'll keep it.", s::endInteraction); }
                    }));
                    return;
                }
                int n;
                try { n = Memory.forget(s, c.target); } catch (Exception e) { n = 0; }
                s.remember(heard, "forgot " + n + " fact(s)");
                s.say(n == 0 ? "Boss, I don't have anything saved about " + c.target + "." : "Okay Boss, forgotten.", s::endInteraction);
                return;
            }
            case READ_MEMORY: { s.remember(heard, "read memory"); s.say(Memory.speak(s), s::endInteraction); return; }
            case REPEAT:
                s.remember(heard, "repeat");
                s.say(s.lastSpoken.isEmpty() ? "Boss, I haven't said anything yet." : s.lastSpoken, s::endInteraction);
                return;
            case UNLOCK: { s.remember(heard, "unlock asked"); s.unlock.unlockByVoice(); return; }
            case SCREENSHOT: case LOCK: {
                if (!WhatsAppSender.running()) { s.remember(heard, "Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                final boolean shot = c.type == VoiceCommand.Type.SCREENSHOT;
                s.remember(heard, shot ? "screenshot" : "lock");
                // Speak first so the screenshot doesn't catch Jarvis's own notification change.
                s.say(shot ? "Taking a screenshot, Boss." : "Locking the phone, Boss.", () -> s.main.postDelayed(() -> {
                    boolean ok = WhatsAppSender.global(shot ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
                            : android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
                    if (!ok) s.remember(heard, "failed: " + (shot ? "screenshot" : "lock"));
                    s.endInteraction();
                }, 400));
                return;
            }
            case OPEN_APP: {
                if (OpenWords.open(s, heard, c.target, apps == null ? s.launcherApps() : apps)) return; // "open youtube.com", "start a new message"
                AppMatcher.App app = AppMatcher.match(c.target, apps);
                VoiceCommand button = app == null || OnScreen.thing(c.target) ? OnScreen.tap("open " + c.target, false) : null;
                if (button != null) { execute(heard, button, guesses, apps, fromBrain); return; } // "open my profile", "open the calls tab"
                if (app == null && AppPlaces.open(s, heard, c.target, apps)) return;
                for (String w : AppMatcher.takeContradicted()) if (Learning.forgetApp(s, w)) s.remember(heard, "forgot learned \"" + w + "\": that is another app's name"); // "cloud" once learned as the Clock
                if (app == null) app = AppMatcher.tolerant(c.target, apps); // "open settigns", "open ola cabs": a speech slip, one clear app (never a money app) // "open youtube shorts", "whatsapp status"
                if (app == null && s.people.chatNotApp(c.target) && !AppMatcher.aliasMissing(c.target, apps)) { s.people.openChat(heard, c.target, ""); return; } // "open the family group chat"
                // "open cloud" with no Claude installed: say so, never let the AI pick (and learn) a sound-alike like the Clock.
                if (app == null && !fromBrain && !AppMatcher.aliasMissing(c.target, apps) && aiReady()) { brain(heard, guesses, apps); return; }
                if (app == null) { s.remember(heard, "app not found: " + c.target); s.say("Boss, I could not find " + c.target + ". That application is not installed.", s::endInteraction); return; }
                Intent launch = s.getPackageManager().getLaunchIntentForPackage(app.packageName);
                if (launch == null) { s.remember(heard, app.label + " cannot be opened"); s.say("Boss, " + app.label + " cannot be opened.", s::endInteraction); return; }
                String said = WakeWordService.spokenAppName(heard, c);
                boolean learned = fromBrain && s.pending.isEmpty() && said != null && AppMatcher.match(said, apps) == null && Learning.learnApp(s, said, app);
                s.talk.noteOpened(said);
                s.remember(heard, "opened " + app.label + (learned ? "; learned: " + said + " = " + app.label : ""));
                QuickAct.open(s, "Opening " + app.label + "." + (learned ? " I'll remember that " + said + " means " + app.label + "." : ""), launch); // opens at once, while Jarvis says it
                return;
            }
            case SCROLL: if (c.message.equals(ScrollWords.ONE) && !fromBrain && !ScrollJobs.clear() && aiReady()) brain(heard, guesses, apps); else ScrollJobs.run(s, heard, c); return;
            case PLAY_ITEM: playItem(heard, c, true); return;
            case MEDIA: {
                if (Seek.run(s, heard, c)) return;
                if (ScrollJobs.isReel(c)) { ScrollJobs.reel(s, heard, c.target.equals("next")); return; }
                if (c.target.matches("next|previous") && ScrollJobs.pages()) { ScrollJobs.item(s, heard, c.target.equals("next")); return; } // a photo or a story, not the next song
                if (MusicAsk.needed(s, heard, c.target)) { MusicAsk.start(s, heard); return; } // "play a song" with no player open
                s.remember(heard, "media " + c.target);
                final String what = c.target; // after Jarvis gives the sound back; the playing app's own media session, whatever the app (MediaKeys)
                s.main.postDelayed(() -> MediaKeys.send(s, what), 300);
                // (pause is checked again at 0.8 s and 2 s: some apps start again by themselves)
                s.endInteraction();
                return;
            }
            case BACK: case HOME: case RECENTS: case NOTIFICATIONS: {
                if (!WhatsAppSender.running()) { s.remember(heard, "Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                int g = c.type == VoiceCommand.Type.BACK ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
                        : c.type == VoiceCommand.Type.HOME ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
                        : c.type == VoiceCommand.Type.RECENTS ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS
                        : android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS;
                boolean ok = WhatsAppSender.global(g);
                s.remember(heard, ok ? "done: " + c.type : "failed: " + c.type);
                s.endInteraction();
                return;
            }
            case TAP: {
                if (!WhatsAppSender.running()) { s.remember(heard, "Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                if (ShareLink.open(s, heard, c.target)) return;
                // Send, delete, pay, buy...: ask first and tap only after a spoken yes.
                String seen = WhatsAppSender.peek(c.target);
                if (ScreenSteps.risky(c.target) || AgentRules.sensitive(c.target) || (seen != null && (ScreenSteps.risky(seen) || AgentRules.sensitive(seen)))) {
                    String name = seen != null && !seen.isEmpty() && seen.length() <= 40 ? seen : c.target;
                    s.say("Tap " + name + ", Boss?", () -> s.listen(r -> {
                        boolean yes = false;
                        for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                        if (!yes) { s.remember(heard, "not tapped " + name + " (no yes)"); s.say("Okay Boss, not tapped.", s::endInteraction); return; }
                        String done = WhatsAppSender.tap(c.target);
                        s.remember(heard, done == null ? "could not tap " + name : "tapped " + done + " after yes");
                        if (done == null) s.say("Boss, I can't find " + c.target + " on the screen.", s::endInteraction); else s.endInteraction();
                    }));
                    return;
                }
                if (seen == null) { // "mute this video", and the app has no button for it; "full screen": the video had hidden its buttons; "skip ad": that button comes after five seconds
                    VoiceCommand sound = VideoWords.sound(heard);
                    if (sound != null) { execute(heard, sound, guesses, apps, fromBrain); return; }
                    final int myTurn = s.turn; final List<AppMatcher.App> appsNow = apps;
                    if (PlayerControls.later(s.main, c.target, myTurn, () -> { if (s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn) execute(heard, c, guesses, appsNow, fromBrain); })) return;
                    if (PlayerControls.noSkip(c.target, myTurn)) { s.remember(heard, "no Skip button on the screen"); s.say("Boss, I see no skip button.", s::endInteraction); return; }
                    // "Mute this chat", with no such button here: what is meant is for the AI, at once. "Tap mute" gets the numbers below.
                    if (!fromBrain && aiReady() && !heard.toLowerCase(Locale.ROOT).matches(".*\\b(?:tap|click|press|touch|hit)\\b.*")) { s.remember(heard, "nothing called '" + c.target + "' on screen: asking the AI"); brain(heard, guesses, apps); return; }
                }
                if (!fromBrain && TapChoice.handle(s, heard, c.target)) return; // two or more on screen, or "tap X" with none: numbers to pick from, never an AI guess
                String label = WhatsAppSender.tap(c.target);
                s.remember(heard, label == null ? "nothing called '" + c.target + "' on screen; screen: " + WhatsAppSender.describeScreen() : "tapped " + label);
                if (label != null) { s.endInteraction(); return; }
                // Not visible: the screen agent can scroll and look for it.
                if (ScreenAgent.ready(s) && WhatsAppSender.controlRoot() != null) { ScreenAgent.start("find and tap " + c.target, new BusTurn(s, s.turn)); s.ensureMic(); return; }
                s.say("Boss, I can't find " + c.target + " on the screen.", s::endInteraction);
                return;
            }
            case TYPE: {
                if (!WhatsAppSender.running()) { s.remember(heard, "Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                String words = s.everydayJobs.mine(c.message);
                if (words == null) { s.everydayJobs.sayNotRemembered(c.message); return; }
                String r = WhatsAppSender.type(words);
                s.remember(heard, "type: " + r);
                switch (r) {
                    case "ok": s.endInteraction(); break;
                    case "password": s.say("Boss, I don't type into password boxes.", s::endInteraction); break;
                    case "none": s.say("Boss, there is no text box on the screen. Say tap search first.", s::endInteraction); break;
                    case "blocked": s.say("Boss, I don't control this app.", s::endInteraction); break;
                    default: s.say("Boss, I couldn't type there.", s::endInteraction);
                }
                return;
            }
            case SCREEN_TASK: {
                if (!WhatsAppSender.running()) { s.remember(heard, "screen job: Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                s.remember(heard, "screen job: " + c.message);
                ScreenAgent.start(c.message, new BusTurn(s, s.turn));
                s.ensureMic(); // "Hey Jarvis" can stop the job
                return;
            }
            case READ_SCREEN: {
                if (heard != null && heard.matches("(?i).*\\b(?:messages?|msgs?)\\b.*") && !PeopleActions.inChatApp()) { execute(heard, new VoiceCommand(VoiceCommand.Type.READ_NOTIFICATIONS, ""), guesses, apps, fromBrain); return; } // "read my messages": those on the screen only in a chat app
                if (!WhatsAppSender.running()) { s.remember(heard, "Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                if (OpenChat.read(s, heard, 0)) return;
                String seen = WhatsAppSender.readScreen();
                s.remember(heard, seen == null ? "read: app not allowed" : "read screen");
                s.say(seen == null ? WebGuard.why("Boss, I don't read this app.") : seen.isEmpty() ? "Boss, I see no text on the screen." : seen, s::endInteraction);
                return;
            }
            case HELP: SpokenHelpJobs.help(s, heard); return; // a few sentences, more examples in a notification
            case SET_NAME: {
                if ("city".equals(c.message)) {
                    WakeWordService.prefs(s).edit().putString(WakeWordService.KEY_CITY, c.target).apply();
                    s.remember(heard, "city set to " + c.target);
                    s.say("Okay Boss, I'll use " + c.target + " for the weather.", s::endInteraction);
                    return;
                }
                String nm = c.target.length() > 30 ? c.target.substring(0, 30) : c.target;
                nm = nm.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + nm.substring(1);
                WakeWordService.prefs(s).edit().putString(WakeWordService.KEY_NAME, nm).apply();
                s.remember(heard, "name set to " + nm);
                s.say("Okay, I'll call you " + nm + ".", s::endInteraction);
                return;
            }
            case CHANGE_VOICE: {
                if (!s.ttsReady || s.tts == null) { s.remember(heard, "voice: speech not ready"); s.endInteraction(); return; }
                List<android.speech.tts.Voice> vs = s.voices.jarvisVoices();
                if ("default".equals(c.target) || vs.isEmpty()) {
                    WakeWordService.prefs(s).edit().remove(WakeWordService.KEY_VOICE).apply();
                    s.tts.setLanguage(new Locale("en", "IN"));
                    s.remember(heard, "voice reset");
                    s.say(vs.isEmpty() ? "Boss, this phone has only one voice for Indian English." : "Okay Boss, back to my normal voice.", s::endInteraction);
                    return;
                }
                String cur = WakeWordService.prefs(s).getString(WakeWordService.KEY_VOICE, "");
                int i = 0;
                for (int k = 0; k < vs.size(); k++) if (vs.get(k).getName().equals(cur)) { i = k + 1; break; }
                android.speech.tts.Voice v = vs.get(i % vs.size());
                s.tts.setVoice(v);
                WakeWordService.prefs(s).edit().putString(WakeWordService.KEY_VOICE, v.getName()).apply();
                s.remember(heard, "voice " + (i % vs.size() + 1) + " of " + vs.size() + ": " + v.getName());
                s.say("This is voice " + (i % vs.size() + 1) + " of " + vs.size() + ", Boss. Say change your voice again to hear the next one.", s::endInteraction);
                return;
            }
            case SPEECH_SPEED: {
                float r = WakeWordService.prefs(s).getFloat(WakeWordService.KEY_RATE, 1.0f);
                r = "faster".equals(c.target) ? Math.min(2.0f, r + 0.2f) : "slower".equals(c.target) ? Math.max(0.6f, r - 0.2f) : 1.0f;
                WakeWordService.prefs(s).edit().putFloat(WakeWordService.KEY_RATE, r).apply();
                s.remember(heard, "speech rate " + r);
                s.say("Okay Boss, is this better?", s::endInteraction);
                return;
            }
            case WHATSAPP_CALL:
                if (c.target.matches("(?:him|her|them)") && s.recentPerson() != null) { execute(heard, new VoiceCommand(c.type, s.recentPerson().equals(WhatsAppChats.openPerson()) ? "" : s.recentPerson(), c.message), guesses, apps, fromBrain); return; } // "video call him": the open chat's own button, else the person last named
                if (!fromBrain && s.people.unknownPerson(c, guesses)) { brain(heard, guesses, apps); return; }
                s.people.whatsappCall(heard, c);
                return;
            case NOTE:
                try { Notes.add(s, c.message); s.remember(heard, "note saved"); s.say("Noted, Boss.", s::endInteraction); }
                catch (Exception e) { s.remember(heard, "note failed: " + e); s.say("Boss, I couldn't save the note.", s::endInteraction); }
                return;
            case READ_NOTES: s.remember(heard, "read notes"); s.say("last".equals(c.target) ? Notes.last(s) : Notes.speak(s, 5), s::endInteraction); return;
            case CLEAR_NOTES: new NoteCommands(s).delete(heard, c.target); return;
            case NAVIGATE: {
                final String place = c.target;
                // "take me to instagram": an installed app by that exact name is meant, not a place on the map.
                if (apps != null) for (AppMatcher.App a : apps) {
                    if (a.label.equalsIgnoreCase(place.trim())) { execute(heard, new VoiceCommand(VoiceCommand.Type.OPEN_APP, a.label), guesses, apps, fromBrain); return; }
                }
                s.remember(heard, "navigate to " + place);
                QuickAct.open(s, "Starting directions to " + place + ".", PhoneActions.navigate(place));
                return;
            }
            case WEATHER: {
                if (!GeminiClient.online(s)) { s.remember(heard, "weather offline"); s.say("Boss, internet is unavailable. I can still perform offline actions.", s::endInteraction); return; }
                String city = c.target.isEmpty() ? WakeWordService.prefs(s).getString(WakeWordService.KEY_CITY, "Hyderabad") : c.target;
                s.remember(heard, "weather " + city);
                s.updateNotification("Checking the weather…", false);
                NetAnswer.ask(s, "jarvis-weather", () -> Weather.now(city, "tomorrow".equals(c.message), heard), w -> s.say(w == null ? NetAnswer.TOO_SLOW : w, s::endInteraction));
                return;
            }
            case PHOTO: {
                boolean selfie = "selfie".equals(c.target);
                s.remember(heard, "photo" + (selfie ? " (selfie)" : ""));
                s.say(WhatsAppSender.running() ? "Smile, Boss. Three, two, one." : "Opening the camera, Boss.", () -> {
                    AppOpener.open(s, PhoneActions.camera(selfie));
                    // With Jarvis control on, press the shutter once the camera is ready.
                    if (WhatsAppSender.running()) s.main.postDelayed(() -> {
                        String t = WhatsAppSender.tap("shutter");
                        if (t == null) t = WhatsAppSender.tap("take photo");
                        if (t == null) t = WhatsAppSender.tap("capture");
                        s.remember(heard, t == null ? "camera opened; shutter not found: " + WhatsAppSender.describeScreen() : "photo taken (" + t + ")");
                    }, 3500);
                    s.endInteraction();
                });
                return;
            }
            case MESSAGES_FROM: {
                if (OpenChat.theirs(s, heard, c.target)) return;
                if (!JarvisNotifications.connected()) { s.remember(heard, "notification access off"); s.say(JarvisNotifications.unavailable(s), s::endInteraction); return; }
                String r = JarvisNotifications.readFrom(s, c.target, 4);
                s.remember(heard, "read messages from " + c.target);
                if (r != null && !r.startsWith("Boss, no new messages")) s.notePerson(c.target);
                s.say(r == null ? "Boss, I couldn't read notifications." : r, s::endInteraction);
                return;
            }
            case READ_NOTIFICATIONS: {
                if (OpenChat.count(c.message) > 0 && c.target.matches("|whatsapp") && OpenChat.read(s, heard, OpenChat.count(c.message))) return;
                if (!JarvisNotifications.connected()) { s.remember(heard, "notification access off"); s.say(JarvisNotifications.unavailable(s), s::endInteraction); return; }
                String r = JarvisNotifications.readRecent(s, c.target, OpenChat.count(c.message) > 0 ? OpenChat.count(c.message) : 5); // "read my last message": the newest only
                s.remember(heard, "read notifications" + (c.target.isEmpty() ? "" : " from " + c.target));
                s.say(r == null ? "Boss, I couldn't read notifications." : r, s::endInteraction);
                return;
            }
            case TIME: s.remember(heard, "time"); s.say(PhoneActions.time(), s::endInteraction); return;
            case SMS: if (s.talk.askTime(heard, c)) return; s.phoneJobs.run(heard, c); return;
            case CONTACT_ADD: case VIDEO: s.phoneJobs.run(heard, c); return;
            case MAIL: s.mail.run(heard, c); return;
            case INFO: case EMAIL: case MAP_SEARCH: case NEWS: case CAL_ADD: case RIDE: case OPEN_SCREEN: case CONNECT:
                s.everydayJobs.everyday(heard, c);
                return;
            case WORLD_TIME: s.remember(heard, "time in " + c.target); s.say(WorldClock.say(c.target, java.time.Instant.now(), java.time.ZoneId.systemDefault()), s::endInteraction); return;
            case DATE: s.remember(heard, "date"); s.say(PhoneActions.date(), s::endInteraction); return;
            case BATTERY: s.remember(heard, "battery"); s.say(PhoneActions.battery(s, heard), s::endInteraction); return;
            case VOLUME: { String r = PhoneActions.volume(s, c.target); s.remember(heard, "volume " + c.target); s.say(r, s::endInteraction); return; }
            case TORCH: { String r = PhoneActions.torch(s, "on".equals(c.target)); s.remember(heard, r); s.say(r, s::endInteraction); return; }
            case ALARM: {
                String[] hm = c.target.split(":");
                int h = Integer.parseInt(hm[0]), mi = Integer.parseInt(hm[1]);
                String when = String.format(java.util.Locale.ENGLISH, "%d:%02d %s", h % 12 == 0 ? 12 : h % 12, mi, h < 12 ? "AM" : "PM");
                s.remember(heard, "alarm " + when);
                QuickAct.open(s, "Alarm set for " + when + PhoneActions.repeatWords(c.message) + ", Boss.", PhoneActions.alarm(h, mi, c.message));
                return;
            }
            case TIMER: {
                int secs = Integer.parseInt(c.target);
                String len = secs % 3600 == 0 ? secs / 3600 + " hour" + (secs == 3600 ? "" : "s") : secs % 60 == 0 ? secs / 60 + " minute" + (secs == 60 ? "" : "s") : secs + " seconds";
                TimerLeft.remember(s, heard, "timer " + len); // logs it and keeps the line for "time left"
                QuickAct.open(s, "Timer for " + len + ", Boss.", PhoneActions.timer(secs));
                return;
            }
            case SETTINGS: {
                final String page = c.target;
                s.remember(heard, "settings " + page);
                boolean toggle = heard.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(turn|switch)\\b.*");
                QuickAct.open(s, toggle ? "Boss, Android doesn't let apps switch " + c.target + " by themselves. Opening its settings." : "Opening " + c.target + " settings.",
                        PhoneActions.settings(page));
                return;
            }
            case ASK_APP: {
                AppMatcher.App ai = AppMatcher.match(c.target, apps == null ? s.launcherApps() : apps);
                if (ai == null) { s.remember(heard, c.target + " not installed"); s.say("Boss, " + c.target + " is not installed.", s::endInteraction); return; }
                Intent share = PhoneActions.shareText(ai.packageName, c.message);
                if (s.getPackageManager().resolveActivity(share, 0) == null) { s.remember(heard, ai.label + " can't take text"); s.say("Boss, " + ai.label + " doesn't accept questions from other apps.", s::endInteraction); return; }
                s.remember(heard, "asked " + ai.label + ": " + c.message);
                s.say("Asking " + ai.label + ".", () -> { AppOpener.open(s, share); s.endInteraction(); });
                return;
            }
            case CALL_CONTROL: {
                if (c.target.startsWith("speaker") || c.target.endsWith("mute")) { callButton(heard, c.target); return; }
                String r = PhoneActions.callControl(s, c.target);
                s.remember(heard, "call " + c.target + (r == null ? "" : ": " + r));
                if (r == null) s.endInteraction(); else s.say(r, s::endInteraction);
                return;
            }
            case CALL:
                if (ScreenControl.shownNumber(c.target)) { // "call this number": the one on screen
                    if (!WhatsAppSender.running()) { s.remember(heard, "call the number on screen: Jarvis control is off"); s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
                    String n = ScreenControl.numberOn(ScreenGestures.shownText());
                    if (n == null) { s.remember(heard, "call: no number on screen"); s.say("Boss, I don't see a phone number on the screen.", s::endInteraction); return; }
                    s.people.callNumber(heard, n, n);
                    return;
                }
                // The user said WhatsApp (the brain may still answer CALL): only the WhatsApp call, never a phone call too.
                if (fromBrain && heard != null && VoiceCommand.WA_WORD.matcher(heard.toLowerCase(java.util.Locale.ROOT)).find()) {
                    s.people.whatsappCall(heard, new VoiceCommand(VoiceCommand.Type.WHATSAPP_CALL,
                            VoiceCommand.WA_WORD.matcher(c.target.toLowerCase(java.util.Locale.ROOT)).replaceAll(" ").replaceAll("\\s+", " ").trim(),
                            heard.toLowerCase(java.util.Locale.ROOT).contains("video") ? "video" : "voice"));
                    return;
                }
                // "call him" / "usko call karo" right after messaging or reading someone: that person (Jarvis still asks first).
                if (c.target.matches("(?:him|her|them)") && s.recentPerson() != null) { s.people.callSomeone(heard, s.recentPerson()); return; }
                if (!fromBrain && s.people.unknownPerson(c, guesses)) { brain(heard, guesses, apps); return; }
                s.people.callSomeone(heard, FixLast.preferredName(s, c.target)); SpeakerAfterCall.armIf(s, s.main, heard); // "call amma on speaker"
                return;
            case SEARCH: {
                // "search X" alone searches inside the app on screen (WhatsApp, Instagram, Claude, YouTube, Google...); on the home screen, or for a question, the web.
                String onScreen = WhatsAppSender.foregroundApp();
                final String fg = s.getPackageName().equals(onScreen) || onScreen != null && (WhatsAppSender.blocked(onScreen) || WhatsAppSender.payApp(onScreen)) ? null : onScreen; // never search inside a money app on screen
                final List<String> g0 = guesses;
                final List<AppMatcher.App> a0 = apps;
                if (c.message.isEmpty()) {
                    final VoiceCommand ask = c;
                    s.say("What should I search, Boss?", () -> s.listen(r -> {
                        String q = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
                        if (q.isEmpty() || VoiceCommand.parse(q).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "search cancelled"); s.say("Okay Boss.", s::endInteraction); return; }
                        execute(heard + " " + q, VoiceCommand.search(ask.target, q), g0, a0, true);
                    }));
                    return;
                }
                AppMatcher.App app = c.target.isEmpty() ? null : AppMatcher.match(c.target, apps);
                if (app != null && (AppMatcher.offLimits(app) || WhatsAppSender.blocked(app.packageName) || WhatsAppSender.payApp(app.packageName))) { // "search X in paytm": the web, never the payment app
                    execute(heard, VoiceCommand.search("", c.message + " on " + c.target), guesses, apps, true);
                    return;
                }
                // "search hotels in goa": Goa is no app on the phone, so the web gets the whole search instead of an error.
                final boolean noApp = !c.target.isEmpty() && app == null && !c.target.matches("(?:google|web|internet)");
                if (noApp) s.remember(heard, "app not found: " + c.target);
                final String query = noApp ? c.message + " in " + c.target : c.message;
                // Which app: the one named ("... on WhatsApp"), else the one on screen, else the web.
                String pkg = app != null ? app.packageName : c.target.isEmpty() && !SearchPlace.web(heard) && !AgentPrivacy.isHome(s, fg) ? fg : null;
                String where = app != null ? app.label : pkg != null ? s.appLabel(pkg) : "Google";
                if (VoiceCommand.wantsPlay(heard) && play(heard, c, pkg, query)) return;
                Intent search = Searches.knownApp(pkg) || pkg == null ? Searches.intent(s, pkg, query) : null;
                if (search != null && pkg == null && !GeminiClient.online(s)) { // Google would only show an empty page
                    s.remember(heard, "web search offline");
                    s.say("Boss, internet is unavailable, so I can't search for " + query + ".", s::endInteraction);
                    return;
                }
                if (search != null) {
                    Runnable page = () -> { s.remember(heard, "searched " + where + " for: " + query); QuickAct.open(s, "Searching " + query + " on " + where + ".", search); };
                    if (pkg != null || noApp || !Knowledge.number(s, heard, query, apps, page)) page.run(); // "gold rate today": the number is said
                    return;
                }
                if (!WhatsAppSender.running()) {
                    // Without Jarvis control: the app's own Android search, else open the app.
                    Intent std = Searches.intent(s, pkg, query);
                    Intent launch = std != null ? std : s.getPackageManager().getLaunchIntentForPackage(pkg);
                    s.remember(heard, std != null ? "searched " + where + " for: " + query : "search in " + where + ": Jarvis control is off");
                    QuickAct.act(s, std != null ? "Searching " + query + " on " + where + "." : "Boss, turn on Jarvis control under Basics to get started in Jarvis setup so I can search inside " + where + ".",
                            () -> { if (launch != null && (std != null || !pkg.equals(fg))) AppOpener.open(s, launch); }, s::endInteraction);
                    return;
                }
                final String target = pkg;
                Runnable inApp = () -> WhatsAppSender.searchInApp(query, result -> {
                    s.remember(heard, "search in " + where + " for: " + query + " -> " + result + ("searched".equals(result) || "asked".equals(result) ? "" : "; screen: " + WhatsAppSender.describeScreen()));
                    if ("searched".equals(result) || "asked".equals(result)) { s.endInteraction(); return; }
                    Intent std = Searches.intent(s, target, query);
                    if (std != null) { AppOpener.open(s, std); s.endInteraction(); return; }
                    if (c.target.isEmpty() && GeminiClient.online(s)) { Searches.offerWeb(s, heard, query, where); return; } // no app was named
                    s.say("Boss, I couldn't find the search in " + where + ".", s::endInteraction);
                });
                if (pkg.equals(fg)) { s.say("Searching " + query + " in " + where + ".", inApp); return; }
                // Named app that is not on screen: open it, give it time to load, then search inside.
                Intent launch = s.getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch == null) { s.remember(heard, where + " cannot be opened"); s.say("Boss, " + where + " cannot be opened.", s::endInteraction); return; }
                QuickAct.open(s, "Opening " + where + " and searching " + query + ".", launch, () -> searchOnceOpen(pkg, onScreen, false, inApp, () -> { // loads while Jarvis speaks
                    s.remember(heard, "search in " + where + ": it did not open in time");
                    s.say("Boss, " + where + " is taking too long to open, so I didn't search.", s::endInteraction);
                }));
                return;
            }
            case REPLY: {
                String who = s.recentPerson();
                execute(heard, VoiceCommand.message(who == null ? "someone" : who, c.message), guesses, apps, true); // nobody recent: asks who
                return;
            }
            case SEND_MESSAGE:
                if (c.message.isEmpty() && ChatWords.onlyOpens(heard)) { s.notePerson(c.target); s.people.openChat(heard, c.target, ""); return; } // "open WhatsApp and open Ravi's chat"
                // "tell him I'm coming" right after reading or messaging someone means that person.
                if (c.target.matches("(?:him|her|them)") && s.recentPerson() != null) { execute(heard, VoiceCommand.message(s.recentPerson(), c.message), guesses, apps, true); return; }
                if (NotificationReply.offer(s, heard, c)) return; // "reply to rahul saying yes": his notification's Reply box, asked first
                if (!PeopleActions.noOneNamed(c.target) && s.talk.askTime(heard, c)) return; // "… happy birthday tomorrow at 9 am"
                if (!fromBrain && s.people.unknownPerson(c, guesses)) { brain(heard, guesses, apps); return; }
                s.notePerson(c.target);
                s.people.sendMessage(heard, FixLast.preferred(s, c), guesses);
                return;
            case END_SESSION:
                s.remember(heard, "conversation ended");
                s.session.end();
                s.pending.clear();
                s.say("Okay Boss.", s::endInteraction);
                return;
            case STOP_LISTENING:
                s.remember(heard, "stopped listening");
                s.session.end();
                WakeWordService.prefs(s).edit().putBoolean(WakeWordService.KEY_ENABLED, false).apply();
                KeepAlive.cancel(s);
                s.say("Okay Boss. I have stopped listening.", s::stopSelf);
                return;
            case CANCEL:
                s.remember(heard, "thanks".equals(c.target) ? "thanked" : "cancelled");
                s.say("thanks".equals(c.target) ? (s.turn % 2 == 0 ? "Anytime, Boss." : "You're welcome, Boss.") : "Okay Boss.", s::endInteraction);
                return;
            default: {
                // Just an app name, like "Hotstar".
                for (String g : guesses) {
                    if (g == null || g.trim().isEmpty() || g.trim().split("\\s+").length > 3) continue;
                    AppMatcher.App app = AppMatcher.bareName(g, apps);
                    Intent launch = app == null ? null : s.getPackageManager().getLaunchIntentForPackage(app.packageName);
                    if (launch != null) {
                        s.talk.noteOpened(g);
                        s.remember(g, "opened " + app.label);
                        QuickAct.open(s, "Opening " + app.label + ".", launch);
                        return;
                    }
                }
                if (heard.isEmpty()) { s.remember(heard, "nothing understood"); s.say("Sorry Boss, I didn't catch that.", s::endInteraction); return; }
                VoiceCommand here = fromBrain ? null : OnScreen.send(heard); // "send hi" in an open chat
                if (here == null && !fromBrain) here = OnScreen.tap(heard, s.sessionListen); // "new chat", "go to the calls tab"
                if (here != null) { execute(heard, here, guesses, apps, false); return; }
                if (c.type == VoiceCommand.Type.UNKNOWN && NearCommand.take(s, heard, asHeard, guesses, apps, fromBrain)) return; // a known command heard slightly wrong ("turn of the torch"): no AI
                if (asHeard.askBrain) { brain(asHeard.target, java.util.Collections.singletonList(c.target), apps); return; }
                if (fromBrain) { s.remember(heard, "not understood"); s.say("Sorry Boss, I didn't understand that.", s::endInteraction); return; }
                brain(heard, guesses, apps);
            }
        }
    }

    /**
     * The "brain": Gemini reads what was said (all recognizer guesses) and picks one of Jarvis's
     * allowed actions, or answers the question. Its choice is checked by VoiceCommand.fromBrain, and
     * risky actions still ask first (calls, messages). Only words and app names are sent from here, never audio.
     */
    void brain(String heard, List<String> guesses, List<AppMatcher.App> apps) { brain(heard, guesses, apps, false); }

    /** secondTry = the AI already asked its one question for this request, so it doesn't ask again. */
    void brain(String heard, List<String> guesses, List<AppMatcher.App> apps, final boolean secondTry) {
        if (!secondTry && Knowledge.known(s, heard, guesses, apps)) return; // "capital of japan": the phone's own facts, with and without internet
        if (!GeminiClient.hasKey(s)) { NoKeyAnswer.handle(s, heard); return; } // "who is virat kohli": Wikipedia; other questions: Google
        if (!GeminiClient.online(s)) { s.remember(heard, "not a known command (offline)"); s.say("Boss, internet is unavailable. I can still perform offline actions.", s::endInteraction); return; }
        s.updateNotification("Thinking…", false);
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + 20000);
        List<String> names = new ArrayList<>();
        String fg = WhatsAppSender.foregroundApp(), onScreen = "";
        for (AppMatcher.App a : apps) {
            if (WhatsAppSender.blocked(a.packageName)) continue; // never tell Gemini which bank or payment apps you use
            names.add(a.label);
            if (a.packageName.equals(fg)) onScreen = a.label;
        }
        String kind = onScreen.isEmpty() ? "" : ScrollJobs.kind();
        final String screenApp = kind.isEmpty() ? onScreen : onScreen + " (" + kind + ")";
        final boolean overheard = s.sessionListen && !secondTry, asked = !overheard || RequestWords.request(heard);
        final List<AppMatcher.App> appList = apps;
        final String name = WakeWordService.prefs(s).getString(WakeWordService.KEY_NAME, "Boss"), city = WakeWordService.prefs(s).getString(WakeWordService.KEY_CITY, "Hyderabad");
        final String facts = s.phoneLocked() ? "" : Memory.forPrompt(s), lessons = s.phoneLocked() ? "" : Lessons.forPrompt(s, heard), // facts and lessons stay out while locked
                lessonFacts = s.phoneLocked() ? "" : Lessons.forCheck(s, guesses); // only the lesson for these words vouches for names and numbers
        final int myTurn = s.turn;
        VoiceBus.state("Thinking");
        final Runnable searching = () -> s.main.post(() -> s.updateNotification("Searching the web…", false));
        final Knowledge.Moment m = new Knowledge.Moment(name, city, facts, searching); m.lessons = lessons; m.lessonFacts = lessonFacts; m.app = screenApp; m.guesses = guesses; m.apps = names; m.overheard = overheard; m.again = secondTry;
        final LiveText early = Knowledge.takes(heard, m) ? null : Speed.searchEarly(s, heard, name, city); // a clear live question: search beside the brain
        s.ensureMic(); // "Hey Jarvis" can interrupt while waiting for Gemini
        final boolean[] late = {false}; // on very slow internet Jarvis says so, instead of the watchdog ending the turn without a word
        final Runnable tooSlow = () -> {
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
            late[0] = true;
            s.remember(heard, "brain unavailable: too slow" + (asked ? "" : "; nothing said, it may be talk in the room"));
            if (asked) s.say(GeminiClient.problemText(GeminiClient.Problem.TIMEOUT, AiProvider.currentProvider(s)), s::endInteraction); else s.endInteraction();
        };
        s.main.postDelayed(tooSlow, asked ? NetAnswer.AI_LIMIT_MS : 8000); // Jarvis can't hear the next command while it waits for the AI
        new Thread(() -> {
            GeminiClient.Brain r = Knowledge.understand(s, heard, m); // a question the short way, everything else to the brain
            // A web answer comes back once its first sentence is in; the rest streams while Jarvis speaks.
            final LiveText liveAnswer = Speed.liveAnswer(s, r, early, heard, name, city, searching);
            s.main.post(() -> {
                s.main.removeCallbacks(tooSlow);
                if (late[0] || s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) { if (liveAnswer != null) liveAnswer.cancel(); if (r != null && r.spoken != null) r.spoken.cancel(); return; } // interrupted by a new command
                if (r != null && r.spoken != null) { s.remember(heard, "answered (spoken as it arrived)"); s.speech.live(r.spoken, () -> s.followUp(appList)); return; } if (r == null && liveAnswer != null) { s.remember(heard, "answered (live, brain unavailable)"); s.speech.live(liveAnswer, () -> s.followUp(appList)); return; }
                if (r == null) {
                    s.remember(heard, "brain unavailable: " + GeminiClient.lastProblem + (asked ? "" : "; nothing said, it may be talk in the room"));
                    if (asked) s.say(GeminiClient.problemText(), s::endInteraction); else s.endInteraction();
                    return;
                }
                if (r.notForMe()) { s.remember(heard, "ignored: the AI says it wasn't meant for Jarvis"); s.endInteraction(); return; }
                List<VoiceCommand> steps = new ArrayList<>();
                int invalid = 0;
                for (String[] x : r.actions) {
                    VoiceCommand bc = VoiceCommand.fromBrain(x[0], x[1], x[2]);
                    if (bc == null) { s.remember(heard, "brain gave invalid step " + x[0] + " " + x[1]); invalid++; continue; }
                    VoiceCommand last = steps.isEmpty() ? null : steps.get(steps.size() - 1); // "open YouTube", then a search with no app named: there, not on the web
                    if (last != null && last.type == VoiceCommand.Type.OPEN_APP && bc.type == VoiceCommand.Type.SEARCH && bc.target.isEmpty()) bc = VoiceCommand.search(last.target, bc.message);
                    steps.add(bc);
                }
                // It chose something Jarvis has no action for: the screen agent looks at the screen and does it there.
                if (steps.isEmpty() && invalid > 0 && r.answer.isEmpty() && !overheard && WhatsAppSender.running() && !AgentRules.saysSecret(heard)) { steps.add(new VoiceCommand(VoiceCommand.Type.SCREEN_TASK, "", heard)); invalid = 0; }
                // The AI asked its own question (it needs a name, a time, an amount ...): ask it, then think again with the answer.
                if (steps.isEmpty() && invalid == 0 && !r.question.isEmpty() && liveAnswer == null) {
                    if (secondTry) { s.remember(heard, "still unclear after asking"); s.say("Sorry Boss, I'm still not sure. Please say the whole request again.", s::endInteraction); return; }
                    plans.clarify(heard, guesses, appList, r.question);
                    return;
                }
                if (steps.isEmpty() && liveAnswer != null) { s.remember(heard, "answered (live)"); s.speech.live(liveAnswer, () -> s.followUp(appList)); return; }
                if (liveAnswer != null) liveAnswer.cancel();
                if (steps.isEmpty()) {
                    String ans = r.answer;
                    s.remember(heard, "answered");
                    GeminiClient.noteSpoken(ans);
                    if (ans.isEmpty() && r.live && invalid == 0) { s.say("Boss, I couldn't look that up on the web right now.", s::endInteraction); return; }
                    if (ans.isEmpty()) { s.say(invalid > 0 ? "Sorry Boss, I couldn't do that. Please say it another way." : "Sorry Boss, I didn't understand that.", s::endInteraction); return; }
                    s.say(ans, () -> s.followUp(appList));
                    return;
                }
                // Self-check before acting: times, numbers and names must match the words heard; unsure plans are read back.
                PlanCheck.Verdict v = PlanCheck.check(guesses, steps, r.confidence, r.question, s.recentPerson(), lessonFacts.isEmpty() ? facts : facts + "\n" + lessonFacts);
                if (invalid > 0) v.skipped.add(invalid == 1 ? "I couldn't do one part of that." : "I couldn't do " + invalid + " parts of that.");
                s.remember(heard, "understood as " + PlanRunner.plan(steps) + " (confidence " + Math.round(r.confidence * 100) + "%)"
                        + (v.ask != null ? "; asking: " + v.ask : v.confirm != null ? "; confirming" : "") + (v.skipped.isEmpty() ? "" : "; skipped: " + v.skippedNote()));
                plans.act(heard, v, steps, guesses, appList, secondTry);
            });
        }, "jarvis-brain").start();
    }
}
