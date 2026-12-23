package com.growthos.jarvis;

import android.content.Intent;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.MediaStore;

/**
 * Carries out {@link PhoneJobs}: SMS texts, saving contacts, recording videos. Main thread only.
 *
 * SMS go through the phone's own Messages app (no SMS permission: Google Play only allows that to default SMS
 * apps). Jarvis fills in the text, asks "Send it?", and on a spoken yes presses Send with Jarvis control.
 */
final class PhoneJobActions {
    private final WakeWordService s;

    PhoneJobActions(WakeWordService s) { this.s = s; }

    void run(String heard, VoiceCommand c) {
        switch (c.type) {
            case SMS: sms(heard, c.target, c.message); return;
            case CONTACT_ADD: contact(heard, c.target, c.message); return;
            case VIDEO: video(heard, c.target); return;
            default: s.endInteraction();
        }
    }

    /** Also used when someone says "message Ravi" and WhatsApp isn't installed. */
    void sms(String heard, String who, String words) {
        String number, name;
        String spoken = SpokenNumbers.phone(who, 5);
        if (PhoneJobs.isNumber(who)) { number = PhoneJobs.digits(who); name = who; }
        else if (spoken != null) { number = spoken; name = SpokenNumbers.spaced(spoken); }
        else {
            if (!Contacts.allowed(s)) { s.remember(heard, "contacts permission needed"); s.say("Boss, please allow contacts under Basics to get started in Jarvis setup, then ask me again.", s::endInteraction); return; }
            java.util.List<AppMatcher.App> people = Contacts.withNumbers(s);
            final java.util.List<AppMatcher.App> choices = SmsContactPick.choices(who, people);
            if (!choices.isEmpty()) { // "text rajesh" with Rakesh and Ramesh Babu: ask, as calls and WhatsApp do
                java.util.List<String> labels = new java.util.ArrayList<>();
                for (AppMatcher.App a : choices) labels.add(a.label);
                s.remember(heard, "sms: several contacts fit " + who + ": " + labels);
                s.say(AppMatcher.whichOne(who, choices), () -> s.listen(r -> {
                    AppMatcher.App p = SmsContactPick.picked(r, choices);
                    if (p == null) { s.remember(heard, "no contact picked"); s.say("Okay Boss, no text.", s::endInteraction); return; }
                    withWords(heard, p.packageName, p.label, words);
                }));
                return;
            }
            AppMatcher.App p = AppMatcher.matchName(who, people);
            if (p == null) { s.remember(heard, "sms: no contact " + who); s.say("Boss, I couldn't find " + who + " in your contacts.", s::endInteraction); return; }
            number = p.packageName; name = p.label;
        }
        withWords(heard, number, name, words);
    }

    private void withWords(String heard, String number, String name, String words) {
        if (words.isEmpty()) { // "send an sms to Ravi": ask for the words
            s.say("What should I say to " + name + ", Boss?", () -> s.listen(r -> {
                String said = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
                if (said.isEmpty() || VoiceCommand.isNo(said)) { s.remember(heard, "sms cancelled"); s.say("Okay Boss, no text.", s::endInteraction); return; }
                send(heard, number, name, MessageTidy.clean(said));
            }));
            return;
        }
        send(heard, number, name, words);
    }

    private void send(String heard, String number, String name, String words) {
        String text = PhoneJobs.sentence(words);
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        s.remember(heard, "sms to " + name);
        AppOpener.open(s, i);
        s.main.postDelayed(() -> InApp.confirmSend(s, heard, "Text " + name + ": " + text + ". Send it, Boss?",
                "Sent to " + name + ", Boss.", "Here's the text to " + name + ". Tap send, Boss.",
                "send sms", "send message", "send mms", "send"), InApp.OPEN_DELAY_MS);
    }

    private void contact(String heard, String name, String number) {
        Intent i = new Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!name.isEmpty()) i.putExtra(ContactsContract.Intents.Insert.NAME, PhoneJobs.sentence(name));
        if (!number.isEmpty()) i.putExtra(ContactsContract.Intents.Insert.PHONE, number);
        s.remember(heard, "new contact" + (name.isEmpty() ? "" : " " + name));
        AppOpener.open(s, i);
        if (name.isEmpty() || number.isEmpty()) { // something is missing: leave the form open
            s.say("Here's a new contact" + (name.isEmpty() ? "" : " for " + name) + ". Fill in the rest and tap save, Boss.", s::endInteraction);
            return;
        }
        InApp.tapSoon(s, heard, InApp.OPEN_DELAY_MS, "Saved " + name + " in your contacts, Boss.",
                "Here's the new contact for " + name + ". Tap save, Boss.", "save", "done");
    }

    private void video(String heard, String which) {
        if ("stop".equals(which)) {
            String hit = WhatsAppSender.running() ? InApp.tapFirst("stop recording", "stop", "shutter") : null;
            s.remember(heard, hit == null ? "video stop: no button" : "video stopped (" + hit + ")");
            s.say(hit == null ? "Boss, I can't find the stop button." : "Video saved, Boss.", s::endInteraction);
            return;
        }
        boolean selfie = "selfie".equals(which);
        Intent i = new Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (selfie) i.putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        s.remember(heard, "video" + (selfie ? " (selfie)" : ""));
        AppOpener.open(s, i);
        InApp.tapSoon(s, heard, 3500, "Recording, Boss. Say: Hey Jarvis, stop the video.",
                "Here's the video camera. Tap record, Boss.", "start recording", "record", "record video", "shutter");
    }
}
