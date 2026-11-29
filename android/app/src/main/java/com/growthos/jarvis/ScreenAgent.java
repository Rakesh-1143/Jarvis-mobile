package com.growthos.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * Jarvis's voice screen agent. It reads the screen (Android accessibility) and does what the user
 * says: "open youtube then scroll down and tap the first video", "tap settings", or a free task
 * like "agent, search for blue shoes on amazon and open the first one" (planned step by step by
 * Gemini from the buttons on screen).
 *
 * Safety:
 *  - never acts on the lock screen, in payment, UPI or bank apps, or in password boxes;
 *  - asks "Tap X, Boss?" and waits for yes before tapping anything that sends, deletes, buys or pays;
 *  - stops at once on "Hey Jarvis" or "stop", and after 12 steps at most;
 *  - screen words are used only for the current command and never saved. Only the free-task
 *    agent sends them to Gemini: up to 40 short button labels, never text typed in boxes.
 */
final class ScreenAgent implements VoiceBus.Handler {
    private static final String TAG = "JarvisScreenAgent";
    private static final int MAX_AGENT_STEPS = 12, MAX_ELEMENTS = 40;
    private static volatile ScreenAgent instance;

    static ScreenAgent get(Context c) {
        ScreenAgent a = instance;
        if (a == null) synchronized (ScreenAgent.class) { if ((a = instance) == null) instance = a = new ScreenAgent(c.getApplicationContext()); }
        return a;
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    /** Changes on every new task and on "stop", so old steps see they are cancelled. */
    private volatile int job;
    private volatile boolean busy;

    private ScreenAgent(Context app) { this.app = app; }

    /** Stops the running task now (payment app opened, Jarvis control turned off...). */
    void cancel() { job++; busy = false; }

    @Override public boolean onCommand(String heard, List<String> guesses, VoiceBus.Turn turn) {
        if (ScreenSteps.isStop(heard)) {
            if (!busy) return false; // normal "stop" (music, listening) is not ours
            cancel();
            turn.say("Stopped, Boss.");
            return true;
        }
        if (!WhatsAppSender.running() || locked()) return false;

        String goal = ScreenSteps.goal(heard);
        if (goal != null) { start(); runAgent(goal, turn, job, 0, new ArrayList<>()); return true; }

        VoiceCommand vc = VoiceCommand.parse(heard);
        List<ScreenSteps.Step> steps = ScreenSteps.parse(heard);
        if (steps != null && steps.size() == 1 && steps.get(0).kind == ScreenSteps.Kind.TAP && vc.type == VoiceCommand.Type.TAP) {
            // A single "tap X": done here so risky buttons (send, delete, buy) ask first.
            start(); runSteps(steps, 0, turn, job); return true;
        }
        boolean free = vc.type == VoiceCommand.Type.UNKNOWN || vc.type == VoiceCommand.Type.OPEN_APP || vc.type == VoiceCommand.Type.TAP || vc.type == VoiceCommand.Type.TYPE || vc.type == VoiceCommand.Type.SCROLL;
        if (!free) return false; // Jarvis already knows this one (WhatsApp, YouTube search, calls...)
        if (steps != null && steps.size() >= 2) { start(); runSteps(steps, 0, turn, job); return true; }
        if (steps == null && ScreenSteps.looksMulti(heard) && vc.type == VoiceCommand.Type.UNKNOWN && GeminiClient.hasKey(app)) {
            start(); runAgent(heard, turn, job, 0, new ArrayList<>()); return true;
        }
        return false;
    }

    private void start() { job++; busy = true; }

    private boolean locked() {
        KeyguardManager km = (KeyguardManager) app.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked();
    }

    /** Null if it's fine to act now; else what to say and why we stop. */
    private String unsafe(VoiceBus.Turn turn, int myJob) {
        if (myJob != job || !turn.active()) return "";
        if (!WhatsAppSender.running()) return "Boss, Jarvis control is off, so I stopped.";
        if (locked()) return "Boss, the phone is locked, so I stopped.";
        String fg = WhatsAppSender.frontPackage();
        if (fg != null && (WhatsAppSender.payApp(fg) || WhatsAppSender.blocked(fg))) return "Boss, that's a money or private app. I don't touch it, so I stopped.";
        return null;
    }

    private void finish(VoiceBus.Turn turn, int myJob, String text) {
        if (myJob != job) return;
        busy = false;
        if (text == null || text.isEmpty()) turn.done(); else turn.say(text);
    }

    /** Stops if not safe. True if we may go on. */
    private boolean check(VoiceBus.Turn turn, int myJob) {
        String why = unsafe(turn, myJob);
        if (why == null) { turn.working(); return true; }
        if (myJob == job) { busy = false; if (!why.isEmpty()) turn.say(why); }
        return false;
    }

    // ---------- simple steps ----------

    private void runSteps(List<ScreenSteps.Step> steps, int i, VoiceBus.Turn turn, int myJob) {
        if (!check(turn, myJob)) return;
        if (i >= steps.size()) { finish(turn, myJob, steps.size() == 1 ? null : "Done, Boss."); return; }
        ScreenSteps.Step s = steps.get(i);
        Runnable next = () -> runSteps(steps, i + 1, turn, myJob);
        boolean last = i == steps.size() - 1;
        switch (s.kind) {
            case OPEN: {
                String label = openApp(s.arg);
                if (label == null) { finish(turn, myJob, "Boss, I could not find the app " + s.arg + "."); return; }
                main.postDelayed(next, 2500);
                return;
            }
            case TAP: tapStep(s.arg, 0, turn, myJob, last && steps.size() == 1, next); return;
            case TYPE: {
                String r = WhatsAppSender.type(s.arg);
                if ("password".equals(r)) { finish(turn, myJob, "Boss, that's a password box. I don't type there."); return; }
                if (!"ok".equals(r)) { finish(turn, myJob, "Boss, I don't see a text box to type in."); return; }
                main.postDelayed(next, 600);
                return;
            }
            case SEARCH:
                WhatsAppSender.searchInApp(s.arg, r -> {
                    if ("searched".equals(r) || "asked".equals(r)) main.postDelayed(next, 1500);
                    else finish(turn, myJob, "Boss, I couldn't find a search box here.");
                });
                return;
            case SCROLL_DOWN: case SCROLL_UP:
                if (!WhatsAppSender.scroll(s.kind == ScreenSteps.Kind.SCROLL_DOWN)) { finish(turn, myJob, "Boss, I couldn't scroll here."); return; }
                main.postDelayed(next, 900);
                return;
            case BACK: WhatsAppSender.back(); main.postDelayed(next, 900); return;
            case HOME: WhatsAppSender.global(AccessibilityService.GLOBAL_ACTION_HOME); main.postDelayed(next, 900); return;
            case WAIT: main.postDelayed(next, 2000); return;
            case READ: {
                String seen = WhatsAppSender.readScreen();
                if (last) { finish(turn, myJob, seen == null || seen.isEmpty() ? "Boss, I can't read anything here." : seen); return; }
                main.post(next);
                return;
            }
        }
    }

    /** Finds the item (tries again while the screen loads), asks first if it's risky, then taps. */
    private void tapStep(String what, int attempt, VoiceBus.Turn turn, int myJob, boolean only, Runnable next) {
        if (!check(turn, myJob)) return;
        AccessibilityNodeInfo n = WhatsAppSender.find(what);
        if (n == null) {
            if (attempt < 2) { main.postDelayed(() -> tapStep(what, attempt + 1, turn, myJob, only, next), 1000); return; }
            finish(turn, myJob, "Boss, I can't see " + what + " on the screen.");
            return;
        }
        String label = WhatsAppSender.label(n).trim();
        Runnable tap = () -> {
            if (!check(turn, myJob)) return;
            AccessibilityNodeInfo again = WhatsAppSender.find(what); // the screen may have changed while asking
            if (again == null || !WhatsAppSender.tapNode(again)) { finish(turn, myJob, "Boss, I couldn't tap " + what + "."); return; }
            if (only) finish(turn, myJob, "Tapped " + shortText(label.isEmpty() ? what : label) + ".");
            else main.postDelayed(next, 1200);
        };
        if (ScreenSteps.risky(label) || ScreenSteps.risky(what)) confirm("Tap " + shortText(label.isEmpty() ? what : label) + ", Boss?", turn, myJob, tap);
        else tap.run();
    }

    private void confirm(String question, VoiceBus.Turn turn, int myJob, Runnable yes) {
        turn.ask(question, answer -> {
            if (myJob != job) return;
            if (VoiceCommand.isYes(answer)) yes.run();
            else finish(turn, myJob, "Okay Boss, I didn't tap it.");
        });
    }

    /** Opens an installed app by its spoken name. Returns its label, or null if not found. */
    private String openApp(String name) {
        AppMatcher.App a = AppMatcher.match(name, WakeWordService.launcherApps(app));
        if (a == null || WhatsAppSender.blocked(a.packageName) || WhatsAppSender.payApp(a.packageName)) return null;
        Intent launch = app.getPackageManager().getLaunchIntentForPackage(a.packageName);
        if (launch == null) return null;
        AppOpener.open(app, launch);
        return a.label;
    }

    private static String shortText(String s) { return s.length() > 40 ? s.substring(0, 40) : s; }

    // ---------- free task, planned by Gemini ----------

    private static final String AGENT_RULES = "You control an Android phone screen for the user (called Boss) by voice. "
            + "Each turn you get the task, the steps done so far, the app on screen and a numbered list of items on screen. "
            + "Reply with ONLY one JSON object for the next single step: "
            + "{\"action\":\"tap|type|scroll_down|scroll_up|back|home|open_app|wait|done|stop\",\"id\":<item number for tap/type/scroll>,\"text\":\"<text to type, or app name for open_app>\",\"enter\":true|false,\"say\":\"<short spoken words for done/stop>\"}. "
            + "Rules: one step at a time; use open_app to start an app; type into an item marked [box]; set enter=true to press search/enter after typing; "
            + "when the task is finished reply done with a one-sentence answer in say; if you can't do it or need the user, reply stop and say why. "
            + "Never open or act in banking, UPI, payment, wallet or password apps. Never enter passwords, OTPs, card or bank numbers.";

    private void runAgent(String goal, VoiceBus.Turn turn, int myJob, int step, List<String> done) {
        if (!check(turn, myJob)) return;
        if (!GeminiClient.hasKey(app)) { finish(turn, myJob, "Boss, for free tasks on screen I need your Gemini key. Add it in KALKI settings."); return; }
        if (step >= MAX_AGENT_STEPS) { finish(turn, myJob, "Boss, that took too many steps, so I stopped here."); return; }
        if (step == 0) turn.working();
        final List<AccessibilityNodeInfo> items = WhatsAppSender.elements(MAX_ELEMENTS);
        String fg = WhatsAppSender.foregroundApp();
        StringBuilder p = new StringBuilder("Task: ").append(goal).append("\nApp on screen: ").append(fg == null ? "home screen or unknown" : fg).append("\nDone so far: ");
        p.append(done.isEmpty() ? "nothing" : String.join("; ", done)).append("\nItems on screen:\n");
        for (int i = 0; i < items.size(); i++) p.append(i + 1).append(". ").append(describe(items.get(i))).append('\n');
        final String prompt = p.toString();
        net.execute(() -> {
            String reply = GeminiClient.plan(app, AGENT_RULES, prompt);
            main.post(() -> act(goal, turn, myJob, step, done, items, reply));
        });
    }

    /** One item for the prompt: its kind and a short label. Text typed in boxes is not sent. */
    private static String describe(AccessibilityNodeInfo n) {
        String kind = n.isEditable() ? "[box]" : n.isScrollable() ? "[list]" : n.isClickable() ? "[button]" : "[text]";
        String l;
        if (n.isEditable()) {
            CharSequence hint = android.os.Build.VERSION.SDK_INT >= 26 ? n.getHintText() : null;
            l = hint == null ? "text box" : hint.toString();
        } else l = WhatsAppSender.label(n);
        l = l.replaceAll("\\s+", " ").trim();
        if (l.length() > 60) l = l.substring(0, 60);
        return kind + " " + l;
    }

    private void act(String goal, VoiceBus.Turn turn, int myJob, int step, List<String> done, List<AccessibilityNodeInfo> items, String reply) {
        if (!check(turn, myJob)) return;
        JSONObject j;
        try {
            if (reply == null) throw new Exception("no reply");
            int a = reply.indexOf('{'), b = reply.lastIndexOf('}');
            j = new JSONObject(reply.substring(a, b + 1));
        } catch (Exception e) {
            finish(turn, myJob, "Boss, I couldn't plan that right now. Please try again.");
            return;
        }
        String action = j.optString("action", "stop").toLowerCase(Locale.ROOT);
        int id = j.optInt("id", 0);
        AccessibilityNodeInfo item = id >= 1 && id <= items.size() ? items.get(id - 1) : null;
        String text = j.optString("text", "").trim(), say = j.optString("say", "").trim();
        Runnable next = () -> runAgent(goal, turn, myJob, step + 1, done);
        android.util.Log.i(TAG, "step " + step + ": " + action + (item == null ? "" : " #" + id));
        switch (action) {
            case "done": finish(turn, myJob, say.isEmpty() ? "Done, Boss." : say); return;
            case "stop": finish(turn, myJob, say.isEmpty() ? "Boss, I couldn't finish that." : say); return;
            case "open_app": {
                String label = openApp(text);
                if (label == null) { finish(turn, myJob, "Boss, I could not find the app " + text + "."); return; }
                done.add("opened " + label);
                main.postDelayed(next, 2500);
                return;
            }
            case "tap": {
                if (item == null) { finish(turn, myJob, "Boss, I got lost on this screen, so I stopped."); return; }
                String label = shortText(WhatsAppSender.label(item).trim());
                Runnable tap = () -> {
                    if (!check(turn, myJob)) return;
                    if (!WhatsAppSender.tapNode(item)) { finish(turn, myJob, "Boss, I couldn't tap " + label + "."); return; }
                    done.add("tapped " + label);
                    main.postDelayed(next, 1500);
                };
                if (ScreenSteps.risky(label)) confirm("Tap " + label + ", Boss?", turn, myJob, tap);
                else tap.run();
                return;
            }
            case "type": {
                if (item == null || !item.isEditable() || item.isPassword() || text.isEmpty()) { finish(turn, myJob, "Boss, I couldn't find where to type."); return; }
                if (!WhatsAppSender.typeInto(item, text)) { finish(turn, myJob, "Boss, I couldn't type there."); return; }
                done.add("typed '" + shortText(text) + "'" + (j.optBoolean("enter") ? " and pressed enter" : ""));
                if (j.optBoolean("enter")) main.postDelayed(() -> { WhatsAppSender.enter(item); main.postDelayed(next, 1500); }, 400);
                else main.postDelayed(next, 700);
                return;
            }
            case "scroll_down": case "scroll_up": {
                boolean down = "scroll_down".equals(action);
                WhatsAppSender.scrollNode(item != null && item.isScrollable() ? item : null, down);
                done.add(down ? "scrolled down" : "scrolled up");
                main.postDelayed(next, 1000);
                return;
            }
            case "back": WhatsAppSender.back(); done.add("went back"); main.postDelayed(next, 1000); return;
            case "home": WhatsAppSender.global(AccessibilityService.GLOBAL_ACTION_HOME); done.add("went home"); main.postDelayed(next, 1000); return;
            case "wait": done.add("waited"); main.postDelayed(next, 2000); return;
            default: finish(turn, myJob, "Boss, I couldn't finish that.");
        }
    }
}
