package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * "Open the family group chat", "open Sandeep's chat" for a group or a person who isn't in the contacts: WhatsApp's own search
 * finds it, like a person would ({@link WhatsAppChats}). Jarvis used to scroll through the whole chat list for the name, up to
 * 50 pages. When several chats fit it asks which one; when none does it says so.
 */
final class ChatOpen {
    private final WakeWordService s;
    private final String heard, pkg, who, hint;
    private final int turn;

    ChatOpen(WakeWordService s, String heard, String pkg, String who, String hint) {
        this.s = s; this.heard = heard; this.pkg = pkg; this.who = who; this.hint = hint;
        turn = s.turn;
    }

    void start() {
        if (same(Collections.singletonList(WhatsAppChats.openTitle(pkg))) != null) { s.remember(heard, "that chat is open already"); done(); return; }
        String here = same(WhatsAppChats.listed(pkg));
        if (here != null) { tap(here); return; } // in sight: no need to search
        s.remember(heard, "looking for " + who + " with WhatsApp's search");
        s.main.removeCallbacks(s.watchdog); // opening WhatsApp and searching takes longer than a normal answer
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        s.updateNotification("Looking for " + who + " in WhatsApp…", false);
        WhatsAppChats.find(s, pkg, who, titles -> { if (!gone()) found(titles); });
    }

    private void found(List<String> titles) {
        if (titles == null) { // no search box there: a short look down the list instead
            if (!pkg.equals(WhatsAppSender.foregroundApp())) { s.remember(heard, "WhatsApp didn't open"); s.say("Boss, WhatsApp didn't open. Please try again.", s::endInteraction); return; }
            SelfScroll.find(s, heard, who, true, this::tapSeen);
            return;
        }
        if (titles.isEmpty()) { s.remember(heard, "no WhatsApp chat matches " + who); s.say("Boss, I don't see a chat named " + who + " in WhatsApp.", s::endInteraction); return; }
        if (titles.size() == 1) { tap(titles.get(0)); return; }
        s.remember(heard, titles.size() + " WhatsApp chats match " + who);
        if (titles.size() > ChatNames.MAX_CHOICES) { s.say(ChatNames.whichChat(who, titles), s::endInteraction); return; }
        s.say(ChatNames.whichChat(who, titles), () -> s.listen(r -> {
            int pick = -1;
            for (String g : r) { pick = ChatNames.pickChat(g, titles); if (pick >= 0) break; }
            if (pick < 0) { s.remember(heard, "no chat picked"); s.say("Okay Boss.", s::endInteraction); } else tap(titles.get(pick));
        }));
    }

    private void tap(String title) {
        WhatsAppChats.open(pkg, title, ok -> {
            if (gone()) return;
            s.remember(heard, ok ? "opened chat " + title : "chat didn't open: " + title);
            if (ok) done(); else s.say("Boss, " + title + " didn't open. Please tap it.", s::endInteraction);
        });
    }

    private void tapSeen(String name) {
        String hit = WhatsAppSender.tap(name);
        s.remember(heard, hit == null ? "could not open chat " + who : "opened chat " + hit);
        if (hit != null) done(); else s.say("Boss, I couldn't open " + who + "'s chat.", s::endInteraction);
    }

    private void done() { if (hint.isEmpty()) s.endInteraction(); else s.say(hint, s::endInteraction); }

    private boolean gone() { return s.mode != WakeWordService.Mode.RESPONDING || turn != s.turn; }

    /** The one title that is exactly the name; "Family Trip" isn't "family" while a "Family" may be further down. */
    private String same(List<String> titles) {
        String key = ChatNames.key(who);
        List<String> fit = new ArrayList<>();
        for (String t : titles) if (t != null && !key.isEmpty() && ChatNames.key(t).equals(key) && !fit.contains(t)) fit.add(t);
        return fit.size() == 1 ? fit.get(0) : null;
    }
}
