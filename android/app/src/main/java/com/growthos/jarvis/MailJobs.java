package com.growthos.jarvis;

import android.content.Intent;
import java.util.List;

/**
 * E-mails for {@link WakeWordService}: opens Gmail and reads only who each mail is from and its subject; when asked
 * ("open the second mail", "open the mail from Amazon"), opens that mail and reads all of it, scrolling as it goes.
 * Without Jarvis control it reads Gmail's notifications instead. Runs on the service's main thread only.
 */
final class MailJobs {
    private final WakeWordService s;

    MailJobs(WakeWordService s) { this.s = s; }

    void run(String heard, VoiceCommand c) {
        String what = c.target;
        if (s.phoneLocked()) { s.say("Boss, please unlock your phone first.", s::endInteraction); return; }
        if (!WhatsAppSender.running()) {
            if (what.equals("list") && JarvisNotifications.connected()) { // no screen control: the mail notifications have sender and subject
                String r = JarvisNotifications.readRecent(s, "gmail", Mail.TITLES);
                s.remember(heard, "mail titles from notifications");
                s.say((r == null ? "Boss, I couldn't read your mails." : r) + " Turn on Jarvis control under Basics to get started in Jarvis setup so I can open a mail and read all of it.", s::endInteraction);
                return;
            }
            s.remember(heard, "mail: Jarvis control is off");
            s.say(WakeWordService.CONTROL_OFF, s::endInteraction);
            return;
        }
        final int myTurn = s.turn;
        if (what.equals("read")) { s.remember(heard, "read the open mail"); s.screens.readOn(new java.util.HashSet<>(), 0, myTurn); return; }
        keepAlive();
        if (inboxShown()) { onInbox(heard, what, myTurn); return; }
        Intent gmail = s.getPackageManager().getLaunchIntentForPackage(Mail.GMAIL);
        if (gmail == null) { s.remember(heard, "mail: Gmail not installed"); s.say("Boss, I need the Gmail app to read your mails.", s::endInteraction); return; }
        AppOpener.open(s, gmail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForInbox(heard, what, myTurn, 0);
    }

    /** Gmail's inbox is on screen, so "open the second one" means the second mail. */
    static boolean inboxShown() { return Mail.GMAIL.equals(WhatsAppSender.foregroundApp()) && !Mail.titles(WhatsAppSender.rowTexts()).isEmpty(); }

    private void waitForInbox(String heard, String what, int myTurn, int tries) {
        s.main.postDelayed(() -> {
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
            if (inboxShown()) { onInbox(heard, what, myTurn); return; }
            if (tries < 10) { waitForInbox(heard, what, myTurn, tries + 1); return; }
            s.remember(heard, "mail: inbox not found; screen: " + WhatsAppSender.describeScreen());
            s.say("Boss, I opened Gmail but I can't see your inbox. Go to the inbox and ask me again.", s::endInteraction);
        }, tries == 0 ? 1800 : 600);
    }

    private void onInbox(String heard, String what, int myTurn) {
        List<String[]> titles = Mail.titles(WhatsAppSender.rowTexts());
        if (what.equals("list")) {
            s.remember(heard, "read " + Math.min(Mail.TITLES, titles.size()) + " mail titles");
            s.say(Mail.speakTitles(titles, Mail.TITLES), s::endInteraction);
            return;
        }
        int i;
        if (what.startsWith("open:")) {
            i = VoiceCommand.number(what.substring(5)) - 1;
            if (i < 0 || i >= titles.size()) { s.say("Boss, I see only " + titles.size() + (titles.size() == 1 ? " mail" : " mails") + " on the screen.", s::endInteraction); return; }
        } else {
            String who = what.substring(what.indexOf(':') + 1);
            i = Mail.from(titles, who);
            if (i < 0) { notInInbox(heard, who, myTurn); return; }
        }
        open(heard, titles.get(i), myTurn);
    }

    /** Taps the mail's row, then reads the whole mail aloud: sender and subject first, then the body, scrolling. */
    private void open(String heard, String[] title, int myTurn) {
        final int before = ScreenSettle.fingerprint(WhatsAppSender.controlRoot()); // the inbox, so reading waits for the mail itself
        String hit = WhatsAppSender.tapNth(Integer.parseInt(title[2]));
        if (hit == null) { s.remember(heard, "mail: could not tap row " + title[2]); s.say("Boss, I couldn't open that mail.", s::endInteraction); return; }
        s.remember(heard, "opened mail from " + title[0] + ": " + title[1]);
        keepAlive();
        // Reads once the mail is on screen and still (usually already, after the words), at most the old 1.2 s later.
        s.say("Opening the mail from " + title[0] + ".", () -> ScreenSettle.afterChange(s.main, before, 1200, () -> {
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
            s.screens.readOn(new java.util.HashSet<>(), 0, myTurn);
        }));
    }

    /** No mail from them in sight: their newest Gmail notification may still open it. */
    private void notInInbox(String heard, String who, int myTurn) {
        final int before = ScreenSettle.fingerprint(WhatsAppSender.controlRoot());
        String opened = JarvisNotifications.connected() ? JarvisNotifications.open(s, who) : "";
        if (opened == null || opened.isEmpty()) {
            s.remember(heard, "no mail from " + who);
            s.say("Boss, I don't see a mail from " + who + " in your inbox.", s::endInteraction);
            return;
        }
        s.remember(heard, "opened mail notification " + opened);
        // Gmail opening: reads once its screen replaced this one and settled, at most the old 2 s later.
        ScreenSettle.afterChange(s.main, before, 2000, () -> { if (s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn) s.screens.readOn(new java.util.HashSet<>(), 0, myTurn); });
    }

    /** Opening Gmail and finding the inbox takes longer than a normal answer. */
    private void keepAlive() {
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + 20000);
    }
}
