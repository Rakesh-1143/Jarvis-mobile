package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/**
 * Voice side of scheduled WhatsApp messages for {@link WakeWordService}: "after 10 minutes send a message to Ravi
 * saying hi" (finds the contact, asks which one when the name fits several, reads it back and saves it after a spoken
 * yes), "list my scheduled messages", "cancel the message to Ravi". {@link ScheduledSender} sends them later.
 * Runs on the service's main thread only.
 */
final class ScheduledMessageCommands {
    private final WakeWordService s;

    ScheduledMessageCommands(WakeWordService s) { this.s = s; }

    static boolean handles(VoiceCommand.Type t) {
        return t == VoiceCommand.Type.SEND_LATER || t == VoiceCommand.Type.SCHEDULED_LIST || t == VoiceCommand.Type.SCHEDULED_CANCEL;
    }

    void run(String heard, VoiceCommand c, List<String> guesses) {
        switch (c.type) {
            case SEND_LATER: sendLater(heard, c, guesses); return;
            case SCHEDULED_LIST: list(heard); return;
            default: cancel(heard, c.target, c.message);
        }
    }

    // ---------- "after 10 minutes send a message to Ravi saying hi" ----------

    private void sendLater(String heard, VoiceCommand c, List<String> guesses) {
        String pkg = Contacts.whatsappPackage(s);
        if (pkg == null) { s.remember(heard, "send later: WhatsApp not installed"); s.say("Boss, WhatsApp is not installed, so I can't send it later.", s::endInteraction); return; }
        if (!Contacts.allowed(s)) { s.remember(heard, "send later: contacts permission needed"); s.say("Boss, please allow contacts under Basics to get started in Jarvis setup, then ask me again.", s::endInteraction); return; }
        List<String> names = s.people.several(c.target);
        if (names != null && names.size() > 1) { s.talk.runAnswered(heard, c); return; } // one each, read back one by one
        if (ScheduledSender.pending(s).size() >= ScheduledMessages.MAX_PENDING) {
            s.say("Boss, you already have " + ScheduledMessages.MAX_PENDING + " scheduled messages. Cancel one first.", s::endInteraction);
            return;
        }
        c.when = ChangedMind.forWish(ScheduledMessages.forWish(c.when, c.message), c.message, heard);
        long now = System.currentTimeMillis();
        // A repeating one ("every day at 9") always has a next time within a week.
        String problem = RepeatingMessages.isRepeat(c.when) ? null : ScheduledMessages.problem(ScheduledMessages.at(c.when, now), now);
        if ("soon".equals(problem) && ScheduledMessages.at(c.when, now) < now) { s.remember(heard, "send later: that time is over"); s.say("Boss, that time is already over. Nothing was scheduled.", s::endInteraction); return; }
        if ("soon".equals(problem)) { s.say("Boss, that's less than a minute away. Say: send a message to " + c.target + ", to send it now.", s::endInteraction); return; }
        if ("far".equals(problem)) { s.say("Boss, I can schedule messages up to a year ahead.", s::endInteraction); return; }

        List<AppMatcher.App> people = Contacts.withNumbers(s);
        List<String> labels = new ArrayList<>();
        for (AppMatcher.App a : people) labels.add(a.label);
        s.notePerson(c.target);

        if (ChatNames.saysGroup(c.target)) { chat(heard, c, pkg); return; }
        // "Ravi" with Ravi Kumar and Ravi Teja in the contacts: ask, never guess who gets the message.
        List<String> same = ScheduledMessages.sameName(c.target, labels);
        if (same.size() >= 2) { choose(heard, c, people, same, whichQuestion(c.target, same, people)); return; }
        AppMatcher.App who = AppMatcher.matchName(c.target, people);
        VoiceCommand used = c;
        for (int i = 0; who == null && guesses != null && i < guesses.size(); i++) { // another guess may have the name right
            VoiceCommand gc = VoiceCommand.parse(guesses.get(i));
            // Not a sentence with several names: "amma and sid" would give Sid's message to Amma.
            if (gc.type == VoiceCommand.Type.SEND_LATER && s.people.several(gc.target) == null) { who = AppMatcher.matchName(gc.target, people); if (who != null) used = gc; }
        }
        if (who == null) {
            List<String> close = NameSuggest.similar(c.target, labels, 3);
            if (close.isEmpty() && WhatsAppSender.running()) { chat(heard, c, pkg); return; } // someone not saved may still be a WhatsApp chat
            if (close.isEmpty()) { s.remember(heard, "send later: no contact " + c.target); s.say("Boss, I couldn't find " + c.target + " in your contacts.", s::endInteraction); return; }
            choose(heard, c, people, close, NameSuggest.ask(c.target, close));
            return;
        }
        words(heard, used.message.isEmpty() ? c : used, who, pkg);
    }

    /** A group (or someone not saved): the chat is looked up by its title in WhatsApp now, so the exact one is read back. */
    private void chat(String heard, VoiceCommand c, String pkg) {
        if (!WhatsAppSender.running()) {
            s.remember(heard, "send later: " + c.target + " not looked up (Jarvis control off)");
            s.say("Boss, to schedule messages to WhatsApp groups, turn on Jarvis control under Basics to get started in Jarvis setup.", s::endInteraction);
            return;
        }
        final int myTurn = s.turn;
        s.main.removeCallbacks(s.watchdog); // looking takes a few seconds
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.updateNotification("Looking for " + c.target + " in WhatsApp…", false);
        WhatsAppChats.find(s, pkg, c.target, titles -> {
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
            if (titles == null || titles.isEmpty()) {
                s.remember(heard, "send later: " + (titles == null ? "couldn't search WhatsApp for " : "no WhatsApp chat matches ") + c.target);
                s.say(titles == null ? "Boss, I couldn't search WhatsApp for " + c.target + ". Nothing was scheduled." : Recipients.notFound(c.target), s::endInteraction);
                return;
            }
            if (titles.size() == 1) { words(heard, c, new AppMatcher.App(titles.get(0), ""), pkg); return; }
            s.remember(heard, "send later: several WhatsApp chats match " + c.target + ": " + titles);
            if (titles.size() > ChatNames.MAX_CHOICES) { s.say(ChatNames.whichChat(c.target, titles), s::endInteraction); return; }
            s.say(ChatNames.whichChat(c.target, titles), () -> s.listen(r -> {
                int pick = -1;
                for (String g : r) { pick = ChatNames.pickChat(g, titles); if (pick >= 0) break; }
                if (pick < 0) { s.remember(heard, "send later: no chat picked"); s.say("Okay Boss, not scheduled.", s::endInteraction); return; }
                words(heard, c, new AppMatcher.App(titles.get(pick), ""), pkg);
            }));
        });
    }

    /**
     * "Which Ravi: Ravi Kumar or Ravi Teja?" only when the choices really carry the name; look-alikes ("rajesh":
     * Rakesh or Ramesh Babu) get "I couldn't find rajesh. Did you mean ...?" instead.
     */
    static String whichQuestion(String target, List<String> options, List<AppMatcher.App> people) {
        List<AppMatcher.App> picked = new ArrayList<>();
        for (String o : options) for (AppMatcher.App a : people) if (a.label.equals(o)) { picked.add(a); break; }
        return !picked.isEmpty() && AppMatcher.notNamed(target, picked) ? NameSuggest.ask(target.trim(), options) : ScheduledMessages.askWhich(target, options);
    }

    /** Asks which contact, then goes on with the one picked. */
    private void choose(String heard, VoiceCommand c, List<AppMatcher.App> people, List<String> options, String question) {
        s.remember(heard, "send later: asked which of " + options);
        s.say(question, () -> s.listen(r -> {
            int pick = -1;
            for (String g : r) { pick = NameSuggest.pick(g, options); if (pick >= 0) break; }
            if (pick >= 0) for (AppMatcher.App a : people) if (a.label.equals(options.get(pick))) { words(heard, c, a, Contacts.whatsappPackage(s)); return; }
            s.remember(heard, "send later: no contact picked");
            s.say("Okay Boss, not scheduled.", s::endInteraction);
        }));
    }

    /** Asks for the words if they're missing, then reads it all back. */
    private void words(String heard, VoiceCommand c, AppMatcher.App person, String pkg) {
        if (pkg == null) { s.say("Boss, WhatsApp is not installed.", s::endInteraction); return; }
        if (!c.message.isEmpty()) { confirm(heard, c.when, person, pkg, c.message); return; }
        s.say("What should I say to " + person.label + "?", () -> s.listen(r -> {
            String w = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
            if (w.isEmpty() || VoiceCommand.isNo(w)) { s.remember(heard, "send later: no words"); s.say("Okay Boss, not scheduled.", s::endInteraction); return; }
            confirm(heard, c.when, person, pkg, MessageTidy.clean(w));
        }));
    }

    /**
     * "Boss, in 10 minutes I'll send hi to Ravi Kumar on WhatsApp. Okay?", or for a repeating one "Boss, every day at
     * 9:00 AM I'll send good morning to Amma on WhatsApp, starting tomorrow at 9:00 AM. Okay?" Saved only after a clear yes.
     */
    private void confirm(String heard, String when, AppMatcher.App person, String pkg, String text) {
        long now = System.currentTimeMillis();
        boolean repeat = RepeatingMessages.isRepeat(when), chat = person.packageName.isEmpty();
        String said = ScheduledMessages.describe(ScheduledMessages.at(when, now), now);
        String ask = repeat ? "Boss, " + RepeatingMessages.describe(when) + " I'll send " + text + " to " + person.label + " on WhatsApp, starting " + said + ". Okay?"
                : "Boss, " + said + " I'll send " + text + " to " + person.label + " on WhatsApp. Okay?";
        s.say(ask, () -> s.listen(r -> {
            boolean yes = false;
            for (String g : r) if (g != null) { // best first: a "no" is never overruled by a lower guess that reads "yes"
                if (VoiceCommand.isYes(g) || g.trim().toLowerCase(java.util.Locale.ROOT).matches("(?:yes\\s+)?(?:schedule it|save it|ok(?:ay)? schedule)")) { yes = true; break; }
                if (Recipients.noOrDoubt(g)) break;
            }
            String other = yes || repeat || r.isEmpty() ? null : SendWhen.otherTime(when, r.get(0)); // "no, at 9": the same message then, asked again
            if (other != null && !other.equals(when) && ScheduledMessages.problem(ScheduledMessages.at(other, now), now) == null) { confirm(heard, other, person, pkg, text); return; }
            if (!yes) { s.remember(heard, "send later: not confirmed"); s.say("Okay Boss, not scheduled.", s::endInteraction); return; }
            long t = System.currentTimeMillis(), at = ScheduledMessages.at(when, t); // "in 10 minutes" counts from the yes
            try {
                JSONObject saved = ScheduledSender.save(s, person.label, person.packageName, pkg, text, at, repeat ? when : null, chat);
                String whenSaid = repeat ? RepeatingMessages.describe(when) + ", starting " + ScheduledMessages.describe(at, t) : ScheduledMessages.describe(at, t);
                s.remember(heard, "scheduled WhatsApp to " + person.label + " " + whenSaid);
                StringBuilder b = new StringBuilder("Done, Boss. I'll send it ").append(whenSaid).append(".");
                if (repeat) b.append(" Each time I'll count down 10 seconds first, so you can cancel it. Say: cancel the message to ").append(person.label).append(", to stop it.");
                android.app.KeyguardManager km = (android.app.KeyguardManager) s.getSystemService(android.content.Context.KEYGUARD_SERVICE);
                if (!WhatsAppSender.isOn(s) && chat) b.append(" Jarvis control is off, so I'll show a notification and you pick the group and tap send.");
                else if (!WhatsAppSender.isOn(s)) b.append(" Jarvis control is off. If they have a WhatsApp notification on your phone then, I'll send it as a reply to it by itself; otherwise I'll show a notification and you tap send. Turn on Jarvis control under Basics to get started in Jarvis setup to always send it by itself.");
                else if (!WhatsAppSender.running()) b.append(" Jarvis control is switched on but Android has stopped it. Turn it off and on again in accessibility settings, or I can't press send.");
                else if (km != null && km.isKeyguardSecure()) b.append(" If your phone is locked with a PIN then, I'll turn the screen on and send it the moment you unlock.");
                if (!saved.optBoolean("exact", true)) b.append(" It may be a few minutes late until you allow alarms and reminders under Always on in Jarvis setup.");
                s.say(b.toString(), s::endInteraction);
            } catch (Exception e) {
                s.remember(heard, "send later: not saved: " + e);
                s.say("Boss, I couldn't schedule that message.", s::endInteraction);
            }
        }));
    }

    // ---------- list and cancel ----------

    private void list(String heard) {
        List<JSONObject> all = RepeatingMessages.oneEach(ScheduledSender.pending(s));
        s.remember(heard, "listed " + all.size() + " scheduled messages");
        if (all.isEmpty()) { s.say("Boss, you have no scheduled WhatsApp messages. Say: after 10 minutes, send a message to Ravi saying hi.", s::endInteraction); return; }
        long now = System.currentTimeMillis();
        StringBuilder b = new StringBuilder("Boss, you have ").append(all.size()).append(all.size() == 1 ? " scheduled WhatsApp message. " : " scheduled WhatsApp messages. ");
        for (int i = 0; i < Math.min(5, all.size()); i++) {
            JSONObject o = all.get(i);
            b.append("To ").append(o.optString("to")).append(", ").append(RepeatingMessages.when(o, now)).append(": ").append(o.optString("message")).append(". ");
        }
        if (all.size() > 5) b.append("And ").append(all.size() - 5).append(" more.");
        s.say(b.toString().trim(), s::endInteraction);
    }

    /** words: "good morning" or "9 am" in "cancel the good morning / 9 am message to Amma" (picks among that person's messages), or "". */
    private void cancel(String heard, String target, String words) {
        List<JSONObject> pending = ScheduledSender.pending(s), all = RepeatingMessages.oneEach(pending);
        if (all.isEmpty()) { s.remember(heard, "no scheduled messages to cancel"); s.say("Boss, you have no scheduled WhatsApp messages.", s::endInteraction); return; }
        List<JSONObject> gone = new ArrayList<>();
        if ("all".equals(target)) gone.addAll(all);
        else if (target.isEmpty()) {
            if (all.size() > 1) { s.say("Boss, you have " + all.size() + " scheduled messages. Say: cancel the message to, and the name.", s::endInteraction); return; }
            gone.add(all.get(0));
        } else {
            List<String> names = new ArrayList<>();
            for (JSONObject o : all) names.add(o.optString("to"));
            List<Integer> hits = ScheduledMessages.matching(names, target);
            java.util.Set<String> people = new java.util.LinkedHashSet<>();
            for (int i : hits) people.add(names.get(i));
            if (hits.isEmpty()) { s.remember(heard, "no scheduled message to " + target); s.say("Boss, there's no scheduled message to " + target + ".", s::endInteraction); return; }
            if (people.size() > 1) { s.say(ScheduledMessages.askWhich(target, new ArrayList<>(people)) + " Say: cancel the message to, and the full name.", s::endInteraction); return; }
            for (int i : hits) gone.add(all.get(i));
            if (words != null && !words.isEmpty()) { // "the good morning / 9 am / Monday message": only that one
                List<JSONObject> picked = ScheduledMessages.pick(gone, words);
                if (picked.isEmpty()) {
                    String to = gone.get(0).optString("to");
                    s.remember(heard, "no scheduled message to " + to + " with those words");
                    s.say("Boss, I couldn't find that message to " + to + ". Say: list my scheduled messages, or: cancel the message to " + to + ".", s::endInteraction);
                    return;
                }
                gone = picked;
            }
        }
        // A repeating message stops for good: its next time and one counting down right now (same series) both go.
        java.util.Set<String> series = new java.util.HashSet<>();
        for (JSONObject o : gone) series.add(RepeatingMessages.series(o));
        boolean repeating = false;
        for (JSONObject o : pending) if (series.contains(RepeatingMessages.series(o))) { repeating |= RepeatingMessages.repeats(o); ScheduledSender.cancel(s, o.optString("id")); }
        s.remember(heard, "cancelled " + gone.size() + " scheduled messages");
        s.say(gone.size() == 1 ? "Okay Boss, I won't send the message to " + gone.get(0).optString("to") + (repeating ? " any more." : ".")
                : "Okay Boss, cancelled " + gone.size() + " scheduled messages.", s::endInteraction);
    }
}
