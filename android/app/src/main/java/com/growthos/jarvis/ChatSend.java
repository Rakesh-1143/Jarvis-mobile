package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * WhatsApp messages to groups and to two or three chats at once, for {@link PeopleActions}: "message the family group
 * good night", "message rahul and priya I'm running late". Each name is looked up in contacts first, then (groups,
 * people not saved) by title in WhatsApp's own search. Nothing is sent before the owner says yes to a question that
 * names every chat exactly as its title reads; when two chats fit a name Jarvis asks which; a chat that was not
 * confirmed never gets the message. Sends one by one and stops at the first that fails. Main thread only.
 */
final class ChatSend {
    private final WakeWordService s;
    /** What goes instead of words: "the link of this video", copied just before ({@link ShareLink}) and pasted into each chat. Null for a message. */
    private final String link;

    ChatSend(WakeWordService s) { this(s, null); }

    ChatSend(WakeWordService s, String link) { this.s = s; this.link = link; }

    /** One confirmed place to send: a saved contact (number set) or a WhatsApp chat found by its title (number null). */
    static final class Target {
        final String label, number;
        Target(String label, String number) { this.label = label; this.number = number; }
    }

    /** Starts with the spoken names (already split, see {@link Recipients#split}) and the words, which may be empty. */
    void start(String heard, String pkg, List<String> names, String text) {
        if (names.size() > Recipients.MAX) { s.remember(heard, "too many chats: " + names); s.say(Recipients.tooMany(), s::endInteraction); return; }
        resolve(heard, pkg, names, 0, new ArrayList<>(), text, s.turn);
    }

    private boolean gone(int myTurn) { return s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn; }

    /** Looking in WhatsApp takes a few seconds per name: keep the 30 second "nobody answered" stop from cutting in. */
    private void stillWorking(String what) {
        s.main.removeCallbacks(s.watchdog);
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.updateNotification(what, false);
    }

    private void resolve(String heard, String pkg, List<String> names, int i, List<Target> found, String text, int myTurn) {
        if (gone(myTurn)) return;
        if (i >= names.size()) { words(heard, pkg, dedupe(found), text, myTurn); return; }
        String name = names.get(i);
        java.util.function.Consumer<Target> next = t -> { found.add(t); resolve(heard, pkg, names, i + 1, found, text, myTurn); };
        if (!ChatNames.saysGroup(name) && Contacts.allowed(s)) {
            List<AppMatcher.App> people = Contacts.withNumbers(s);
            List<AppMatcher.App> choices = AppMatcher.sameNameChoices(name, people);
            if (!choices.isEmpty()) { // "Ravi": Ravi Kumar or Ravi Teja? Ask, never pick one.
                List<String> labels = new ArrayList<>();
                for (AppMatcher.App a : choices) labels.add(a.label);
                s.remember(heard, "several contacts fit " + name + ": " + labels);
                s.say(AppMatcher.whichOne(name, choices), () -> s.listen(r -> {
                    int pick = -1;
                    for (String g : r) { pick = NameSuggest.pick(g, labels); if (pick >= 0) break; }
                    if (pick < 0) { s.remember(heard, "no contact picked: nothing sent"); s.say("Okay Boss, not sent.", s::endInteraction); return; }
                    AppMatcher.App a = choices.get(pick);
                    next.accept(new Target(a.label, a.packageName));
                }));
                return;
            }
            AppMatcher.App who = AppMatcher.matchName(name, people);
            if (who != null) { next.accept(new Target(who.label, who.packageName)); return; }
        }
        if (!WhatsAppSender.running()) {
            s.remember(heard, "not found: " + name + " (Jarvis control off, can't look in WhatsApp)");
            s.say(Recipients.notFound(name) + " To message WhatsApp groups, turn on Jarvis control under Basics to get started in Jarvis setup.", s::endInteraction);
            return;
        }
        stillWorking("Looking for " + name + " in WhatsApp…");
        WhatsAppChats.find(s, pkg, name, titles -> {
            if (gone(myTurn)) return;
            if (titles == null || titles.isEmpty()) {
                s.remember(heard, titles == null ? "couldn't search WhatsApp for " + name : "no WhatsApp chat matches " + name);
                s.say(titles == null ? "Boss, I couldn't search WhatsApp for " + name + ". Nothing was sent." : Recipients.notFound(name), s::endInteraction);
                return;
            }
            if (titles.size() == 1) { next.accept(new Target(titles.get(0), null)); return; }
            s.remember(heard, "several WhatsApp chats match " + name + ": " + titles);
            if (titles.size() > ChatNames.MAX_CHOICES) { s.say(ChatNames.whichChat(name, titles), s::endInteraction); return; }
            s.say(ChatNames.whichChat(name, titles), () -> s.listen(r -> {
                int pick = -1;
                for (String g : r) { pick = ChatNames.pickChat(g, titles); if (pick >= 0) break; }
                if (pick < 0) { s.remember(heard, "no chat picked: nothing sent"); s.say("Okay Boss, not sent.", s::endInteraction); return; }
                next.accept(new Target(titles.get(pick), null));
            }));
        });
    }

    /** "Rahul and rahul", or a contact and its own chat: one place gets the message once. */
    static List<Target> dedupe(List<Target> in) {
        List<Target> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Target t : in) if (seen.add(t.label)) out.add(t);
        return out;
    }

    private static List<String> labels(List<Target> targets) {
        List<String> out = new ArrayList<>();
        for (Target t : targets) out.add(t.label);
        return out;
    }

    /** Asks for the words when none were said, then the yes. */
    private void words(String heard, String pkg, List<Target> targets, String text, int myTurn) {
        if (!text.trim().isEmpty()) { confirm(heard, pkg, targets, text.trim()); return; }
        s.say("What should I say to " + Recipients.join(labels(targets), " and ") + "?", () -> s.listen(r -> {
            String w = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
            if (w.isEmpty() || VoiceCommand.isNo(w)) { s.remember(heard, "cancelled"); s.say("Okay Boss, not sent.", s::endInteraction); return; }
            confirm(heard, pkg, targets, MessageTidy.clean(w));
        }));
    }

    /** "Send 'good night' to Family ❤️, Boss?" Only a spoken yes sends, to exactly these chats. */
    private void confirm(String heard, String pkg, List<Target> targets, String text) {
        final List<Target> confirmed = Collections.unmodifiableList(new ArrayList<>(targets));
        List<String> names = labels(confirmed);
        s.say(link == null ? Recipients.confirm(text, names) : "Send " + link + " to " + Recipients.join(names, " and ") + ", Boss?", () -> s.listen(r -> {
            boolean yes = Recipients.saidYes(r), no = false; // the best guess that is a yes or a no decides
            for (String g : r) if (g != null && VoiceCommand.isNo(g)) no = true;
            if (!yes) {
                s.remember(heard, "not sent to " + names + (no ? " (you said no)" : " (no yes heard)"));
                s.say("Okay Boss, not sent.", s::endInteraction);
                return;
            }
            s.remember(heard, "sending to " + names + ": " + text);
            if (confirmed.size() == 1) s.notePerson(confirmed.get(0).label); // "call him" right after means this one
            s.endInteraction();
            sendNext(heard, pkg, confirmed, text, 0, new ArrayList<>());
        }));
    }

    /** Sends to the confirmed chats one by one; stops at the first that fails, then says what went where. */
    private void sendNext(String heard, String pkg, List<Target> confirmed, String text, int i, List<String> sent) {
        if (i >= confirmed.size()) { finish(heard, confirmed, sent); return; }
        Target t = confirmed.get(i);
        java.util.function.Consumer<Boolean> after = ok -> {
            if (!ok) { s.remember(heard, "not sent to " + t.label); finish(heard, confirmed, sent); return; }
            sent.add(t.label);
            s.remember(heard, "sent to " + t.label);
            if (i + 1 < confirmed.size()) s.main.postDelayed(() -> sendNext(heard, pkg, confirmed, text, i + 1, sent), 1500);
            else finish(heard, confirmed, sent);
        };
        if (link != null) WhatsAppChats.sendCopied(s, pkg, t.label, t.number, after);
        else if (t.number != null) { // a saved contact: straight into the chat by number, words typed in, Send pressed
            WhatsAppSender.arm(pkg, text, after);
            AppOpener.open(s, Contacts.whatsappChat(pkg, t.number, text));
        } else {
            WhatsAppChats.send(s, pkg, t.label, text, after);
        }
    }

    private void finish(String heard, List<Target> confirmed, List<String> sent) {
        List<String> notSent = new ArrayList<>();
        for (Target t : confirmed) if (!sent.contains(t.label)) notSent.add(t.label);
        // One chat sent: WhatsAppSender already said "Message sent, Boss."
        if (link == null && confirmed.size() == 1 && notSent.isEmpty()) return;
        String said = Recipients.summary(sent, notSent) + (link == null || notSent.isEmpty() ? "" : " The link is copied: paste it there.");
        s.remember(heard, said);
        WakeWordService.announce(said);
    }
}
