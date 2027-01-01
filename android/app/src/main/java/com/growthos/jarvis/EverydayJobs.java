package com.growthos.jarvis;

import android.content.Intent;
import java.util.List;
import java.util.Locale;

/**
 * Everyday phone tasks for {@link WakeWordService} (the commands {@link Everyday} understands), plus helpers.
 * Runs on the service's main thread only.
 */
final class EverydayJobs {
    private final WakeWordService s;

    EverydayJobs(WakeWordService s) { this.s = s; }

    static final String ROUND12_SORRY = "Sorry Boss, I couldn't work that out.";

    /** "fun:...", "handy:...", "daily12:...", "extra12:...", "more:...": the round 12 answers (null: no). */
    static boolean isRound12(String target) {
        return target != null && (target.startsWith("fun:") || target.startsWith("handy:") || target.startsWith("daily12:")
                || target.startsWith("extra12:") || target.startsWith("more:") || target.startsWith("voice13:") || target.startsWith("moto14:")
                || target.equals(ClearHistory.TARGET));
    }

    /**
     * The round 12 answers (stopwatch, countdown, named timer, good night, next alarm, dates, tip/split...). They run on the
     * main thread, so a payload one of them can't read (a number too big, a missing part) says sorry instead of stopping
     * Jarvis. A missing message counts as empty. False when the target is none of these.
     */
    private boolean round12(String heard, VoiceCommand c, Runnable done) {
        String t = c.target, msg = c.message == null ? "" : c.message;
        if (!isRound12(t)) return false;
        try {
            if (t.startsWith("fun:")) FunVoiceJobs.run(s, heard, t, msg, done);
            else if (t.startsWith("handy:every:") && Intervals.save(s, heard, t.substring(12), msg, done)) { /* saved and said */ }
            else if (t.startsWith("handy:")) { s.remember(heard, t.substring(6)); s.say(HandyVoice.answer(c.target, c.message), done); }
            else if (t.startsWith("daily12:")) Daily12Jobs.run(s, heard, t, done);
            else if (t.startsWith("voice13:")) Voice13.run(s, heard, t, msg, done);
            else if (t.startsWith("moto14:")) Moto14.run(s, heard, t, msg, done);
            else if (t.equals(ClearHistory.TARGET)) ClearHistory.ask(s, heard, done);
            else if (t.startsWith("extra12:")) { s.remember(heard, t.substring(8)); s.say(Extra12.answer(t, msg, java.time.LocalDateTime.now()), done); }
            else { s.remember(heard, t.substring(5)); s.say(MoreAnswers.answer(t, heard, java.time.LocalDate.now()), done); }
        } catch (RuntimeException ex) {
            ErrorLog.ignored("EverydayJobs.round12", ex);
            s.remember(heard, "answer failed: " + t);
            s.say(ROUND12_SORRY, done);
        }
        return true;
    }

    /** Everyday jobs: storage, e-mail, places, how far, news, calendar, cabs, recorder/wallpaper/QR screens, Wi-Fi/Bluetooth. */
    void everyday(String heard, VoiceCommand c) {
        final int myTurn = s.turn;
        Runnable done = s::endInteraction;
        switch (c.type) {
            case INFO: {
                if (c.target.equals("timer_left")) { timerLeft(heard, c.message == null ? "" : c.message); return; }
                if (Talk12.run(s, heard, c, done)) return; // "say that slower": slow down and say it again
                if (round12(heard, c, done)) return;
                if (c.target.equals("now_playing")) { s.remember(heard, "now playing"); s.say(NowPlaying.tell(s), done); return; }
                if (c.target.startsWith("shuffle:") || c.target.startsWith("repeat_song:")) {
                    String r = c.target.startsWith("shuffle:") ? NewMediaShuffle.shuffle(s, !c.target.endsWith(":off"), c.target.endsWith(":play"))
                            : NewMediaShuffle.repeat(s, c.target.substring(c.target.indexOf(':') + 1));
                    s.remember(heard, "media " + c.target);
                    s.say(r, done);
                    return;
                }
                android.os.StatFs st = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
                s.remember(heard, "storage");
                s.say(Everyday.storageWords(st.getAvailableBytes(), st.getTotalBytes()), done);
                return;
            }
            case EMAIL: {
                String to = "", name = "";
                if (!c.target.isEmpty()) {
                    if (c.target.contains("@")) to = c.target.replace(" ", "");
                    else {
                        if (!Contacts.allowed(s)) { s.say("Boss, please allow contacts under Basics to get started in Jarvis setup so I can find e-mail addresses.", done); return; }
                        AppMatcher.App p = AppMatcher.matchName(c.target, Contacts.withEmails(s));
                        if (p == null) { s.remember(heard, "no e-mail for " + c.target); s.say("Boss, I couldn't find an e-mail address for " + c.target + " in your contacts.", done); return; }
                        to = p.packageName; name = p.label;
                    }
                }
                Intent mail = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + to)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!to.isEmpty()) mail.putExtra(Intent.EXTRA_EMAIL, new String[]{to});
                if (!c.message.isEmpty()) mail.putExtra(Intent.EXTRA_SUBJECT, Everyday.subject(c.message)).putExtra(Intent.EXTRA_TEXT, c.message.substring(0, 1).toUpperCase(Locale.ROOT) + c.message.substring(1));
                s.remember(heard, "e-mail draft" + (name.isEmpty() ? "" : " to " + name));
                AppOpener.open(s, mail);
                String manual = "Here's the e-mail" + (name.isEmpty() ? "" : " to " + name) + ". Check it and tap send, Boss.";
                if (to.isEmpty() || c.message.isEmpty()) { s.say(manual, done); return; } // something to fill in by hand
                final String who = name.isEmpty() ? to : name;
                s.main.postDelayed(() -> InApp.confirmSend(s, heard, "E-mail to " + who + ": " + c.message + ". Send it, Boss?",
                        "E-mail sent to " + who + ", Boss.", manual, "send"), InApp.OPEN_DELAY_MS);
                return;
            }
            case MAP_SEARCH: {
                if ("here".equals(c.target)) { // "where am i": the map at the phone's location (Maps finds it; KALKI needs no location permission)
                    s.remember(heard, "where am i");
                    // Google Maps opens on the blue dot by itself; a "my location" search only finds places with that name.
                    Intent maps = s.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.maps");
                    AppOpener.open(s, (maps != null ? maps : new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    s.say("Here's where you are on the map, Boss.", done);
                    return;
                }
                boolean route = c.target.startsWith("dir:");
                String place = route ? c.target.substring(4) : c.target;
                if (route && SpokenSearch.distance(place) && GeminiClient.hasKey(s) && GeminiClient.online(s)) { Knowledge.look(s, heard, heard, s.launcherApps()); return; } // "how far is vijayawada from hyderabad": said, no map
                String[] to = TravelMode.split(place.replaceFirst("\\s+from\\s+.+$", "")); // "how far is charminar by bus": the way to go isn't part of the place
                android.net.Uri u = route ? android.net.Uri.parse("https://www.google.com/maps/dir/?api=1" + TravelMode.param(to[1]) + "&destination=" + android.net.Uri.encode(to[0])
                        + (place.matches(".+\\sfrom\\s+.+") ? "&origin=" + android.net.Uri.encode(place.replaceFirst("^.+?\\s+from\\s+", "")) : ""))
                        : android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(place));
                s.remember(heard, (route ? "route to " : "nearby ") + place);
                AppOpener.open(s, new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                s.say(route ? "Here's the way to " + place + " and how long it takes, Boss." : "Here are " + place + " near you, Boss.", done);
                return;
            }
            case NEWS: {
                if (!GeminiClient.online(s)) { s.say("Boss, I need internet for the news.", done); return; }
                s.updateNotification("Getting the news…", false);
                final String topic = c.target;
                NetAnswer.ask(s, "jarvis-news", () -> {
                    try { return Everyday.newsWords(topic, Everyday.headlines(Everyday.page(Everyday.newsUrl(topic)), 5)); }
                    catch (java.io.IOException e) {
                        ErrorLog.ignored("EverydayJobs.news", e);
                        return Weather.offline(e) || e instanceof java.net.SocketTimeoutException ? NetAnswer.why(e) : Everyday.newsWords(topic, Everyday.headlines(LookUp.instead(topic), 5));
                    }
                }, said -> {
                    s.remember(heard, "news " + topic + (said == null ? ": too slow" : ""));
                    s.say(said == null ? NetAnswer.TOO_SLOW : said, done);
                });
                return;
            }
            case CAL_ADD: {
                Intent ev = new Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!c.message.isEmpty()) ev.putExtra(android.provider.CalendarContract.Events.TITLE, WakeWordService.cap(c.message));
                String when = "";
                if (!c.target.isEmpty()) {
                    String[] lasts = c.target.split("\\+"); // "tomorrow 17:00+90"
                    long now = System.currentTimeMillis(), at = Reminders.next(lasts[0], now)[0];
                    ev.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, at).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, at + (lasts.length > 1 ? Integer.parseInt(lasts[1]) : 60) * 60_000L);
                    when = " for " + Reminders.when(at, "none", now);
                }
                s.remember(heard, "calendar event " + c.message + when);
                AppOpener.open(s, ev);
                if (c.message.isEmpty() || when.isEmpty()) { s.say("Here's the event" + when + ". Fill it in and tap save, Boss.", done); return; }
                InApp.tapSoon(s, heard, InApp.OPEN_DELAY_MS, "Added " + c.message + " to your calendar" + when + ", Boss.",
                        "Here's the event" + when + ". Tap save, Boss.", "save", "done");
                return;
            }
            case RIDE: {
                String[][] apps = {{"uber", "com.ubercab"}, {"ola", "com.olacabs.customer"}, {"rapido", "com.rapido.passenger"}};
                String[] named = rideApp(c.target, c.message); // "a cab to the airport on uber": Uber, to "the airport"
                String want = named[0], dest = named[1];
                String pick = null, pkg = null;
                for (String[] a : apps) if ((want.isEmpty() || want.equals(a[0])) && installed(a[1])) { pick = a[0]; pkg = a[1]; break; }
                Intent go;
                if ("uber".equals(pick)) {
                    go = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://m.uber.com/ul/?action=setPickup&pickup=my_location"
                            + (dest.isEmpty() ? "" : "&dropoff[formatted_address]=" + android.net.Uri.encode(dest)))).setPackage(pkg);
                } else if (pkg != null) {
                    go = s.getPackageManager().getLaunchIntentForPackage(pkg);
                } else if (!dest.isEmpty()) { // no cab app: the route in Maps
                    go = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=" + android.net.Uri.encode(dest)));
                } else go = null;
                if (go == null) { s.say("Boss, " + (want.isEmpty() ? "no cab app is" : want + " isn't") + " installed.", done); return; }
                s.remember(heard, "ride " + (pick == null ? "maps" : pick) + " to " + dest);
                AppOpener.open(s, go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                String app = pick == null ? "Maps" : pick.substring(0, 1).toUpperCase(Locale.ROOT) + pick.substring(1);
                s.say(pick == null ? "Boss, " + (want.isEmpty() ? "no cab app is" : want + " isn't") + " installed. Here's the route in Maps."
                        : "Opening " + app + (dest.isEmpty() ? "" : " to " + dest) + ". " + ("uber".equals(pick) || dest.isEmpty() ? "" : "Say: type " + dest + " in the search bar. ") + "Check the fare and book it yourself, Boss.", done);
                return;
            }
            case OPEN_SCREEN: {
                String k = c.target;
                if (k.equals("screen_record")) { s.screens.screenRecord(heard, myTurn); return; }
                if (k.startsWith("notif:")) { NewAppNotifications.open(s, heard, k.substring(6), done); return; }
                Intent i;
                String words;
                switch (k) {
                    case "recorder": i = new Intent(android.provider.MediaStore.Audio.Media.RECORD_SOUND_ACTION); words = "Here's the recorder. Tap record, Boss."; break;
                    case "wallpaper": i = Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Set wallpaper"); words = "Pick a wallpaper, Boss."; break;
                    case "sound": i = new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS); words = "Ringtones are here, Boss."; break;
                    case "font": i = new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS); words = "Font size is on this Display page, Boss."; break;
                    case "downloads": i = new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS); words = "Here are your downloads, Boss."; break;
                    case "screen_time": {
                        // Digital Wellbeing's own page where the phone has it; else Settings, where it is listed.
                        i = new Intent(Intent.ACTION_MAIN).setClassName("com.google.android.apps.wellbeing", "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity");
                        if (i.resolveActivity(s.getPackageManager()) == null) { i = new Intent(android.provider.Settings.ACTION_SETTINGS); words = "Screen time is under Digital Wellbeing in Settings, Boss."; }
                        else words = "Here's your screen time, Boss.";
                        break;
                    }
                    case "qr": {
                        AppMatcher.App lens = AppMatcher.match("google lens", s.launcherApps());
                        i = lens != null ? s.getPackageManager().getLaunchIntentForPackage(lens.packageName) : new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
                        words = "Point the camera at the code, Boss.";
                        break;
                    }
                    default: i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY); words = "Here are your photos, Boss."; // gallery
                }
                if (i == null) { s.say("Boss, I couldn't open that.", done); return; }
                s.remember(heard, "opened " + k);
                AppOpener.open(s, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                s.say(words, done);
                return;
            }
            default: { // CONNECT
                final boolean bt = c.target.equals("bluetooth");
                final String name = c.message;
                Intent page = new Intent(bt ? android.provider.Settings.ACTION_BLUETOOTH_SETTINGS : android.provider.Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                android.content.pm.ResolveInfo ri = s.getPackageManager().resolveActivity(page, 0);
                final String settingsPkg = ri == null || ri.activityInfo == null ? null : ri.activityInfo.packageName;
                AppOpener.open(s, page);
                if (!WhatsAppSender.running()) { s.say("Tap " + name + " in the list, Boss.", done); return; }
                // Goes as soon as the page is in front and lists the name (at most the old 1.8 s), never on the screen before it.
                WaitUntil.then(s.main, 1800, () -> settingsPkg != null && settingsPkg.equals(WhatsAppSender.foregroundApp()) && Everyday.pickRow(ScreenGestures.shownText(), name, bt) != null, () -> {
                    if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
                    String row = Everyday.pickRow(ScreenGestures.shownText(), name, bt);
                    if (row == null) { s.remember(heard, "connect: " + name + " not listed"); s.say("Boss, I don't see " + name + " in the list. " + (bt ? "Is it switched on and paired?" : "Is Wi-Fi on?"), done); return; }
                    String hit = WhatsAppSender.tap(row);
                    s.remember(heard, hit == null ? "connect: could not tap " + row : "connect: tapped " + row);
                    s.say(hit == null ? "Boss, I couldn't tap " + row + "." : bt ? "Connecting to " + row + ", Boss." : "Joining " + row + ". If it asks for the password, type it yourself, Boss.", done);
                });
            }
        }
    }

    /** "How much time is left on the timer?": from the log of timers Jarvis set, else the Clock's own timers screen. */
    private void timerLeft(String heard, String name) {
        android.content.SharedPreferences p = WakeWordService.prefs(s);
        String today = java.time.LocalDate.now().toString(), log = p.getString(WakeWordService.KEY_COMMAND_LOG, "");
        // The log keeps 50 lines, so the timer's line is kept too (for today) and read after the newer lines.
        String kept = p.getString(TimerLeft.KEY_KEPT, "");
        String line = TimerLeft.timerLine(log);
        if (line != null) p.edit().putString(TimerLeft.KEY_KEPT, today + "|" + line).apply();
        else if (kept.startsWith(today + "|")) log = log + "\n" + kept.substring(today.length() + 1);
        String r = TimerLeft.words(log, java.time.LocalTime.now(), name);
        if (r != null) { s.remember(heard, "timer left"); s.say(r, s::endInteraction); return; }
        s.remember(heard, "timer left: none known, showing timers");
        AppOpener.open(s, new Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        s.say("Boss, I didn't set a timer that's still running. Here are the Clock's timers.", s::endInteraction);
    }

    boolean installed(String pkg) {
        try { s.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    /** "my email", "my address": what you told me to remember (null if not told); any other words as they are. */
    String mine(String words) {
        if (!Memory.isDetail(words)) return words;
        String v = Memory.valueOf(Memory.all(s), words);
        if (v == null && words.trim().toLowerCase(Locale.ROOT).matches("my (?:full )?name")) {
            String n = WakeWordService.prefs(s).getString(WakeWordService.KEY_NAME, "");
            if (!n.isEmpty() && !n.equalsIgnoreCase("boss")) v = n;
        }
        return v;
    }

    void sayNotRemembered(String what) {
        String thing = what.trim().replaceFirst("(?i)^(?:my|our)\\s+", "");
        s.say("Boss, you haven't told me your " + thing + " yet. Say: remember my " + thing + " is, and then it.", s::endInteraction);
    }

    private static final Pattern RIDE_APP = Pattern.compile("^(.*?)\\s*\\b(?:on|via|using|with|in|through|from)\\s+(uber|ola|rapido)(?:\\s+app)?$");

    /** {app, destination}: the app named at the end of the destination ("airport on uber") wins when none was named. */
    static String[] rideApp(String target, String message) {
        String app = target == null ? "" : target, dest = message == null ? "" : message.trim();
        Matcher m = RIDE_APP.matcher(dest.toLowerCase(Locale.ROOT));
        if (m.matches()) { if (app.isEmpty()) app = m.group(2); dest = dest.substring(0, m.group(1).length()).trim(); }
        return new String[]{app, dest};
    }
}
