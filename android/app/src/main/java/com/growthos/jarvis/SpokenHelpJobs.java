package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import java.util.List;

/** Runs {@link SpokenHelp} for {@link CommandRunner}: the short help with its examples card, and the spoken setup check. */
final class SpokenHelpJobs {
    private SpokenHelpJobs() { }

    private static final String CHANNEL = "jarvis_help";
    private static final int NOTIFICATION_ID = 4417;

    /** "what can you do": a few sentences, and the examples by group in a notification (when notifications are allowed). */
    static void help(WakeWordService s, String heard) {
        s.remember(heard, "help");
        boolean card = showCard(s);
        s.say(SpokenHelp.spoken(GeminiClient.hasKey(s), card), s::endInteraction);
    }

    /** READINESS: "open" opens the setup screen, "check" (and questions) only speaks, "finish the setup" speaks and opens the next page. */
    static void readiness(WakeWordService s, String heard, VoiceCommand c) {
        String target = c.target == null ? "" : c.target;
        List<Readiness.Item> items = Readiness.check(s);
        if (target.startsWith(SpokenHelp.OPEN)) {
            String asked = target.length() > SpokenHelp.OPEN.length() ? target.substring(SpokenHelp.OPEN.length() + 1) : "";
            List<Readiness.Item> todo = SetupHealth.spokenOrder(items);
            String section = asked.isEmpty() ? SetupHealth.sectionToOpen(items) : asked;
            String line = asked.isEmpty() && !todo.isEmpty() ? SetupHealth.shortFix(todo.get(0).key) : "";
            s.remember(heard, "open setup" + (section.isEmpty() ? "" : " at " + section));
            s.say(SpokenHelp.openWords(section, line), () -> { openSetup(s, section); s.endInteraction(); });
            return;
        }
        if (!SpokenHelp.fixMode(target, heard)) {
            s.remember(heard, "setup check: " + (SetupHealth.steps(items).isEmpty() ? "all ready" : SetupHealth.steps(items).size() + " missing"));
            s.say(SetupHealth.spokenCheck(items) + (SetupHealth.sectionToOpen(items).isEmpty() && LiveTalk.needsKey(s) ? " " + LiveTalk.KEY_HINT : ""), s::endInteraction);
            return;
        }
        List<Readiness.Item> todo = SetupHealth.spokenOrder(items);
        if (!todo.isEmpty() && todo.get(0).key.equals("wake")) { // asked by voice: switching listening on is what they want
            WakeWordService.setEnabled(s, true);
            items = Readiness.check(s);
            todo = SetupHealth.spokenOrder(items);
        }
        final Readiness.Item next = todo.isEmpty() ? null : todo.get(0);
        s.remember(heard, "setup check: " + (next == null ? "all ready" : "next " + next.key));
        s.say(SetupHealth.spokenNext(items) + (next == null ? "" : " Opening it now."), () -> {
            if (next != null) {
                Intent i = Readiness.fix(s, next.key);
                if (i != null) AppOpener.open(s, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                else openSetup(s, SetupHealth.section(next.key));
            }
            s.endInteraction();
        });
    }

    /** The setup screen, with one section opened and scrolled to ("" for the top). */
    static void openSetup(Context c, String section) {
        Intent i = new Intent(c, AssistantSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (section != null && !section.isEmpty()) i.putExtra(AssistantSetupActivity.EXTRA_SECTION, section);
        AppOpener.open(c, i);
    }

    /** The examples card. False when notifications are off, so the spoken answer doesn't point to it. */
    private static boolean showCard(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null || !nm.areNotificationsEnabled()) return false;
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Jarvis help", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(c, NOTIFICATION_ID, new Intent(c, AssistantSetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            String text = SpokenHelp.cardText();
            Notification n = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                    .setContentTitle(SpokenHelp.CARD_TITLE).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(open).setAutoCancel(true).build();
            nm.notify(NOTIFICATION_ID, n);
            return true;
        } catch (RuntimeException e) { // SecurityException when notifications aren't allowed
            ErrorLog.ignored("SpokenHelpJobs.showCard", e);
            return false;
        }
    }
}
