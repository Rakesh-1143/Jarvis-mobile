package com.growthos.jarvis;

import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;

/**
 * The "personal organizer" commands for {@link CommandRunner}: reminders, unit conversion and dates, lists, recall,
 * expenses, automations, routines, and what Jarvis has learned (teach and correct). Main thread only.
 */
final class OrganizerCommands {
    private final WakeWordService s;

    OrganizerCommands(WakeWordService s) { this.s = s; }

    /** Every command type this class carries out. */
    static boolean handles(VoiceCommand.Type t) {
        switch (t) {
            case REMINDER:
            case REMINDER_PLAN:
            case REMINDER_LIST:
            case REMINDER_DELETE:
            case CONVERT:
            case DAY_OF:
            case DAYS_UNTIL:
            case LIST_ADD:
            case LIST_READ:
            case LIST_REMOVE:
            case LIST_CLEAR:
            case RECALL:
            case EXPENSE_ADD:
            case EXPENSE_TOTAL:
            case EXPENSE_UNDO:
            case AUTOMATION_SAVE:
            case AUTOMATION_LIST:
            case AUTOMATION_DELETE:
            case ROUTINE_SAVE:
            case ROUTINE_LIST:
            case ROUTINE_DELETE:
            case LEARNED:
            case RESET_LEARNING:
            case TEACH:
            case CORRECT:
                return true;
            default:
                return false;
        }
    }

    /** The last reminder that was given to the Clock app as a timer, which only the owner can stop there, and when it rings. */
    private String clockTimer;
    private long clockTimerEnds;

    /** Carries out one of the {@link #handles} commands. */
    void run(final String heard, final VoiceCommand c, List<String> guesses, List<AppMatcher.App> apps, boolean fromBrain) {
        switch (c.type) {
            case REMINDER: { // later today ("at 5 pm", "in 10 minutes", "tonight"): a KALKI reminder too, so it can be listed and cancelled
                long now = System.currentTimeMillis(), at = Reminders.todayAt(c.target, c.when, now);
                final String what = ScreenReminder.words(s, c.message); // "remind me about this": names what is on the screen
                if (at < 0) { s.remember(heard, "reminder time unclear: " + c.target); s.say("Boss, I didn't catch when to remind you.", s::endInteraction); return; }
                if (Reminders.useClockTimer(at, now, AutomationStore.canExact(s))) { // soon, and a KALKI alarm may come late: the Clock app's timer is on time
                    final int secs = (int) Math.max(1, (at - now + 999) / 1000);
                    clockTimer = what; clockTimerEnds = at;
                    s.remember(heard, "reminder as a timer in " + Reminders.length(secs) + ": " + what);
                    s.say("Okay Boss, I'll remind you " + Reminders.sayToday(c.target, c.when, at, now) + " " + Reminders.about(what) + ".",
                            () -> { AppOpener.open(s, PhoneActions.timer(secs).putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, what)); s.endInteraction(); });
                    return;
                }
                save(heard, what, at, "none", c.target, null, "I'll remind you " + Reminders.sayToday(c.target, c.when, at, now) + " " + Reminders.about(what) + ".");
                return;
            }
            case REMINDER_PLAN: {
                java.time.LocalDate[] days = RepeatSpan.days(c.when); // "for 5 days", "from monday until march"
                long at = RepeatSpan.first(c.target, days[0], System.currentTimeMillis(), java.util.TimeZone.getDefault());
                String what = ScreenReminder.words(s, c.message), about = Reminders.about(what), when = Reminders.describe(c.target) + RepeatSpan.words(c, java.time.LocalDate.now());
                save(heard, what, at, Reminders.repeatOf(c.target), c.target, days[1], "I'll remind you " + (what.matches(".* at \\d{1,2}:\\d{2} [AP]M") ? when + " " + about : about + " " + when) + "."); // "tomorrow at 4:45 PM about your meeting at 5:00 PM"
                return;
            }
            case REMINDER_LIST: {
                org.json.JSONArray a = AutomationStore.reminders(s); // scheduled messages and quiet time have their own commands
                List<org.json.JSONObject> rs = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) { org.json.JSONObject o = a.optJSONObject(i); if (o != null) rs.add(o); }
                rs.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
                s.remember(heard, "listed " + rs.size() + " reminders");
                final String places = PlaceJobs.also(s); // "when I reach the shop"
                if (rs.isEmpty() && !places.isEmpty()) { s.say("Boss, you have " + places, s::endInteraction); return; }
                if (rs.isEmpty()) { s.say("Boss, you have no reminders. Say: remind me tomorrow at 9 to call Ravi.", s::endInteraction); return; }
                long now = System.currentTimeMillis();
                StringBuilder b = new StringBuilder("Boss, you have ").append(rs.size()).append(rs.size() == 1 ? " reminder. " : " reminders. ");
                for (int i = 0; i < Math.min(5, rs.size()); i++) {
                    org.json.JSONObject o = rs.get(i);
                    String what = DailyBriefing.KIND.equals(o.optString("kind")) ? "Your daily briefing" : WakeWordService.cap(o.optString("text"));
                    b.append(what).append(", ").append(Reminders.when(o.optLong(ClockTimes.INSTEAD, o.optLong("at")), o.optString("repeat"), now)).append(RepeatSpan.note(o, now, java.util.TimeZone.getDefault())).append(ReminderSkip.note(o, now, java.util.TimeZone.getDefault())).append(". ");
                }
                if (rs.size() > 5) b.append("And ").append(rs.size() - 5).append(" more. ");
                if (!places.isEmpty()) b.append("And ").append(places);
                s.say(b.toString().trim(), s::endInteraction);
                return;
            }
            case REMINDER_DELETE: {
                if ("all".equals(c.message) || c.message.startsWith("at:")) { deleteSome(heard, c); return; }
                // "stop the reminder", "snooze the reminder", "delete that reminder": the one that just rang, else a named guess.
                if (c.message.startsWith("rang:") || c.message.isEmpty() && Reminders.vague(c.target)) { thisOne(heard, c.message.startsWith("rang:") ? c.message.substring(5) : "delete"); return; }
                if (ReminderDay.delete(s, heard, c)) return; // "delete today's reminder"
                org.json.JSONArray a = AutomationStore.all(s);
                List<org.json.JSONObject> hits = ReminderPick.of(a, c.target, c.message, System.currentTimeMillis());
                org.json.JSONObject hit = hits.isEmpty() ? null : hits.get(0);
                if (hit == null && PlaceJobs.delete(s, heard, c.target, s::endInteraction)) return; // "remind me to buy milk when I reach the shop"
                if (hit == null && clockTimer != null && System.currentTimeMillis() < clockTimerEnds && Reminders.matches(clockTimer, c.target)) {
                    s.remember(heard, "that reminder runs as a Clock timer");
                    s.say("Boss, the first one is running as a timer in the Clock app. Please stop it there.", s::endInteraction);
                    return;
                }
                if (hit == null) { s.remember(heard, "no reminder " + c.target); s.say("Boss, I didn't find a reminder about " + c.target + ".", s::endInteraction); return; }
                final long at = System.currentTimeMillis();
                final List<org.json.JSONObject> unclear = c.message.isEmpty() ? ReminderPick.unclear(a, c.target, hits) : new ArrayList<>();
                if (unclear.size() > 1) { s.say(ReminderWhich.question(unclear, at).replace("Which one?", "Which one should I delete?"), () -> s.listen(r -> deletePicked(heard, unclear, r, at))); return; }
                deleteThese(heard, unclear.isEmpty() ? hits : unclear);
                return;
            }
            case CONVERT: {
                s.remember(heard, "converted");
                s.say(Convert.answer(c.target.split("\\|")), s::endInteraction);
                return;
            }
            case DAY_OF: { s.remember(heard, "day of " + c.message); s.say(Dates.dayOf(c.target, c.message, System.currentTimeMillis()), s::endInteraction); return; }
            case DAYS_UNTIL: {
                String mmdd = c.target, name = c.message;
                if (mmdd.isEmpty()) { // "amma's birthday": from what Jarvis was told
                    if (s.phoneLocked()) { s.say("Boss, please unlock your phone first. I don't do that on the lock screen.", s::endInteraction); return; }
                    String fact = Memory.recall(Memory.all(s), name);
                    mmdd = fact == null ? null : Dates.find(fact);
                    if (mmdd == null) {
                        s.remember(heard, "no date for " + name);
                        s.say("Boss, you haven't told me when " + Memory.toYou(name) + " is. Say: remember that, and the date.", s::endInteraction);
                        return;
                    }
                    name = WakeWordService.cap(Memory.toYou(name));
                }
                s.remember(heard, "days until " + name);
                s.say(Dates.untilSentence(mmdd, name, System.currentTimeMillis()), s::endInteraction);
                return;
            }
            case LIST_ADD: {
                try {
                    java.util.Map<String, List<String>> all = Lists.load(s);
                    List<String> added = Lists.add(all, c.target, Lists.items(c.message));
                    if (added == null) { s.say("Boss, you already have " + Lists.MAX_LISTS + " lists. Clear one first.", s::endInteraction); return; }
                    Lists.save(s, all);
                    s.remember(heard, "list " + c.target + " +" + added.size());
                    String name = Lists.spoken(c.target);
                    s.say(added.isEmpty() ? "Boss, that's already on your " + name + " list."
                            : "Added " + Lists.join(added) + " to your " + name + " list." + (all.get(c.target).size() > added.size() ? " It has " + all.get(c.target).size() + " items now." : ""), s::endInteraction);
                } catch (Exception e) { s.remember(heard, "list not saved: " + e); s.say("Boss, I couldn't save that.", s::endInteraction); }
                return;
            }
            case LIST_READ: {
                s.remember(heard, "read list " + c.target);
                s.say(Lists.speak(Lists.load(s), c.target), s::endInteraction);
                return;
            }
            case LIST_REMOVE: {
                try {
                    java.util.Map<String, List<String>> all = Lists.load(s);
                    List<String> gone = Lists.remove(all, c.target, Lists.items(c.message));
                    Lists.save(s, all);
                    s.remember(heard, "list removed " + gone.size());
                    if (gone.isEmpty()) { s.say("Boss, " + Lists.join(Lists.items(c.message)) + (c.target.isEmpty() ? " isn't on any list." : " isn't on your " + Lists.spoken(c.target) + " list."), s::endInteraction); return; }
                    List<String> names = new ArrayList<>(); String where = "";
                    for (String g : gone) { String[] p = g.split("\\|", 2); names.add(p[1]); where = p[0]; }
                    s.say("Done, Boss. Removed " + Lists.join(names) + " from your " + Lists.spoken(where) + " list.", s::endInteraction);
                } catch (Exception e) { s.say("Boss, I couldn't change the list.", s::endInteraction); }
                return;
            }
            case LIST_CLEAR: {
                final java.util.Map<String, List<String>> all = Lists.load(s);
                final String name = Lists.spoken(c.target);
                if (!all.containsKey(c.target)) { s.remember(heard, "no list " + c.target); s.say("Boss, your " + name + " list is already empty.", s::endInteraction); return; }
                s.say("Clear all " + all.get(c.target).size() + " items from your " + name + " list, Boss?", () -> s.listen(r -> {
                    boolean yes = false; for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                    if (!yes) { s.remember(heard, "list kept"); s.say("Okay Boss, I kept it.", s::endInteraction); return; }
                    try { all.remove(c.target); Lists.save(s, all); s.remember(heard, "list cleared"); s.say("Cleared your " + name + " list.", s::endInteraction); }
                    catch (Exception e) { s.say("Boss, I couldn't clear it.", s::endInteraction); }
                }));
                return;
            }
            case RECALL: {
                if (c.target.matches("(?:name|full name)")) { String name = WakeWordService.prefs(s).getString(WakeWordService.KEY_NAME, ""); s.remember(heard, "said user's name"); s.say(name.isEmpty() || name.equals("Boss") ? "I call you Boss. For another name, say: call me, and the name." : "You're " + name + ", Boss.", s::endInteraction); return; }
                String fact = Memory.recall(Memory.all(s), c.target);
                if (fact != null) { s.remember(heard, "recalled a fact"); s.say("Boss, you told me: " + Memory.toYou(fact) + ".", s::endInteraction); return; }
                if (!fromBrain && Knowledge.known(s, heard, guesses, apps)) return; // "where is the taj mahal" is no question about the owner's things
                // Not something I was told: Gemini may still know (it also sees the saved facts).
                if (!fromBrain && GeminiClient.hasKey(s) && GeminiClient.online(s)) { s.commands.brain(heard, guesses, apps); return; }
                s.remember(heard, "nothing remembered about " + c.target);
                s.say("Boss, you haven't told me about your " + c.target + " yet. Say: remember that, and the fact.", s::endInteraction);
                return;
            }
            case EXPENSE_ADD: {
                try {
                    Expenses.Entry e = Expenses.add(s, Double.parseDouble(c.target), c.message);
                    s.remember(heard, "expense " + c.target + " " + e.category);
                    double today = Expenses.total(Expenses.all(s), "today", "", System.currentTimeMillis());
                    s.say("Noted, Boss: " + Expenses.money(e.amount) + " rupees for " + c.message + "."
                            + (today > e.amount ? " Today's total: " + Expenses.money(today) + " rupees." : ""), s::endInteraction);
                } catch (Exception ex) { s.remember(heard, "expense not saved: " + ex); s.say("Boss, I couldn't save that expense.", s::endInteraction); }
                return;
            }
            case EXPENSE_TOTAL: {
                s.remember(heard, "spending " + c.target + (c.message.isEmpty() ? "" : " " + c.message));
                s.say(Expenses.summary(Expenses.all(s), c.target, c.message, System.currentTimeMillis()), s::endInteraction);
                return;
            }
            case EXPENSE_UNDO: {
                try {
                    Expenses.Entry gone = Expenses.undo(s);
                    s.remember(heard, gone == null ? "no expense to delete" : "expense deleted");
                    s.say(gone == null ? "Boss, there are no expenses to delete." : "Deleted " + Expenses.money(gone.amount) + " rupees for " + gone.note + ".", s::endInteraction);
                } catch (Exception ex) { s.say("Boss, I couldn't delete it.", s::endInteraction); }
                return;
            }
            case AUTOMATION_SAVE: {
                List<String> steps = java.util.Arrays.asList(c.message.split(" \\| "));
                java.util.Map<String, List<String>> routines = Routines.all(s);
                for (String st : steps)
                    if (st.startsWith("routine:") && !routines.containsKey(AppMatcher.norm(st.substring(8)))) {
                        s.remember(heard, "automation: no routine " + st.substring(8));
                        s.say("Boss, you don't have a routine called " + st.substring(8) + ". Make it first: when I say " + st.substring(8) + ", and the steps.", s::endInteraction);
                        return;
                    }
                try {
                    org.json.JSONObject a = Automations.add(s, c.target, steps);
                    if (a == null) { s.say("Boss, you already have " + Automations.MAX + " automations. Delete one first.", s::endInteraction); return; }
                    s.remember(heard, "automation saved: " + c.target);
                    String when = Automations.describe(c.target);
                    boolean needsListening = !c.target.startsWith("time:") && !c.target.startsWith("once:");
                    s.say("Done, Boss. " + Character.toUpperCase(when.charAt(0)) + when.substring(1) + ", I'll " + Automations.describeSteps(steps) + "."
                            + (needsListening && !WakeWordService.isEnabled(s) ? " Keep Hey Jarvis on so I can notice that." : ""), s::endInteraction);
                } catch (Exception e) { s.remember(heard, "automation not saved: " + e); s.say("Boss, I couldn't save that automation.", s::endInteraction); }
                return;
            }
            case AUTOMATION_LIST: {
                List<org.json.JSONObject> all = Automations.all(s);
                s.remember(heard, "listed " + all.size() + " automations");
                if (all.isEmpty()) { s.say("Boss, you have no automations. Say: every day at 10 PM, turn on do not disturb.", s::endInteraction); return; }
                StringBuilder b = new StringBuilder("Boss, you have ").append(all.size()).append(all.size() == 1 ? " automation. " : " automations. ");
                for (int i = 0; i < Math.min(5, all.size()); i++) {
                    org.json.JSONObject a = all.get(i);
                    String when = Automations.describe(a.optString("trigger"));
                    b.append(Character.toUpperCase(when.charAt(0))).append(when.substring(1)).append(", ").append(Automations.describeSteps(Automations.stepsOf(a))).append(". ");
                }
                s.say(b.toString().trim(), s::endInteraction);
                return;
            }
            case AUTOMATION_DELETE: {
                List<org.json.JSONObject> all = Automations.all(s);
                int gone = 0;
                for (org.json.JSONObject a : all)
                    if ("all".equals(c.target) || Automations.matches(a.optString("trigger"), Automations.stepsOf(a), c.target)) { Automations.remove(s, a.optString("id")); gone++; if (!"all".equals(c.target)) break; }
                s.remember(heard, "deleted " + gone + " automations");
                s.say(gone == 0 ? "Boss, I didn't find an automation about " + c.target + "." : gone == 1 ? "Deleted that automation, Boss." : "Deleted all " + gone + " automations, Boss.", s::endInteraction);
                return;
            }
            case ROUTINE_SAVE: {
                List<String> steps = java.util.Arrays.asList(c.message.split(" \\| "));
                if (!Routines.save(s, c.target, steps)) {
                    s.remember(heard, "routine not saved: limit");
                    s.say("Boss, you already have " + Routines.MAX_ROUTINES + " routines. Delete one first.", s::endInteraction);
                    return;
                }
                s.remember(heard, "routine saved: " + c.target);
                s.say("Done, Boss. When you say " + c.target + ", I'll " + Routines.describe(steps) + ".", s::endInteraction);
                return;
            }
            case ROUTINE_LIST: {
                String names = Routines.names(s);
                s.remember(heard, "listed routines");
                s.say(names.isEmpty() ? "Boss, you have no routines yet. Say: when I say good night, turn on do not disturb and set an alarm for 6 AM."
                        : "Boss, your routines are: " + names + ".", s::endInteraction);
                return;
            }
            case ROUTINE_DELETE: {
                boolean gone = Routines.delete(s, c.target);
                s.remember(heard, gone ? "routine deleted: " + c.target : "no routine " + c.target);
                s.say(gone ? "Deleted the " + c.target + " routine, Boss." : "Boss, there's no routine called " + c.target + ".", s::endInteraction);
                return;
            }
            case LEARNED: {
                s.remember(heard, "read what was learned");
                // The owner's lessons first (they asked for those), then what Jarvis picked up by itself.
                String lessons = Lessons.speak(Lessons.load(s)), learned = Learning.speak(s);
                boolean learnedNothing = Learning.load(s).isEmpty();
                s.say(lessons.isEmpty() ? learned : "Boss, " + lessons + (learnedNothing ? "" : " " + learned.replaceFirst("^Boss, ", "Also, ")), s::endInteraction);
                return;
            }
            case RESET_LEARNING: {
                s.say("Forget everything you taught me, like app names and screen jobs, Boss?", () -> s.listen(r -> {
                    boolean yes = false; for (String g : r) if (g != null && VoiceCommand.isYes(g)) { yes = true; break; }
                    if (yes) { Learning.clear(s); FixLast.forgetNames(s); s.lastOpenSpoken = ""; s.remember(heard, "learning cleared"); s.say("Done, Boss. I've reset what I learned.", s::endInteraction); }
                    else { s.remember(heard, "learning kept"); s.say("Okay Boss, I'll keep it.", s::endInteraction); }
                }));
                return;
            }
            case TEACH: { s.talk.learnAppName(heard, c.target, c.message, apps, false); return; }
            case CORRECT: {
                boolean recent = !s.lastOpenSpoken.isEmpty() && SystemClock.elapsedRealtime() - s.lastOpenAt < WakeWordService.CORRECTION_MS;
                boolean shortName = c.target.isEmpty() || c.target.split(" ").length <= 3;
                if (!recent || !shortName) {
                    // Not a correction of an app just opened: "I meant ..." is then just the command.
                    VoiceCommand again = c.target.isEmpty() ? null : VoiceCommand.parse(c.target);
                    if (again == null || again.type == VoiceCommand.Type.CORRECT) { s.remember(heard, "nothing to correct"); s.say("Boss, I haven't opened an app just now. Say: when I say, a word, open, an app, to teach me.", s::endInteraction); return; }
                    s.commands.execute(c.target, again, java.util.Collections.singletonList(c.target), apps, fromBrain);
                    return;
                }
                final String said = s.lastOpenSpoken;
                Learning.forgetApp(s, said);
                if (!c.target.isEmpty()) { s.talk.learnAppName(heard, said, c.target, apps, true); return; }
                final List<AppMatcher.App> a0 = apps;
                s.say("Sorry Boss. Which app did you mean?", () -> s.listen(r -> {
                    String w = r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
                    if (w.isEmpty() || VoiceCommand.parse(w).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "correction cancelled; forgot " + said); s.say("Okay Boss. I won't guess that one again.", s::endInteraction); return; }
                    s.talk.learnAppName(heard + " -> " + w, said, w.replaceFirst("(?i)^(?:open|i meant|i mean)\\s+", ""), a0, true);
                }));
                return;
            }
            default:
                break; // not an organizer command: CommandRunner checks handles() first
        }
    }
    /** Saves a KALKI reminder (repeat 0 none, 1 daily, 2 weekly) and says {@code words} after "Okay Boss, ". */
    private void save(String heard, String text, long at, String repeat, String when, java.time.LocalDate last, String words) {
        try {
            long now = System.currentTimeMillis();
            org.json.JSONObject r = new org.json.JSONObject().put("id", "voice-" + now).put("text", text).put("at", at)
                    .put("repeat", repeat).put("createdAt", now);
            if (last != null) r.put(RepeatSpan.LAST, last.toString());
            String said = SaveReminder.save(s, r, words);
            s.remember(heard, "reminder " + when + ": " + text);
            s.say(said, s::endInteraction);
        } catch (Exception e) { s.remember(heard, "reminder not saved: " + e); s.say("Boss, I couldn't set that reminder.", s::endInteraction); }
    }

    /**
     * "delete all reminders" (message "all": asks "Delete all N reminders?" first) or "delete the reminder at 5 pm"
     * (message "at:17:00": only reminders due in the next day; asks which when several fit, and asks before deleting a
     * repeating one). KALKI reminders only, never the daily briefing.
     */
    private void deleteSome(final String heard, VoiceCommand c) {
        org.json.JSONArray a = AutomationStore.all(s);
        final List<org.json.JSONObject> mine = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) { org.json.JSONObject o = a.optJSONObject(i); if (AutomationStore.isReminder(o)) mine.add(o); }
        if ("all".equals(c.message)) {
            mine.addAll(Places.reminders(s)); // those for a place too
            if (mine.isEmpty()) { s.remember(heard, "no reminders to delete"); s.say("Boss, you have no reminders to delete.", s::endInteraction); return; }
            s.say(mine.size() == 1 ? "Delete your reminder " + Reminders.about(mine.get(0).optString("text")) + ", Boss?" : "Delete all " + mine.size() + " reminders, Boss?", () -> s.listen(r -> {
                if (!yes(r)) { s.remember(heard, "reminders kept"); s.say("Okay Boss, I kept them.", s::endInteraction); return; }
                for (org.json.JSONObject o : mine) { AutomationStore.remove(s, o.optString("id")); Places.remove(s, o.optString("id")); }
                PlaceWatch.start(s);
                s.remember(heard, "deleted " + mine.size() + " reminders (all)");
                s.say(mine.size() == 1 ? "Deleted it, Boss." : "Deleted all " + mine.size() + " reminders, Boss.", s::endInteraction);
            }));
            return;
        }
        final long now = System.currentTimeMillis();
        final List<org.json.JSONObject> hits = Reminders.atTimeAnyDay(mine, c.message, c.when, now);
        if (hits.isEmpty()) { s.remember(heard, "no reminder " + c.message); s.say("Boss, I didn't find a reminder at that time.", s::endInteraction); return; }
        if (hits.size() > 1) {
            StringBuilder b = new StringBuilder("Boss, you have ").append(hits.size()).append(" reminders then: ");
            for (int i = 0; i < hits.size(); i++) b.append(i == 0 ? "" : i == hits.size() - 1 ? " and " : ", ").append(hits.get(i).optString("text"));
            s.say(b.append(". Which one should I delete?").toString(), () -> s.listen(r -> deletePicked(heard, hits, r, now)));
            return;
        }
        final org.json.JSONObject one = hits.get(0);
        if (!Reminders.repeating(one) && one.optLong("at") < now + Reminders.DAY_MS) { deleteOne(heard, one); return; }
        s.say("Delete your reminder " + Reminders.about(one.optString("text")) + ", " + Reminders.when(one.optLong("at"), one.optString("repeat"), now) + ", Boss?", () -> s.listen(r -> {
            if (yes(r)) deleteOne(heard, one);
            else { s.remember(heard, "repeating reminder kept"); s.say("Okay Boss, I kept it.", s::endInteraction); }
        }));
    }

    /**
     * "stop / dismiss / delete / snooze the reminder" (action "dismiss", "delete" or "snooze:MINUTES"). The reminder
     * notification shown in the last 15 minutes is the one meant: dismiss closes it, snooze brings it back later, delete
     * closes it and asks before deleting one that repeats. With none showing, stop and dismiss do nothing, and for delete a
     * guess is always named and asked about first ("Delete your reminder to X?"), and with several reminders Jarvis asks which.
     */
    private void thisOne(final String heard, String action) {
        final long now = System.currentTimeMillis();
        org.json.JSONArray a = AutomationStore.all(s);
        final List<org.json.JSONObject> mine = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) { org.json.JSONObject o = a.optJSONObject(i); if (AutomationStore.isReminder(o)) mine.add(o); }
        android.app.NotificationManager nm = (android.app.NotificationManager) s.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        android.service.notification.StatusBarNotification shown = rang(nm, now);
        if (shown != null) {
            android.os.Bundle x = shown.getNotification().extras;
            String text = Reminders.shownText(x == null ? null : x.getCharSequence(android.app.Notification.EXTRA_TEXT));
            if (text.isEmpty()) text = "your reminder";
            org.json.JSONObject saved = null; // still saved when it repeats (one-time reminders are deleted when they ring)
            for (org.json.JSONObject o : mine) if (o.optString("id").hashCode() == shown.getId()) saved = o;
            nm.cancel(shown.getTag(), shown.getId());
            int rings = Nag.settle(s, shown.getId()); // one that rings until it is done stops here too
            if (action.startsWith("snooze")) {
                int mins = action.contains(":") ? Integer.parseInt(action.substring(action.indexOf(':') + 1)) : (int) (ReminderReceiver.SNOOZE_MS / 60_000L);
                try {
                    org.json.JSONObject r = ReminderReceiver.snoozed(saved != null ? saved.optString("id") : "rang-" + Integer.toHexString(shown.getId()), text, now);
                    r.put("at", now + mins * 60_000L);
                    if (rings > 0) r.put(Nag.LEFT, rings);
                    AutomationStore.put(s, r);
                } catch (Exception e) { s.remember(heard, "snooze not saved: " + e); s.say("Boss, I couldn't snooze it.", s::endInteraction); return; }
                s.remember(heard, "reminder snoozed " + mins + " min");
                s.say("Okay Boss, I'll remind you again in " + mins + (mins == 1 ? " minute" : " minutes") + " to " + text + ".", s::endInteraction);
                return;
            }
            if (action.equals("delete") && saved != null && Reminders.repeating(saved)) { confirmDelete(heard, saved, now); return; }
            if (saved != null && !Reminders.repeating(saved)) AutomationStore.remove(s, saved.optString("id"));
            s.remember(heard, "rung reminder dismissed");
            s.say(saved != null && Reminders.repeating(saved)
                    ? "Dismissed your reminder " + Reminders.about(text) + ", Boss. It will ring again " + Reminders.when(saved.optLong("at"), saved.optString("repeat"), now) + "."
                    : (action.equals("delete") ? "Deleted" : "Dismissed") + " your reminder " + Reminders.about(text) + ", Boss.", s::endInteraction);
            return;
        }
        if (action.startsWith("snooze")) { s.remember(heard, "snooze: no reminder ringing"); s.say("Boss, no reminder is ringing right now.", s::endInteraction); return; }
        // "stop / dismiss / close the reminder" with none ringing deletes nothing: only "delete the reminder" guesses and asks.
        if (!action.equals("delete")) { s.remember(heard, "stop reminder: none ringing, all kept"); s.say("Boss, no reminder is ringing right now. Your reminders are kept.", s::endInteraction); return; }
        if (mine.isEmpty()) { s.remember(heard, "no reminders to delete"); s.say("Boss, you have no reminders.", s::endInteraction); return; }
        org.json.JSONObject guess = Reminders.guess(mine, now);
        if (guess != null) { confirmDelete(heard, guess, now); return; }
        s.say(Reminders.askWhich(mine, now), () -> s.listen(r -> deletePicked(heard, mine, r, now)));
    }

    /**
     * The answer to "which one should I delete?": "cancel", "keep them", "none" or an answer that fits none keeps them all; one
     * named by its words is deleted (and named), asking first when a single word, its time or its place named it; "both" are deleted.
     */
    private void deletePicked(String heard, List<org.json.JSONObject> among, List<String> said, long now) {
        String by = Reminders.pickedBy(among, said);
        org.json.JSONObject one = by == null ? null : Reminders.pick(among, java.util.Collections.singletonList(by));
        if (one != null && Reminders.oneWord(by)) { confirmDelete(heard, one, now); return; }
        if (one != null) { deleteOne(heard, one); return; } // its words were said, so even a repeating one goes
        List<org.json.JSONObject> some = Reminders.keepAnswer(said) ? new ArrayList<>() : ReminderWhich.pick(among, said, true, now); // "the 5 pm one", "the first one", "both"
        if (some.isEmpty()) { s.remember(heard, "reminders kept: unclear which"); s.say("Okay Boss, I kept them all.", s::endInteraction); return; }
        if (some.size() == 1) { confirmDelete(heard, some.get(0), now); return; }
        if (some.size() == 2) { deleteThese(heard, some); return; }
        s.say("Delete all " + some.size() + " reminders, Boss?", () -> s.listen(r -> {
            if (yes(r)) deleteThese(heard, some);
            else { s.remember(heard, "reminders kept"); s.say("Okay Boss, I kept them.", s::endInteraction); }
        }));
    }

    private void deleteThese(String heard, List<org.json.JSONObject> gone) {
        for (org.json.JSONObject o : gone) AutomationStore.remove(s, o.optString("id"));
        s.remember(heard, gone.size() == 1 ? "reminder deleted" : gone.size() + " reminders deleted");
        s.say(ReminderPick.words(gone), s::endInteraction);
    }

    /** Names the reminder and deletes it only on a yes. */
    private void confirmDelete(final String heard, final org.json.JSONObject o, long now) {
        s.say("Delete your reminder " + Reminders.about(o.optString("text")) + ", " + Reminders.when(o.optLong("at"), o.optString("repeat"), now) + ", Boss?", () -> s.listen(r -> {
            if (yes(r)) deleteOne(heard, o);
            else { s.remember(heard, "reminder kept"); s.say("Okay Boss, I kept it.", s::endInteraction); }
        }));
    }

    /** KALKI's reminder notification that rang in the last {@link Reminders#RANG_MS} and is still showing, or null. */
    private static android.service.notification.StatusBarNotification rang(android.app.NotificationManager nm, long now) {
        if (nm == null) return null;
        android.service.notification.StatusBarNotification[] all;
        try { all = nm.getActiveNotifications(); } catch (Exception e) { ErrorLog.ignored("OrganizerCommands.rang", e); return null; }
        List<android.service.notification.StatusBarNotification> mine = new ArrayList<>();
        for (android.service.notification.StatusBarNotification n : all == null ? new android.service.notification.StatusBarNotification[0] : all)
            if (n != null && ReminderReceiver.CHANNEL.equals(n.getNotification().getChannelId())) mine.add(n);
        long[] at = new long[mine.size()];
        for (int i = 0; i < at.length; i++) at[i] = mine.get(i).getPostTime();
        int i = Reminders.justRang(at, now);
        return i < 0 ? null : mine.get(i);
    }

    private void deleteOne(String heard, org.json.JSONObject o) {
        AutomationStore.remove(s, o.optString("id"));
        s.remember(heard, "reminder deleted");
        s.say("Deleted the reminder " + Reminders.about(o.optString("text")) + ", Boss.", s::endInteraction);
    }

    static boolean yes(List<String> said) {
        for (String g : said) if (g != null && VoiceCommand.isYes(g)) return true;
        return false;
    }
}
