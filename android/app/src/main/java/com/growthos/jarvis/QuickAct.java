package com.growthos.jarvis;

import android.content.Intent;

/**
 * Speed: a plain, harmless job that needs no answer (open an app, a website or a settings page, start a search,
 * set an alarm or a timer, start directions) is done at once, while Jarvis says what it is doing, instead of after
 * the sentence has ended (about a second on a real phone). The turn still ends when the words end, so the next step
 * of a plan, and anything that follows the job (after), waits for the words exactly as before.
 *
 * Never used for sending, posting, calling, paying, deleting, or anything that asks first: those keep saying first
 * and acting only after the owner's yes (AgentRules.sensitive, confirm()). QuickActTest checks the call sites.
 */
final class QuickAct {
    private QuickAct() { }

    /** Opens target now and says words beside it; the turn ends when the words end. */
    static void open(WakeWordService s, String words, Intent target) { act(s, words, () -> AppOpener.open(s, target), s::endInteraction); }

    /** Opens target now and says words beside it; after runs once the words end. */
    static void open(WakeWordService s, String words, Intent target, Runnable after) { act(s, words, () -> AppOpener.open(s, target), after); }

    /** Does job now, then says words; after runs once the words end. A job that fails still lets the turn end. */
    static void act(WakeWordService s, String words, Runnable job, Runnable after) {
        try { job.run(); } catch (RuntimeException e) { ErrorLog.ignored("QuickAct.act", e); }
        s.say(words, after);
    }
}
