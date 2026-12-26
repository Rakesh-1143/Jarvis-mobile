package com.growthos.jarvis;

import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.function.Consumer;

/**
 * Screen jobs typed on Jarvis's own page, not spoken ("agent: order milk on blinkit").
 *
 * The job runs exactly like a spoken one: same steps, same Stop button, same safety rules. Only the questions differ:
 * Jarvis speaks the question and also shows it in a card with Yes and No buttons, so the owner can answer by tapping
 * or by saying "Hey Jarvis" and the answer. No answer within 30 seconds counts as no, and the job stops.
 */
final class AgentTyped {
    private AgentTyped() { }

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final long ANSWER_MS = 30_000L;

    /** Puts how a job ended into the chat of Jarvis's page, when it is open (MainActivity). */
    static volatile Consumer<String> page;

    /** The words Jarvis's page shows back: that the job starts, or what it still needs. Null when the text isn't a screen job. */
    static String start(String typed) {
        String goal = AgentRules.typedGoal(typed);
        return goal == null ? null : startJob(goal, false);
    }

    /** Starts a job that was asked for in other words (run the last job again, dry run): the words to show back. */
    static String startJob(String goal, boolean dry) {
        WhatsAppSender s = WhatsAppSender.service();
        if (s == null || !WhatsAppSender.running()) return "Boss, I can't touch the screen yet, so nothing was done. Turn on Jarvis control under Basics to get started in Jarvis setup, then ask me again.";
        // "open youtube then tap shorts": steps Jarvis knows are done at once, without asking the AI about every screen.
        List<ScreenSteps.Step> steps = dry ? null : ScreenSteps.parse(goal);
        boolean simple = steps != null && steps.size() > 1;
        if (!simple && !AgentCall.canAsk(s)) return GeminiClient.hasKey(s) ? "Boss, there's no internet, so I couldn't start that. Ask me again when you're online."
                : "Boss, I need an AI key for screen jobs, so nothing was done. Add one in Jarvis setup, then ask me again.";
        Turn t = new Turn();
        main.post(() -> { if (simple) ScreenAgent.runChain(goal, steps, t); else ScreenAgent.start(goal, t, false, dry); });
        return dry ? "Dry run, Boss. I'll look at the screen and tell you my plan." : "On it, Boss. Watch the screen. Tap Stop, or say Hey Jarvis stop, to end it.";
    }

    /** A spoken answer ("Hey Jarvis, yes") to a typed job's open question. True when it was taken. */
    static boolean answer(String heard) {
        Turn t = Turn.waiting;
        if (t == null || t.pending == null) return false;
        t.reply(heard);
        return true;
    }

    /** One typed job's back-and-forth. Speaks through Jarvis's voice; questions also get a Yes/No card. */
    static final class Turn implements VoiceBus.Turn {
        static volatile Turn waiting;
        private volatile boolean active = true;
        private volatile Consumer<String> pending;
        private long askedAt;
        private View card;

        @Override public void say(String text) {
            if (!active) return;
            active = false;
            forget();
            closeCard();
            VoiceBus.speak(text);
            Consumer<String> chat = page;
            if (chat != null && text != null && !text.isEmpty()) chat.accept(text);
        }

        @Override public void sayThen(String text, Runnable next) {
            if (!active) return;
            VoiceBus.speak(text);
            main.postDelayed(() -> { if (active) next.run(); }, 600);
        }

        @Override public void ask(String text, Consumer<String> answer) {
            if (!active) return;
            pending = answer;
            askedAt = SystemClock.elapsedRealtime();
            waiting = this;
            VoiceBus.speak(text);
            main.post(() -> showCard(text));
            final long at = askedAt;
            main.postDelayed(() -> { if (pending != null && askedAt == at) { forget(); say("No answer, Boss, so I stopped."); } }, ANSWER_MS);
        }

        void reply(String words) {
            Consumer<String> a = pending;
            pending = null;
            if (waiting == this) waiting = null;
            closeCard();
            if (a != null && active) a.accept(words == null ? "" : words);
        }

        @Override public void done() { active = false; forget(); closeCard(); }

        /** No question waits any more: the next "Hey Jarvis ..." is a new command, not an answer to this turn. */
        private void forget() { pending = null; if (waiting == this) waiting = null; }
        @Override public boolean active() { return active; }

        private void showCard(String question) {
            closeCard();
            WhatsAppSender s = WhatsAppSender.service();
            if (s == null || !active || pending == null) return;
            float dp = s.getResources().getDisplayMetrics().density;
            LinearLayout box = new LinearLayout(s);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding((int) (16 * dp), (int) (14 * dp), (int) (16 * dp), (int) (12 * dp));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xF2202124);
            bg.setCornerRadius(16 * dp);
            box.setBackground(bg);
            TextView q = new TextView(s);
            q.setText(question);
            q.setTextColor(0xFFFFFFFF);
            q.setTextSize(15);
            box.addView(q);
            LinearLayout row = new LinearLayout(s);
            row.setGravity(Gravity.END);
            row.setPadding(0, (int) (10 * dp), 0, 0);
            row.addView(button(s, "No", 0xFF5F6368, () -> reply("no"), dp));
            row.addView(button(s, "Yes", 0xFF1A73E8, () -> reply("yes"), dp));
            box.addView(row);
            WindowManager.LayoutParams lp = ScreenAgent.overlayParams((int) (320 * dp), WindowManager.LayoutParams.WRAP_CONTENT, 0);
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.y = (int) (96 * dp);
            try { ScreenAgent.wm(s).addView(box, lp); card = box; } catch (Exception ex) { ErrorLog.ignored("AgentTyped.showCard", ex); }
        }

        private static TextView button(WhatsAppSender s, String label, int color, Runnable tap, float dp) {
            TextView b = new TextView(s);
            b.setText(label);
            b.setTextColor(0xFFFFFFFF);
            b.setTextSize(15);
            b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            b.setPadding((int) (18 * dp), (int) (8 * dp), (int) (18 * dp), (int) (8 * dp));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(color);
            bg.setCornerRadius(18 * dp);
            b.setBackground(bg);
            b.setContentDescription(label);
            b.setOnClickListener(v -> tap.run());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = (int) (10 * dp);
            b.setLayoutParams(lp);
            return b;
        }

        private void closeCard() {
            View v = card;
            card = null;
            if (v == null) return;
            main.post(() -> {
                WhatsAppSender s = WhatsAppSender.service();
                if (s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("AgentTyped.closeCard", ex); }
            });
        }
    }
}
