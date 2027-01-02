package com.growthos.jarvis;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/**
 * "Brief me every morning at 7": a proactive daily briefing.
 *
 * It is one daily routine in {@link AutomationStore} (so it survives reboots like every KALKI reminder).
 * When it fires, KALKI builds the same briefing as "brief me" (time, battery, calendar, next alarm, notes,
 * plus the weather when online), shows it as a notification, and says it aloud if Jarvis is listening and
 * speaking won't disturb: not in a call, not on silent or vibrate. On a locked phone it only says the
 * briefing is ready, because calendar details stay private on the lock screen; it is told at the unlock ({@link MorningBrief}).
 */
final class DailyBriefing {
    static final String ID = "daily-briefing", KIND = "briefing";
    private static final String CHANNEL = "kalki_briefing";
    static final int NOTIFICATION_ID = 814;
    private static final long WEATHER_WAIT_MS = 20000L;
    private DailyBriefing() { }

    /** Next time h:m happens after `now` (today if still ahead, else tomorrow). */
    static long nextAt(long now, int hour, int minute) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= now) cal.add(Calendar.DAY_OF_YEAR, 1);
        return cal.getTimeInMillis();
    }

    /** "7:05 AM" */
    static String spokenTime(int hour, int minute) {
        return String.format(Locale.ENGLISH, "%d:%02d %s", hour % 12 == 0 ? 12 : hour % 12, minute, hour < 12 ? "AM" : "PM");
    }

    /** Sets (or moves) the daily briefing. Returns true if Android will run it exactly on time. */
    static boolean set(Context c, int hour, int minute) throws Exception {
        long now = System.currentTimeMillis();
        JSONObject r = new JSONObject().put("id", ID).put("text", "Daily briefing at " + spokenTime(hour, minute))
                .put("at", nextAt(now, hour, minute)).put("repeat", "daily").put("kind", KIND).put("createdAt", now)
                .put(ClockTimes.CLOCK, String.format(Locale.ROOT, "%02d:%02d", hour, minute)); // stays at this clock time after travel
        return AutomationStore.put(c, r);
    }

    static boolean cancel(Context c) { return AutomationStore.remove(c, ID); }

    /** The briefing's alarm fired. Builds and delivers it off the main thread (weather needs the internet). */
    static void fire(Context c, BroadcastReceiver.PendingResult done) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try { deliver(app, build(app)); }
            catch (Exception ex) { ErrorLog.ignored("DailyBriefing.Thread", ex); /* never crash the alarm */ }
            finally { if (done != null) done.finish(); }
        }, "kalki-daily-briefing").start();
    }

    private static String build(Context c) throws InterruptedException {
        String name = WakeWordService.prefs(c).getString(WakeWordService.KEY_NAME, "Boss");
        String base = Extras.briefing(c, name);
        if (!GeminiClient.online(c)) return base;
        String city = WakeWordService.prefs(c).getString(WakeWordService.KEY_CITY, "Hyderabad");
        final String[] weather = new String[1]; // a failed lookup is left out, not read out as an apology
        final List<String> heads = new java.util.concurrent.CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> weather[0] = Weather.dayOrNull(city, false), "kalki-briefing-weather");
        Thread n = new Thread(() -> heads.addAll(Everyday.headlines(Everyday.fetch(Everyday.newsUrl("")), 3)), "kalki-briefing-news");
        t.start(); n.start();
        t.join(WEATHER_WAIT_MS); // a slow network must not hold up the briefing
        n.join(Math.max(1, WEATHER_WAIT_MS / 2));
        return withNews(weather[0] == null ? base : base + " " + weather[0], new java.util.ArrayList<>(heads));
    }

    /** The morning briefing ends with the top headlines, when there are any. */
    static String withNews(String briefing, List<String> heads) {
        if (heads == null || heads.isEmpty()) return briefing;
        StringBuilder b = new StringBuilder(briefing).append(" In the news: ");
        for (int i = 0; i < heads.size(); i++) b.append(heads.get(i)).append(i == heads.size() - 1 ? "." : ". ");
        return b.toString();
    }

    /** The briefing of now on the screen only (the sound is off). */
    static void show(Context c) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try { notice(app, build(app)); } catch (Exception ex) { ErrorLog.ignored("DailyBriefing.show", ex); }
        }, "kalki-briefing-shown").start();
    }

    private static void notice(Context c, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KALKI daily briefing", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(c, NOTIFICATION_ID, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            // On the lock screen only "briefing ready" shows; the details need an unlock.
            Notification hidden = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                    .setContentTitle("Your KALKI briefing is ready").setContentText("Unlock to read it.").build();
            Notification n = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                    .setContentTitle("Your KALKI briefing").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                    .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(hidden)
                    .setCategory(Notification.CATEGORY_REMINDER).setContentIntent(open).setAutoCancel(true).build();
            try { nm.notify(NOTIFICATION_ID, n); } catch (SecurityException ex) { ErrorLog.ignored("DailyBriefing.deliver", ex); /* notifications are off */ }
        }
    }

    private static void deliver(Context c, String text) {
        notice(c, text);
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        boolean locked = km != null && km.isKeyguardLocked();
        MorningBrief.timed(c);
        if (WakeWordService.running && locked) MorningBrief.hold(c); // told at the unlock
        if (!WakeWordService.running || !quietToSpeak(c)) return;
        String name = WakeWordService.prefs(c).getString(WakeWordService.KEY_NAME, "Boss");
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String hello = h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
        WakeWordService.announce(locked ? hello + " " + name + ". Your briefing is ready. Unlock your phone and I'll tell you." : text);
    }

    /** Speaking is fine: not in a call, ringer on normal, nothing else playing. */
    static boolean quietToSpeak(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return am != null && am.getMode() == AudioManager.MODE_NORMAL && am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL && !am.isMusicActive();
    }
}
