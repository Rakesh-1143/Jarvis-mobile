package com.growthos.jarvis;

import android.content.Intent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Messages and calls for {@link WakeWordService}: WhatsApp messages (read back, spoken yes before Send), chats,
 * WhatsApp and phone calls, screen sharing with a person. Runs on the service's main thread only.
 */
final class PeopleActions {
    private final WakeWordService s;

    PeopleActions(WakeWordService s) { this.s = s; }

    private ChatSend chats;
    /** Groups and several chats at once ("message rahul and priya ..."), made when first needed. */
    private ChatSend chats() { if (chats == null) chats = new ChatSend(s); return chats; }

    /**
     * The names when the message goes to a group or to several chats ("family group", "rahul and priya"), else null
     * (one person: the usual contact path). A contact saved as the whole name ("Tom and Jerry") stays one person.
     */
    List<String> several(String target) { return groupOrSeveral(target); }

    /** Every saved contact's name. */
    List<String> labels() {
        List<String> labels = new java.util.ArrayList<>();
        for (AppMatcher.App a : Contacts.withNumbers(s)) labels.add(a.label);
        return labels;
    }

    /** "amma ki nanna ki hi pampu" was read as "nanna ki hi" to Amma: the same message to both. Any other message as it is. */
    VoiceCommand everyName(VoiceCommand c) {
        if (c.type != VoiceCommand.Type.SEND_MESSAGE && c.type != VoiceCommand.Type.SEND_LATER) return c;
        if (c.message.isEmpty() || noOneNamed(c.target) || !Contacts.allowed(s)) return c;
        String[] all = Recipients.moreNames(c.target, c.message, n -> {
            List<AppMatcher.App> people = Contacts.withNumbers(s);
            return AppMatcher.matchName(n, people) != null || !AppMatcher.sameNameChoices(n, people).isEmpty();
        });
        // "tomorrow at 9 am message amma and nanna good morning": not "and nanna good morning" to Amma.
        if (all == null && c.message.matches("(?i)(?:and|aur|mariyu)\\s.+")) all = Recipients.namesThenWords(new String[]{c.target, c.message}, labels());
        return all == null ? c : EndsInTime.to(c, all[0], all[1]);
    }

    private List<String> groupOrSeveral(String target) {
        List<String> names = Recipients.split(target);
        if (names.isEmpty()) return null;
        if (names.size() == 1 && ChatNames.saysGroup(target)) return names;
        if (Contacts.allowed(s) && target.trim().contains(" ")) {
            List<String> labels = labels();
            if (Recipients.wholeName(target, labels)) return null;
            names = Recipients.split(target, labels); // "amma nanna and ravi": three people
        }
        return names.size() == 1 ? null : names;
    }

    /** "ravi on telegram": apps Jarvis can't send a message in. */
    static final Pattern OTHER_CHAT_APP = Pattern.compile("(.+?)\\s+(?:on|in|via|through|using)\\s+(telegram|instagram|insta|signal|messenger|facebook|snapchat|discord)");

    /**
     * WhatsApp message by voice: finds the contact, asks for the words if missing, reads the
     * message back and asks "Send it, Boss?". Only a spoken yes lets WhatsAppSender tap Send.
     * Without the accessibility switch on, the chat opens with the message typed and the user taps Send.
     */
    void sendMessage(String heard, VoiceCommand c, List<String> guesses) {
        Matcher other = OTHER_CHAT_APP.matcher(c.target.toLowerCase(java.util.Locale.ROOT).replaceFirst("^(telegram|instagram|insta|signal|messenger|facebook|snapchat) (?:lo|pe|par|mein|me) (.+)$", "$2 on $1"));
        if (other.matches()) { // "send hi to ravi on telegram" went out on WhatsApp
            String app = Character.toUpperCase(other.group(2).charAt(0)) + other.group(2).substring(1), to = Character.toUpperCase(other.group(1).charAt(0)) + other.group(1).substring(1);
            s.remember(heard, "can't send on " + app);
            s.say("Boss, I can't send messages on " + app + ". Say: message " + to + ", and I'll send it on WhatsApp.", s::endInteraction);
            return;
        }
        if (c.message.matches("(?i)(?:the )?same(?: message| thing)?")) { sendMessage(heard, VoiceCommand.withMessage(c, ""), java.util.Collections.emptyList()); return; } // the same as what? Nothing was sent just now
        if (noOneNamed(c.target)) { // "send a message", "message bhejo": no person was named, so ask who.
            s.say("Who should I message, Boss?", () -> s.listen(r -> {
                String name = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim().replaceFirst("(?i)^(?:send\\s+(?:a\\s+)?message\\s+to|message|to)\\s+", "")
                        .replaceFirst("(?i)\\s+(?:ko|ki|ku|ke liye)(?:\\s+(?:message|msg)(?:\\s+\\S+)?)?$", "").trim();
                if (noOneNamed(name) || VoiceCommand.isNo(name) || VoiceCommand.parse(name).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "message cancelled"); s.say("Okay Boss, not sent.", s::endInteraction); return; }
                if (VoiceCommand.isYes(name)) { sendMessage(heard, c, java.util.Collections.emptyList()); return; } // "yes" is nobody's name: asked again
                sendMessage(heard + " " + name, new VoiceCommand(c.type, name, c.message), java.util.Collections.emptyList());
            }));
            return;
        }
        String pkg = Contacts.whatsappPackage(s);
        if (pkg == null) { s.remember(heard, "WhatsApp not installed: SMS instead"); s.phoneJobs.sms(heard, c.target, c.message); return; }
        List<String> several = groupOrSeveral(c.target);
        if (several != null) { chats().start(heard, pkg, several, c.message); return; } // asks before anything is sent
        if (!Contacts.allowed(s)) {
            s.remember(heard, "contacts permission needed");
            s.say("Boss, please allow contacts under Basics to get started in Jarvis setup, then ask me again.", s::endInteraction);
            return;
        }
        List<AppMatcher.App> people = Contacts.withNumbers(s);
        // "message Ravi" with Ravi Kumar and Ravi Teja saved: ask which one, never pick one by itself.
        if (askWhich(heard, c.target, people, "Okay Boss, not sent.", p -> sendMessage(heard, new VoiceCommand(c.type, p.label, c.message), java.util.Collections.emptyList()))) return;
        AppMatcher.App who = AppMatcher.matchName(c.target, people);
        VoiceCommand used = c;
        // Another guess of the recognizer may have the name right.
        for (int i = 0; who == null && i < guesses.size(); i++) {
            VoiceCommand gc = VoiceCommand.parse(guesses.get(i));
            if (gc.type == VoiceCommand.Type.SEND_MESSAGE && groupOrSeveral(gc.target) == null) { who = AppMatcher.matchName(gc.target, people); if (who != null) used = gc; }
        }
        // Not a contact: a group or someone not saved may still be a WhatsApp chat (looked up by title, asked before sending).
        if (who == null && WhatsAppSender.running()) { chats().start(heard, pkg, java.util.Collections.singletonList(c.target), c.message); return; }
        if (who == null) { s.remember(heard, "contact not found: " + c.target); s.say("Boss, I couldn't find " + c.target + " in your contacts.", s::endInteraction); return; }
        AppMatcher.App person = who;
        String text = used.message.isEmpty() ? c.message : used.message;
        if (text.isEmpty()) {
            s.say("What should I say to " + person.label + "?", () -> s.listen(r -> {
                String words = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
                if (words.isEmpty() || VoiceCommand.isNo(words)) { s.remember(heard, "cancelled"); s.say("Okay Boss, not sent.", s::endInteraction); return; }
                confirmAndSend(heard, pkg, person, MessageTidy.clean(words));
            }));
            return;
        }
        confirmAndSend(heard, pkg, person, text);
    }

    void confirmAndSend(String heard, String pkg, AppMatcher.App person, String text) {
        if (!WhatsAppSender.isOn(s)) {
            s.remember(heard, "WhatsApp chat with " + person.label + ", typed (send switch off)");
            s.say("Opening WhatsApp chat with " + person.label + ". Please tap send, Boss. To send by voice, turn on Jarvis control under Basics to get started in Jarvis setup.",
                    () -> { AppOpener.open(s, Contacts.whatsappChat(pkg, person.packageName, text)); s.endInteraction(); });
            return;
        }
        s.say("Message to " + person.label + ": " + text + ". Send it, Boss?", () -> s.listen(r -> {
            boolean yes = Recipients.saidYes(r), no = false; // the best guess that is a yes or a no decides
            for (String g : r) if (g != null && VoiceCommand.isNo(g)) no = true;
            if (!yes) {
                s.remember(heard, "not sent to " + person.label + (no ? " (you said no)" : " (no yes heard)"));
                s.say("Okay Boss, not sent.", s::endInteraction);
                return;
            }
            s.remember(heard, "sending to " + person.label + ": " + text);
            s.notePerson(person.label); // "call him" right after means this person
            WhatsAppSender.arm(pkg, text);
            AppOpener.open(s, Contacts.whatsappChat(pkg, person.packageName, text));
            s.endInteraction();
        }));
    }

    /** "take a photo and send it to Ravi", "send it to Ravi" right after a photo: his chat, with where to tap. False when the screen is meant. */
    boolean sendPhoto(String heard, String who) {
        if (who.isEmpty() || !ScreenShare.photoMeant(heard, android.os.SystemClock.elapsedRealtime())) return false;
        if (s.phoneLocked()) { s.say("Boss, please unlock your phone first.", s::endInteraction); return true; }
        if (!WhatsAppSender.running() && ScreenShare.takenNow(heard)) { // the owner presses the shutter: the chat would open over the camera
            s.remember(heard, "photo: waiting for the owner's shutter");
            s.say("Take the photo, Boss. Then say: send it to " + who + ".", s::endInteraction);
            return true;
        }
        openChat(heard, who, "Tap the clip, then Gallery, Boss. Your photo is the first one.");
        return true;
    }

    /** "send this screen to Ravi": picture first (what you see now), then "yes?", then into Ravi's WhatsApp chat and Send. */
    void shareScreen(String heard, String who) {
        final int myTurn = s.turn;
        String pkg = Contacts.whatsappPackage(s);
        AppMatcher.App p = who.isEmpty() || pkg == null || !Contacts.allowed(s) ? null : AppMatcher.matchName(who, Contacts.withNumbers(s));
        if (!who.isEmpty() && p == null) {
            s.remember(heard, "share screen: no contact " + who);
            s.say(pkg == null ? "Boss, WhatsApp is not installed." : !Contacts.allowed(s) ? "Boss, please allow contacts under Basics to get started in Jarvis setup, then ask me again." : "Boss, I couldn't find " + who + " in your contacts.", s::endInteraction);
            return;
        }
        ScreenGestures.screenshotFull(jpeg -> {
            if (jpeg == null) { s.remember(heard, "share screen: no picture (blocked app or password box)"); s.say("Boss, I can't take a picture of this screen.", s::endInteraction); return; }
            new Thread(() -> {
                android.net.Uri uri = ScreenShare.save(s, jpeg);
                s.main.post(() -> {
                    if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
                    if (uri == null) { s.say("Boss, I couldn't save the picture.", s::endInteraction); return; }
                    if (p == null) {
                        s.remember(heard, "share screen: share sheet");
                        AppOpener.open(s, ScreenShare.chooser(uri));
                        s.say("Pick where to send it, Boss.", s::endInteraction);
                        return;
                    }
                    s.say("Send this screen to " + p.label + " on WhatsApp, Boss?", () -> s.listen(r -> {
                        boolean yes = false;
                        for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                        if (!yes) { s.remember(heard, "screen not sent to " + p.label); s.say("Okay Boss, not sent. The picture is in Pictures, KALKI.", s::endInteraction); return; }
                        s.remember(heard, "sending screen to " + p.label);
                        AppOpener.open(s, ScreenShare.toWhatsApp(pkg, p.packageName, uri));
                        s.main.postDelayed(() -> {
                            String hit = pkg.equals(WhatsAppSender.foregroundApp()) ? WhatsAppSender.tap("send") : null;
                            s.remember(heard, hit == null ? "screen: send not tapped" : "screen sent to " + p.label);
                            if (hit == null) s.say("Tap send, Boss.", s::endInteraction); else s.endInteraction();
                        }, 3000);
                    }));
                });
            }, "jarvis-share").start();
        });
    }

    /**
     * "open Ravi's chat": a chat app on screen → find Ravi in its list and open it; otherwise the WhatsApp chat with that
     * contact, or the group or person that WhatsApp's own search finds (ChatOpen).
     * hint: what to tap next, said after the chat opens ("Tap the clip, then Location").
     */
    void openChat(String heard, String said, String hint) {
        final String who = ChatWords.who(said);
        if (who == null) { noOnesChat(heard, said, hint); return; }
        String fg = WhatsAppSender.foregroundApp();
        if (fg != null && CHAT_APPS.matcher(fg).matches() && WhatsAppSender.controlRoot() != null) { // Telegram, Messages, Instagram...: find the name in the list on screen
            s.updateNotification("Looking for " + who + "…", false);
            SelfScroll.find(s, heard, who, true, what -> {
                String hit = WhatsAppSender.tap(what);
                s.remember(heard, hit == null ? "could not open chat " + who : "opened chat " + hit);
                if (hit == null) s.say("Boss, I couldn't open " + who + "'s chat.", s::endInteraction);
                else if (hint.isEmpty()) s.endInteraction(); else s.say(hint, s::endInteraction);
            });
            return;
        }
        String pkg = Contacts.whatsappPackage(s);
        AppMatcher.App p = pkg != null && Contacts.allowed(s) && !ChatNames.saysGroup(who) ? AppMatcher.matchName(who, Contacts.withNumbers(s)) : null;
        if (p != null) { // straight into the WhatsApp chat
            s.remember(heard, "opened WhatsApp chat with " + p.label);
            s.notePerson(p.label);
            AppOpener.open(s, Contacts.whatsappChat(pkg, p.packageName, ""));
            if (hint.isEmpty()) s.endInteraction(); else s.say(hint, s::endInteraction);
            return;
        }
        if (pkg != null && WhatsAppSender.running()) { new ChatOpen(s, heard, pkg, who, hint).start(); return; }
        s.remember(heard, "chat not found: " + who);
        s.say(pkg == null ? "Boss, WhatsApp is not installed." : !Contacts.allowed(s) ? "Boss, please allow contacts under Basics to get started in Jarvis setup, then ask me again." : "Boss, I couldn't find " + who + " in your contacts."
                + (ChatNames.saysGroup(who) ? " To open groups, turn on Jarvis control under Basics to get started in Jarvis setup." : ""), s::endInteraction);
    }

    private static final Pattern CHAT_APPS = Pattern.compile("org\\.telegram\\.messenger|com\\.google\\.android\\.apps\\.messaging|com\\.instagram\\.android|com\\.facebook\\.orca|com\\.samsung\\.android\\.messaging|com\\.discord|com\\.Slack|com\\.microsoft\\.teams");
    /** WhatsApp, Telegram, Messages or the like is on the screen. */
    static boolean inChatApp() { String fg = WhatsAppSender.foregroundApp(); return fg != null && (Contacts.whatsapp(fg) || CHAT_APPS.matcher(fg).matches()); }

    /** Apps with groups or chats of their own: a name said there isn't looked up in WhatsApp. */
    private static final Pattern OWN_GROUPS = Pattern.compile("com\\.facebook\\.katana|com\\.linkedin\\.android|com\\.reddit\\.frontpage");

    /** "Open the family group chat", "sandeep chat kholo": no app has that name, but it is somebody's chat. */
    boolean chatNotApp(String name) {
        String fg = WhatsAppSender.foregroundApp();
        return ChatWords.named(name) != null && Contacts.whatsappPackage(s) != null && (fg == null || !OWN_GROUPS.matcher(fg).matches());
    }

    /** "Open new chat": that button when it is on screen, else Jarvis asks whose chat. It never looks for a chat named "new". */
    private void noOnesChat(String heard, String said, String hint) {
        String hit = WhatsAppSender.running() && said != null && !said.trim().isEmpty() ? WhatsAppSender.tap(said.contains("chat") ? said : said + " chat") : null;
        if (hit != null) { s.remember(heard, "tapped " + hit); s.endInteraction(); return; }
        s.remember(heard, "whose chat?");
        s.say("Whose chat, Boss?", () -> s.listen(r -> {
            String name = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
            if (ChatWords.who(name) == null || VoiceCommand.isNo(name) || VoiceCommand.parse(name).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "no chat named"); s.say("Okay Boss.", s::endInteraction); }
            else openChat(heard + " " + name, name, hint);
        }));
    }

    /** "WhatsApp video call Ravi": confirm by voice, open the chat, Jarvis control taps the call button. */
    void whatsappCall(String heard, VoiceCommand c) {
        String pkg = Contacts.whatsappPackage(s);
        if (pkg == null) { s.remember(heard, "WhatsApp not installed: SMS instead"); s.phoneJobs.sms(heard, c.target, c.message); return; }
        if (!Contacts.allowed(s)) { s.remember(heard, "contacts permission needed"); s.say("Boss, please allow contacts under Basics to get started in Jarvis setup.", s::endInteraction); return; }
        if (noOneNamed(c.target)) { // "video call pettu", "make a video call"
            if (callHere(heard, "video".equals(c.message) ? "video call" : "voice call")) return;
            askWho("video".equals(c.message) ? "Who should I video call, Boss?" : "Who should I call on WhatsApp, Boss?", heard, name -> whatsappCall(heard + " " + name, new VoiceCommand(c.type, name, c.message)));
            return;
        }
        List<AppMatcher.App> people = Contacts.withNumbers(s);
        if (askWhich(heard, c.target, people, "Okay Boss, not calling.", x -> whatsappCall(heard, new VoiceCommand(c.type, x.label, c.message)))) return;
        AppMatcher.App p = AppMatcher.matchName(c.target, people);
        if (p == null) { s.remember(heard, "contact not found: " + c.target); s.say("Boss, I couldn't find " + c.target + " in your contacts.", s::endInteraction); return; }
        s.notePerson(p.label); // "message him" right after means this person
        boolean video = "video".equals(c.message);
        String kind = video ? "video call" : "voice call";
        s.say("WhatsApp " + kind + " to " + p.label + ", Boss?", () -> s.listen(r -> {
            boolean yes = false;
            for (String g : r) if (g != null && (VoiceCommand.isYes(g) || g.trim().toLowerCase(java.util.Locale.ROOT).matches("(?:yes\\s+)?call(?:\\s+(?:him|her|them|now))?"))) { yes = true; break; }
            if (!yes) { s.remember(heard, "WhatsApp call to " + p.label + " cancelled"); s.say("Okay Boss, not calling.", s::endInteraction); return; }
            if (!WhatsAppSender.running()) {
                s.remember(heard, "opened chat with " + p.label + " (Jarvis control off)");
                s.say("Opening " + p.label + "'s chat. Tap the " + kind + " button, Boss.", () -> { AppOpener.open(s, Contacts.whatsappChat(pkg, p.packageName, "")); s.endInteraction(); });
                return;
            }
            s.remember(heard, "WhatsApp " + kind + " to " + p.label);
            WhatsAppSender.armCall(pkg, video);
            AppOpener.open(s, Contacts.whatsappChat(pkg, p.packageName, ""));
            s.endInteraction();
        }));
    }

    /** "call Ravi" or "call 98765 43210": confirms by voice, then calls (or opens the dialer without the permission). */
    /** "call karo", "make a call", "call someone": no person was named, so Jarvis asks who. */
    static boolean noOneNamed(String who) {
        return who == null || HimWords.is(who) || who.trim().matches("(?i)(?:|call|calls|a call|someone|somebody|anyone|anybody|likho|likh do|bhejo|bhej do|pampu|karo|kar do|kardo|lagao|laga do|lagado|milao|mila do|kar|kariye|karna|karna hai|cheyi|cheyyi|chey|cheyandi|cheyyandi|cheyali|cheyyali|" + Spoken.PETTU + "|do|please|now|abhi)");
    }

    /** "Video call" with a chat open: its own call button, pressed after a yes. False when there is none on the screen. */
    private boolean callHere(String heard, String button) {
        VoiceCommand tap = Contacts.whatsapp(WhatsAppSender.foregroundApp()) ? OnScreen.tap(button, false) : null;
        if (tap == null) return false;
        s.commands.execute(heard, tap, new ArrayList<>(), new ArrayList<>(), true);
        return true;
    }

    /** Asks who to call and goes on with the name said; "no", "cancel" or nothing said ends it. */
    void askWho(String question, String heard, java.util.function.Consumer<String> then) {
        s.say(question, () -> s.listen(r -> {
            String name = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim().replaceFirst("(?i)^(?:(?:video\\s+)?call|to)\\s+", "").replaceFirst("(?i)\\s+(?:ko|ki|ku)(?:\\s+(?:video\\s+)?(?:call|phone)\\s+(?:karo|cheyi|cheyyi|lagao|" + Spoken.PETTU + "))?$", "").trim();
            if (noOneNamed(name) || VoiceCommand.isNo(name) || VoiceCommand.parse(name).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "nobody named: cancelled"); s.say(question.contains("call") ? "Okay Boss, not calling." : "Okay Boss.", s::endInteraction); return; }
            if (VoiceCommand.isYes(name)) askWho(question, heard, then); else then.accept(name); // "yes" is nobody's name: asked again
        }));
    }

    void callSomeone(String heard, String who) {
        if (noOneNamed(who) && callHere(heard, "voice call")) return;
        if (noOneNamed(who)) { askWho("Who should I call, Boss?", heard, name -> callSomeone(heard + " " + name, name)); return; }
        // "98765 43210", or said in words: "nine eight seven six five, double four three two one".
        String spoken = SpokenNumbers.phone(who);
        String name;
        String number;
        if (spoken != null) { number = spoken; name = SpokenNumbers.spaced(spoken); }
        else {
            if (!Contacts.allowed(s)) { s.remember(heard, "contacts permission needed"); s.say("Boss, please allow contacts under Basics to get started in Jarvis setup.", s::endInteraction); return; }
            List<AppMatcher.App> people = Contacts.withNumbers(s);
            if (askWhich(heard, who, people, "Okay Boss, not calling.", x -> callNumber(heard, x.label, x.packageName))) return;
            AppMatcher.App p = AppMatcher.matchName(who, people);
            if (p == null) { suggest(heard, who); return; }
            name = p.label; number = p.packageName;
        }
        callNumber(heard, name, number);
    }

    /**
     * When the spoken name fits several contacts equally well ("Ravi": Ravi Kumar and Ravi Teja), asks which one and
     * runs {@code then} with the one picked. True when it asked (the caller stops); false when the name is clear.
     */
    private boolean askWhich(String heard, String who, List<AppMatcher.App> people, String noWords, java.util.function.Consumer<AppMatcher.App> then) {
        final List<AppMatcher.App> choices = AppMatcher.sameNameChoices(who, people);
        if (choices.isEmpty()) return false;
        final List<String> labels = new java.util.ArrayList<>();
        for (AppMatcher.App a : choices) labels.add(a.label);
        s.remember(heard, "several contacts fit " + who + ": " + labels);
        s.say(AppMatcher.whichOne(who, choices), () -> s.listen(r -> {
            int pick = -1;
            for (String g : r) { pick = NameSuggest.pick(g, labels); if (pick >= 0) break; }
            if (pick < 0) { s.remember(heard, "no contact picked"); s.say(noWords, s::endInteraction); return; }
            FixLast.chose(labels, pick); // for "the other one"
            then.accept(choices.get(pick));
        }));
        return true;
    }

    /** "Call Ravee": no such contact, so offer the names spelled or sounding like it, and call the one picked. */
    void suggest(String heard, String who) {
        List<AppMatcher.App> people = Contacts.withNumbers(s);
        List<String> labels = new java.util.ArrayList<>();
        for (AppMatcher.App a : people) labels.add(a.label);
        final List<String> options = NameSuggest.similar(who, labels, 3);
        if (options.isEmpty()) { s.remember(heard, "contact not found: " + who); s.say("Boss, I couldn't find " + who + " in your contacts.", s::endInteraction); return; }
        s.remember(heard, "contact not found: " + who + "; offered " + options);
        s.say(NameSuggest.ask(who, options), () -> s.listen(r -> {
            int pick = -1;
            for (String g : r) { pick = NameSuggest.pick(g, options); if (pick >= 0) break; }
            if (pick < 0) { s.remember(heard, "no contact picked"); s.say("Okay Boss, not calling.", s::endInteraction); return; }
            for (AppMatcher.App a : people) if (a.label.equals(options.get(pick))) { callNumber(heard, a.label, a.packageName); return; }
            s.say("Okay Boss, not calling.", s::endInteraction);
        }));
    }

    /** True when the heard name looks like some contacts (then Jarvis offers those instead of guessing with the AI). */
    boolean hasLookalikes(String who) {
        List<String> labels = new java.util.ArrayList<>();
        for (AppMatcher.App a : Contacts.withNumbers(s)) labels.add(a.label);
        return !NameSuggest.similar(who, labels, 1).isEmpty();
    }

    /**
     * True when the name isn't a contact or number but the brain could work it out ("my wife", "amma's
     * brother", a misheard name). Only when the brain is available, so offline behaviour is unchanged.
     */
    boolean unknownPerson(VoiceCommand c, List<String> guesses) {
        String who = c.target;
        if (noOneNamed(who) || !Contacts.allowed(s)) return false;
        if (c.type == VoiceCommand.Type.SEND_MESSAGE && (ChatNames.saysGroup(who) || Recipients.split(who).size() > 1)) return false; // a group, or several chats
        if (who.replaceAll("[0-9+\\s-]", "").isEmpty()) return false;
        if (!GeminiClient.hasKey(s) || !GeminiClient.online(s)) return false;
        List<AppMatcher.App> people = Contacts.withNumbers(s);
        if (AppMatcher.matchName(who, people) != null) return false;
        // A misspelt contact ("ravee"): offer the close names rather than guess. "My wife", "amma's brother" still go to the AI.
        if (!who.matches("(?i).*(?:\\bmy\\b|'s\\b|\\b(?:wife|husband|brother|sister|father|mother|son|daughter|uncle|aunt|boss|friend|manager)\\b).*") && hasLookalikes(who)) return false;
        if (guesses != null) for (String g : guesses) {
            VoiceCommand gc = VoiceCommand.parse(g);
            if (gc.type == c.type && !gc.target.isEmpty() && AppMatcher.matchName(gc.target, people) != null) return false;
        }
        return true;
    }

    /** Asks "Call X, Boss?" and calls only after a spoken yes. */
    void callNumber(String heard, final String label, final String n) {
        s.say("Call " + label + ", Boss?", () -> s.listen(r -> {
            boolean yes = false;
            for (String g : r) if (g != null && (VoiceCommand.isYes(g) || g.trim().toLowerCase(java.util.Locale.ROOT).matches("(?:yes\\s+)?call(?:\\s+(?:him|her|them|it|now))?"))) { yes = true; break; }
            VoiceCommand other = yes ? null : AfterThat.otherCall(r, label);
            if (other != null) { s.remember(heard, "call to " + label + " changed to " + other.target); s.commands.execute(r.get(0), other, java.util.Collections.singletonList(r.get(0)), null, true); return; }
            s.notePerson(label); // "message him" right after means this person, also when the call was not wanted
            if (!yes) { s.remember(heard, "call to " + label + " cancelled"); s.say("Okay Boss, not calling.", s::endInteraction); return; }
            boolean direct = PhoneActions.canCall(s);
            s.remember(heard, (direct ? "calling " : "dialer opened for ") + label);
            AppOpener.open(s, PhoneActions.call(s, n));
            s.endInteraction();
        }));
    }
}
