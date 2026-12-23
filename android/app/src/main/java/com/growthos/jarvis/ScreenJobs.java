package com.growthos.jarvis;

import android.content.Intent;
import java.util.List;
import java.util.Locale;

/**
 * Jobs that read or use what is on the screen for {@link WakeWordService}: tapping and typing, reading a page on,
 * finding text, scrolling to the edge, clearing all notifications, screen recording.
 * Runs on the service's main thread only.
 */
final class ScreenJobs {
    private final WakeWordService s;

    ScreenJobs(WakeWordService s) { this.s = s; }

    /** Screen commands said in one sentence: type in a named box, press enter, scroll to an edge, zoom, copy, look. */
    void screenJob(VoiceCommand c, java.util.function.Consumer<String> tapIt) {
        final int myTurn = s.turn;
        switch (c.type) {
            case TYPE_IN: {
                if (c.target.startsWith(TypeSend.MARK)) { typeSend(c, myTurn); return; }
                final boolean enter = c.target.endsWith("!");
                final String field = c.target.replace("!", "");
                final String text = s.everydayJobs.mine(c.message);
                if (text == null) { s.everydayJobs.sayNotRemembered(c.message); return; }
                String r = ScreenGestures.typeIn(field, text);
                if (r.equals("tapped")) { // the search icon opened the real box: type now
                    s.main.postDelayed(() -> { if (s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn) typed(ScreenGestures.typeIn(field, text), enter); }, 900);
                    return;
                }
                typed(r, enter);
                return;
            }
            case SCREEN_CMD: {
                String op = c.target;
                if (op.startsWith("enter:")) {
                    boolean ok = ScreenGestures.pressEnterKey() || WhatsAppSender.tap(op.substring(6)) != null;
                    if (ok) s.endInteraction(); else s.say("Boss, I couldn't find " + op.substring(6) + " on the screen.", s::endInteraction);
                    return;
                }
                if (op.startsWith("paste:")) {
                    String r = ScreenGestures.pasteIn(op.substring(6));
                    if (r.equals("ok")) s.endInteraction();
                    else s.say(r.equals("password") ? "Boss, I don't touch password boxes." : r.equals("none") ? "Boss, I don't see that box on the screen." : "Boss, pasting didn't work here. Is something copied?", s::endInteraction);
                    return;
                }
                if (op.equals("read_all")) { readOn(new java.util.HashSet<>(), 0, myTurn); return; }
                if (op.startsWith("save_number") || op.equals("wa_number") || op.equals("open_link")) {
                    List<String> shown = ScreenGestures.shownText();
                    if (op.equals("open_link")) {
                        String link = ScreenControl.linkOn(shown);
                        if (link == null) { s.say("Boss, I don't see a link on the screen.", s::endInteraction); return; }
                        AppOpener.open(s, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        s.endInteraction();
                        return;
                    }
                    String n = ScreenControl.numberOn(shown);
                    if (n == null) { s.say("Boss, I don't see a phone number on the screen.", s::endInteraction); return; }
                    if (op.equals("wa_number")) {
                        String wa = Contacts.whatsappPackage(s);
                        String num = Contacts.normalizePhone(n);
                        if (wa == null || num == null) { s.say(wa == null ? "Boss, WhatsApp is not installed." : "Boss, that number doesn't look right.", s::endInteraction); return; }
                        AppOpener.open(s, Contacts.whatsappChat(wa, num, ""));
                        s.endInteraction();
                        return;
                    }
                    // Save: Android's own "new contact" form, filled in; you tap Save.
                    Intent add = new Intent(android.provider.ContactsContract.Intents.Insert.ACTION).setType(android.provider.ContactsContract.RawContacts.CONTENT_TYPE)
                            .putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, n).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    if (op.startsWith("save_number:")) add.putExtra(android.provider.ContactsContract.Intents.Insert.NAME, op.substring(12));
                    AppOpener.open(s, add);
                    s.say("Here's a new contact with " + n + ". Tap save, Boss.", s::endInteraction);
                    return;
                }
                if (op.equals("which_app") || op.equals("app_info") || op.equals("uninstall")) {
                    String pkg = WhatsAppSender.foregroundApp();
                    String name = null;
                    try { if (pkg != null) name = s.getPackageManager().getApplicationLabel(s.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception ex) { ErrorLog.ignored("ScreenJobs.screenJob", ex); }
                    boolean home = pkg == null || name == null || pkg.equals(s.getPackageName()) || pkg.contains("launcher") || pkg.equals("com.android.systemui");
                    if (op.equals("which_app")) { s.say(home ? "Boss, you're on the home screen." : "This is " + name + ", Boss.", s::endInteraction); return; }
                    if (home) { s.say("Boss, open the app first.", s::endInteraction); return; }
                    android.net.Uri u = android.net.Uri.parse("package:" + pkg);
                    if (op.equals("uninstall")) { // Android shows its own "Uninstall?" box: nothing is removed without your tap
                        AppOpener.open(s, new Intent(Intent.ACTION_DELETE, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        s.say("Android will ask you to confirm uninstalling " + name + ", Boss.", s::endInteraction);
                    } else {
                        AppOpener.open(s, new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        s.say("Here's " + name + "'s app info. Storage has clear cache, Boss.", s::endInteraction);
                    }
                    return;
                }
                if (op.equals("dismiss")) {
                    String r = ScreenGestures.dismissPopup();
                    if (r == null) s.say("Boss, I couldn't close it.", s::endInteraction); else s.endInteraction();
                    return;
                }
                if (op.startsWith("find:") || op.startsWith("findtap:")) {
                    s.updateNotification("Looking for it…", false);
                    findOnScreen(op.substring(op.indexOf(':') + 1), op.startsWith("findtap:"), true, 0, myTurn, tapIt);
                    return;
                }
                if (op.startsWith("long:") || op.startsWith("double:")) {
                    boolean hold = op.startsWith("long:");
                    String what = op.substring(op.indexOf(':') + 1);
                    String hit = hold ? ScreenGestures.longPress(what) : ScreenGestures.doubleTap(what);
                    if (hit != null) s.endInteraction();
                    else s.say(what.isEmpty() ? "Boss, I can't touch this screen." : "Boss, I couldn't find " + what + " on the screen.", s::endInteraction);
                    return;
                }
                switch (op) {
                    case "scroll_top": case "scroll_bottom": scrollToEdge(op.equals("scroll_top") ? "up" : "down", 0, myTurn); return;
                    case "scroll_left": case "scroll_right": { boolean ok = ScreenGestures.scrollNode(null, op.substring(7)); if (ok) s.endInteraction(); else s.say("Boss, I can't scroll that way here.", s::endInteraction); return; }
                    case "refresh": { boolean ok = ScreenGestures.pullToRefresh(); if (ok) s.endInteraction(); else s.say("Boss, I can't refresh this screen.", s::endInteraction); return; }
                    case "zoom_in": case "zoom_out": { boolean ok = ScreenGestures.zoom(op.equals("zoom_in")); if (ok) s.endInteraction(); else s.say("Boss, I can't zoom here.", s::endInteraction); return; }
                    default: s.say(ScreenGestures.hideKeyboard() ? "Keyboard closed, Boss." : "Boss, the keyboard isn't open.", s::endInteraction); return;
                }
            }
            case COPY_TEXT: {
                String hit = ScreenGestures.copyShown(c.target);
                if (hit == null) { s.say("Boss, I couldn't find " + c.target + " on the screen.", s::endInteraction); return; }
                boolean secretish = hit.matches(".*\\d{4,}.*") || hit.contains("@");
                s.say("Copied" + (secretish || hit.length() > 60 ? " the " + c.target : ": " + hit) + ", Boss.", s::endInteraction);
                return;
            }
            default: { // SCREEN_LOOK
                if (!GeminiClient.hasKey(s) || !GeminiClient.online(s)) { // no Gemini: read the text instead
                    String seen = WhatsAppSender.readScreen();
                    s.say(seen == null || seen.isEmpty() ? "Boss, I need internet and your AI key to look at the screen." : seen, s::endInteraction);
                    return;
                }
                s.updateNotification("Looking at your screen…", false);
                s.main.removeCallbacks(s.watchdog);
                s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + 30000);
                VoiceBus.state("Thinking");
                s.ensureMic();
                final String question = c.target;
                final String text = ScreenControl.maskForAi(WhatsAppSender.readScreen());
                java.util.function.Consumer<byte[]> withShot = jpeg -> { if (myTurn == s.turn) NetAnswer.ask(s, "jarvis-look", NetAnswer.AI_LIMIT_MS, () -> {
                    String blind = nothingToSee(jpeg != null && AiRoute.seesImages(s), text);
                    String ans = blind != null ? blind : GeminiClient.look(s, question, jpeg, text);
                    return ans == null ? GeminiClient.problemText() : ans;
                }, said -> s.say(said == null ? GeminiClient.problemText(GeminiClient.Problem.TIMEOUT, AiProvider.currentProvider(s)) : said, () -> s.followUp(s.launcherApps()))); };
                if (ScreenAgent.seeing(s) && AiRoute.seesImages(s)) ScreenGestures.screenshot(withShot); else withShot.accept(null); // a text-only model: no screenshot to wait for
            }
        }
    }

    /**
     * What to say when the AI would get neither a picture nor any text of the screen (a text-only model, or no
     * screenshot, on a screen with no readable text): asked anyway, it could only guess. Null when there is something
     * to look at. Plain Java.
     */
    static String nothingToSee(boolean picture, String screenText) {
        if (picture || screenText != null && !screenText.trim().isEmpty()) return null;
        return "Boss, I can't see this screen: there's no text on it I can read, and no picture of it I can look at.";
    }

    /** "click on the text box and send hi": types into the box on screen, then taps send when the owner's words said send. */
    private void typeSend(VoiceCommand c, int myTurn) {
        final String text = s.everydayJobs.mine(c.message);
        if (text == null) { s.everydayJobs.sayNotRemembered(c.message); return; }
        TypeSend.run(text, c.target.endsWith(":bottom"), c.target.startsWith(TypeSend.MARK + "send"),
                () -> s.mode == WakeWordService.Mode.RESPONDING && myTurn == s.turn, r -> {
                    s.remember("", "type and send: " + r);
                    switch (r) {
                        case "typed": s.endInteraction(); return;
                        case "ready": confirmTypedSend(); return;
                        case "none": s.say("I can't find a text box here, Boss.", s::endInteraction); return;
                        case "password": s.say("Boss, I don't type into password or code boxes.", s::endInteraction); return;
                        case "secret": s.say("Boss, I don't type codes, PINs or card numbers.", s::endInteraction); return;
                        case "blocked": s.say("Boss, I don't touch this app.", s::endInteraction); return;
                        default: s.say("Boss, this box didn't take my typing.", s::endInteraction);
                    }
                });
    }

    /** "Send \"hi\", Boss?": only a spoken yes taps send, once; anything else leaves the words typed and unsent. */
    private void confirmTypedSend() {
        s.say(TypeSend.question(), () -> s.listen(r -> {
            if (!InApp.anyYes(r)) { TypeSend.dropTyped(); s.remember("", "typed, not sent (no yes)"); s.say("Okay Boss, not sent. It's typed if you want to change it.", s::endInteraction); return; }
            String done = TypeSend.sendTyped();
            s.remember("", "type and send after yes: " + done);
            s.say(done.equals("sent") ? "Sent, Boss." : done.equals("nosend") ? "I typed it, Boss, but I can't find the send button." : "Boss, the message isn't there any more, so I didn't send it.", s::endInteraction);
        }));
    }

    void typed(String r, boolean enter) {
        switch (r) {
            case "ok": if (enter) s.main.postDelayed(ScreenGestures::pressEnterKey, 300); s.endInteraction(); return;
            case "password": s.say("Boss, I don't type into password boxes.", s::endInteraction); return;
            case "none": case "tapped": s.say("Boss, I don't see that box on the screen.", s::endInteraction); return;
            default: s.say("Boss, I couldn't type there.", s::endInteraction);
        }
    }

    VoiceCommand aboutScreen(VoiceCommand c) {
        c = ScreenGestures.useCopied(c, c.type == VoiceCommand.Type.CALL || c.type == VoiceCommand.Type.SEARCH ? ScreenGestures.freshCopy() : null);
        if (c.type != VoiceCommand.Type.REMINDER && c.type != VoiceCommand.Type.REMINDER_PLAN && c.type != VoiceCommand.Type.NOTE && c.type != VoiceCommand.Type.LIST_ADD) return c;
        if (!ScreenControl.meansScreen(c.message, c.type == VoiceCommand.Type.NOTE) || !WhatsAppSender.running() || s.phoneLocked()) return c;
        String pkg = WhatsAppSender.foregroundApp();
        if (pkg == null || pkg.equals(s.getPackageName()) || pkg.contains("launcher")) return c;
        String app;
        try { app = s.getPackageManager().getApplicationLabel(s.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { return c; }
        String filled = ScreenControl.aboutThis(c.type.name(), c.message, app, ScreenGestures.shownText());
        return filled == null ? c : VoiceCommand.withMessage(c, filled);
    }

    /** "record my screen": quick settings, then its Screen record tile (Android then asks you to start). */
    void screenRecord(String heard, int myTurn) {
        if (!WhatsAppSender.running()) { s.say(WakeWordService.CONTROL_OFF, s::endInteraction); return; }
        WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS);
        s.main.postDelayed(() -> {
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
            String hit = WhatsAppSender.tap("screen record");
            if (hit == null) hit = WhatsAppSender.tap("screen recorder");
            if (hit == null) { ScreenGestures.scrollNode(null, "right"); }
            final String first = hit;
            s.main.postDelayed(() -> {
                if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
                String h = first != null ? first : WhatsAppSender.tap("screen record");
                s.remember(heard, h == null ? "screen record tile not found" : "tapped " + h);
                s.say(h == null ? "Boss, I opened quick settings. Tap Screen record." : "Tap start when Android asks, Boss.", s::endInteraction);
            }, first != null ? 100 : 700);
        }, 900);
    }

    /** Reads what's on screen, scrolls, and reads the new lines, until the end (or 25 pages). "Hey Jarvis" stops it. */
    void readOn(java.util.Set<String> done, int page, int myTurn) {
        if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
        s.main.removeCallbacks(s.watchdog); // reading a long page takes a while
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS + 60000);
        String part = ScreenControl.unread(ScreenGestures.shownText(), done);
        if (part.isEmpty()) {
            boolean moved = page < 25 && WhatsAppSender.scrollMain(true);
            if (!moved) { s.say(page == 0 ? "Boss, I see nothing to read here." : "That's the end, Boss.", s::endInteraction); return; }
            s.main.postDelayed(() -> readOn(done, page + 1, myTurn), 600);
            return;
        }
        s.say(part, () -> {
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
            boolean moved = page < 25 && WhatsAppSender.scrollMain(true);
            if (!moved) { readOn(done, 25, myTurn); return; } // read what's left on this screen, then stop
            s.main.postDelayed(() -> readOn(done, page + 1, myTurn), 600);
        });
    }

    /** Scrolls down (then back up) until the words are on screen, like a thumb looking through a list. */
    void findOnScreen(String what, boolean tap, boolean down, int n, int myTurn, java.util.function.Consumer<String> tapIt) {
        if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
        s.main.removeCallbacks(s.watchdog); // still working: a long list can take ~20 s
        s.main.postDelayed(s.watchdog, WakeWordService.RESPONSE_WATCHDOG_MS);
        String seen = WhatsAppSender.peek(what);
        if (seen != null) {
            if (tap) tapIt.accept(what); // the usual tap, which asks first for Send, Delete, Pay...
            else s.say("Here it is, Boss: " + (seen.isEmpty() || seen.length() > 50 ? what : seen) + ".", s::endInteraction);
            return;
        }
        boolean moved = n < 25 && WhatsAppSender.scrollMain(down);
        if (!moved && down) { s.main.postDelayed(() -> findOnScreen(what, tap, false, 0, myTurn, tapIt), 300); return; } // not below: look above
        if (!moved) { s.say("Boss, I couldn't find " + what + " on this screen.", s::endInteraction); return; }
        s.main.postDelayed(() -> findOnScreen(what, tap, down, n + 1, myTurn, tapIt), 450);
    }

    /** Scrolls until the list stops moving (or 15 times). */
    void scrollToEdge(String dir, int n, int myTurn) {
        if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
        boolean moved = dir.equals("up") || dir.equals("down") ? WhatsAppSender.scrollMain(dir.equals("down")) : ScreenGestures.scrollNode(null, dir);
        if (!moved || n >= 14) { s.endInteraction(); return; }
        s.main.postDelayed(() -> scrollToEdge(dir, n + 1, myTurn), 350);
    }

    /**
     * "Close all apps": tap "Clear all" on the recent apps screen. It is often at the far end of the row
     * (Moto, Pixel), so the row is moved one app at a time toward it; if that end has no button, the other way.
     */
    void clearAllStep(int attempt, int myTurn) { clearAllStep(attempt, myTurn, true); }

    private void clearAllStep(int attempt, int myTurn, boolean forward) {
        s.main.postDelayed(() -> {
            if (s.mode != WakeWordService.Mode.RESPONDING || myTurn != s.turn) return;
            if (WhatsAppSender.tapClearAll()) { s.say("Closed all apps, Boss.", s::endInteraction); return; }
            if (attempt < 30) {
                boolean moved = WhatsAppSender.scrollRecents(forward);
                // The row didn't move: we are at this end and there is no button here, so try the other end.
                clearAllStep(attempt + 1, myTurn, moved ? forward : !forward);
                return;
            }
            s.say("Boss, I opened recent apps but couldn't find Clear all. Please tap it.", s::endInteraction);
        }, attempt == 0 ? 1200 : 350);
    }
}
