package com.growthos.jarvis;

import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Finding and opening a WhatsApp chat by its title inside WhatsApp itself, with Jarvis control (the accessibility
 * helper): for groups and people not saved in contacts. Uses WhatsApp's own search like a person would. Never types
 * into a password box, never presses Send itself ({@link WhatsAppSender} does, only in the chat the owner confirmed),
 * and works only while WhatsApp is the app on screen ({@link WhatsAppSender#controlRoot()} is null in money apps).
 * Callbacks run on the main thread.
 */
final class WhatsAppChats {
    private WhatsAppChats() { }

    static final long OPEN_MS = 2500L, RESULTS_MS = 1500L, CHAT_MS = 1800L, BACK_MS = 600L, PASTE_CHAT_MS = 8000L, PREVIEW_MS = 1800L;

    /**
     * Opens WhatsApp if needed, searches for the spoken name and gives the matching chat titles exactly as they read
     * ({@link ChatNames#matches}); null when WhatsApp could not be searched (not in front, no search box).
     */
    static void find(Context c, String pkg, String spoken, Consumer<List<String>> done) {
        inFront(c, pkg, ok -> {
            if (!ok) { done.accept(null); return; }
            toList(pkg, 0, () -> WhatsAppSender.searchInApp(ChatNames.query(spoken), r -> {
                if (!"searched".equals(r) || !pkg.equals(WhatsAppSender.foregroundApp())) { done.accept(null); return; }
                WhatsAppSender.main.postDelayed(() -> {
                    List<String> m = ChatNames.matches(spoken, titles(pkg));
                    if (!m.isEmpty()) { done.accept(m); return; }
                    // Results can be slow on a busy phone: one more look.
                    WhatsAppSender.main.postDelayed(() -> done.accept(ChatNames.matches(spoken, titles(pkg))), RESULTS_MS);
                }, RESULTS_MS);
            }));
        });
    }

    /** Out of an open chat, back to the list with the search bar (the first Back may only close the keyboard). */
    private static void toList(String pkg, int tries, Runnable then) {
        if (tries >= 3 || openTitle(pkg) == null || !WhatsAppSender.back()) { then.run(); return; }
        WhatsAppSender.main.postDelayed(() -> toList(pkg, tries + 1, then), BACK_MS);
    }

    /** Finds the chat and opens it when exactly one fits; false otherwise. */
    static void openOnly(Context c, String pkg, String spoken, Consumer<Boolean> done) {
        find(c, pkg, spoken, titles -> { if (titles != null && titles.size() == 1) open(pkg, titles.get(0), done); else done.accept(false); });
    }

    /** The chat titles in WhatsApp's list on screen, top first; none inside a chat, where rows are messages. */
    static List<String> listed(String pkg) {
        List<String> out = new ArrayList<>();
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root != null && root.getPackageName() != null && pkg.contentEquals(root.getPackageName())) for (AccessibilityNodeInfo n : rowTitles(root, pkg)) out.add(n.getText().toString().trim());
        return out;
    }

    /** The name at the top of the chat that is open, or null. */
    static String openTitle(String pkg) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return null;
        AccessibilityNodeInfo head = first(root.findAccessibilityNodeInfosByViewId(pkg + ":id/conversation_contact_name"));
        return head == null || head.getText() == null || !head.isVisibleToUser() ? null : head.getText().toString().trim();
    }

    /** Whose WhatsApp chat is open in front (a person or a group), or null. */
    static String openPerson() {
        String app = WhatsAppSender.foregroundApp();
        return Contacts.whatsapp(app) ? openTitle(app) : null;
    }

    /** Taps the row titled exactly {@code title}, in the chat list or the search results, and tells whether that chat came up. */
    static void open(String pkg, String title, Consumer<Boolean> done) {
        AccessibilityNodeInfo row = rowTitled(pkg, title);
        if (row == null || !WhatsAppSender.clickNode(row)) { done.accept(false); return; }
        WhatsAppSender.main.postDelayed(() -> {
            if (inChat(WhatsAppSender.controlRoot(), pkg, title)) { done.accept(true); return; }
            WhatsAppSender.main.postDelayed(() -> done.accept(inChat(WhatsAppSender.controlRoot(), pkg, title)), RESULTS_MS); // a slow phone
        }, CHAT_MS / 2);
    }

    /**
     * After the owner's yes: opens exactly the chat titled {@code title}, checks that its header shows that title, types
     * the confirmed words and arms {@link WhatsAppSender} to press Send, guarded so Send is pressed only while that same
     * chat is open. {@code done} hears true only when Send was pressed; false when anything did not fit (nothing sent).
     */
    static void send(Context c, String pkg, String title, String text, Consumer<Boolean> done) { send(c, pkg, title, text, () -> true, done); }

    /** Like above; {@code wanted} is asked again before the words are typed, so a message cancelled meanwhile is not sent. */
    static void send(Context c, String pkg, String title, String text, BooleanSupplier wanted, Consumer<Boolean> done) {
        enter(c, pkg, title, wanted, () -> typeAndArm(pkg, title, text, wanted, done), done);
    }

    /** Opens the chat titled {@code title}, unless it is open already, and goes on with {@code then}; {@code done} hears false when it can't. */
    private static void enter(Context c, String pkg, String title, BooleanSupplier wanted, Runnable then, Consumer<Boolean> done) {
        inFront(c, pkg, ok -> {
            if (!ok || !wanted.getAsBoolean()) { done.accept(false); return; }
            AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
            if (root != null && inChat(root, pkg, title)) { then.run(); return; }
            WhatsAppSender.searchInApp(ChatNames.query(title), r -> {
                if (!"searched".equals(r)) { done.accept(false); return; }
                WhatsAppSender.main.postDelayed(() -> openRow(pkg, title, then, done, 0), RESULTS_MS);
            });
        });
    }

    private static void openRow(String pkg, String title, Runnable then, Consumer<Boolean> done, int attempt) {
        AccessibilityNodeInfo row = rowTitled(pkg, title);
        if (row == null) {
            if (attempt == 0) WhatsAppSender.main.postDelayed(() -> openRow(pkg, title, then, done, 1), RESULTS_MS);
            else done.accept(false);
            return;
        }
        if (!WhatsAppSender.clickNode(row)) { done.accept(false); return; }
        WhatsAppSender.main.postDelayed(then, CHAT_MS);
    }

    /**
     * After the owner's yes: pastes what was copied last (a link, {@link ShareLink}) into the empty box of the chat of a saved
     * number, or of the one titled {@code title} when that is null, and presses Send. Android lets only the app in front read
     * the clipboard, so WhatsApp pastes it. {@code done} hears true only when it went.
     */
    static void sendCopied(Context c, String pkg, String title, String number, Consumer<Boolean> done) {
        if (number == null) { enter(c, pkg, title, () -> true, () -> paste(pkg, title, done), done); return; }
        AppOpener.open(c, Contacts.whatsappChat(pkg, number, ""));
        WaitUntil.then(WhatsAppSender.main, PASTE_CHAT_MS, () -> entry(pkg, title) != null, () -> paste(pkg, title, done));
    }

    /** The message box of the open chat, when that is the one titled {@code title}; the chat that was open before may still show for a moment. */
    private static AccessibilityNodeInfo entry(String pkg, String title) {
        String open = openTitle(pkg);
        AccessibilityNodeInfo box = open == null || !AppMatcher.norm(open).equals(AppMatcher.norm(title)) ? null : first(WhatsAppSender.controlRoot().findAccessibilityNodeInfosByViewId(pkg + ":id/entry"));
        return box == null || box.isPassword() || !box.isEditable() ? null : box;
    }

    private static void paste(String pkg, String title, Consumer<Boolean> done) {
        AccessibilityNodeInfo box = entry(pkg, title);
        if (box == null || !TypeSend.holds(box).isEmpty()) { done.accept(false); return; } // words left there would go too
        WhatsAppSender.clickNode(box);
        WhatsAppSender.main.postDelayed(() -> {
            box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            box.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            WhatsAppSender.main.postDelayed(() -> { // WhatsApp adds the picture and the title of the page meanwhile
                AccessibilityNodeInfo now = entry(pkg, title);
                String link = now == null ? "" : TypeSend.holds(now);
                if (!link.contains("http")) { done.accept(false); return; }
                TypeSend.ready(now, "http", link);
                done.accept("sent".equals(TypeSend.sendTyped()));
            }, PREVIEW_MS);
        }, BACK_MS);
    }

    private static void typeAndArm(String pkg, String title, String text, BooleanSupplier wanted, Consumer<Boolean> done) {
        if (!wanted.getAsBoolean()) { done.accept(false); return; }
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null || !inChat(root, pkg, title)) { done.accept(false); return; } // some other chat opened: stop
        AccessibilityNodeInfo entry = first(root.findAccessibilityNodeInfosByViewId(pkg + ":id/entry"));
        if (entry == null || entry.isPassword() || !entry.isEditable()) { done.accept(false); return; }
        WhatsAppSender.arm(pkg, text, done, r -> wanted.getAsBoolean() && inChat(r, pkg, title));
        if (!WhatsAppSender.setText(entry, text)) { WhatsAppSender.cancelArm(text); done.accept(false); }
    }

    /** Opens WhatsApp unless it is already the app on screen; then tells whether it is in front. */
    private static void inFront(Context c, String pkg, Consumer<Boolean> then) {
        if (pkg.equals(WhatsAppSender.foregroundApp())) { then.accept(true); return; }
        Intent launch = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) { then.accept(false); return; }
        AppOpener.open(c, launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        WhatsAppSender.main.postDelayed(() -> then.accept(pkg.equals(WhatsAppSender.foregroundApp())), OPEN_MS);
    }

    /** The chat titles on screen, top first: WhatsApp's own row titles, else the first words of each row. */
    static List<String> titles(String pkg) {
        List<String> out = new ArrayList<>();
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return out;
        for (AccessibilityNodeInfo n : rowTitles(root, pkg)) out.add(n.getText().toString().trim());
        if (out.isEmpty()) for (List<String> row : WhatsAppSender.rowTexts()) if (!row.isEmpty()) out.add(row.get(0).trim());
        return out;
    }

    private static List<AccessibilityNodeInfo> rowTitles(AccessibilityNodeInfo root, String pkg) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(pkg + ":id/conversations_row_contact_name");
        if (l != null) for (AccessibilityNodeInfo n : l) if (n != null && n.isVisibleToUser() && n.getText() != null && n.getText().toString().trim().length() > 0) out.add(n);
        return out;
    }

    /** The topmost row whose title is exactly {@code title} (never the search box, which may hold the same words). */
    private static AccessibilityNodeInfo rowTitled(String pkg, String title) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return null;
        for (AccessibilityNodeInfo n : rowTitles(root, pkg)) if (title.equals(n.getText().toString().trim())) return n;
        return exactText(root, title, false, 0);
    }

    /**
     * True when the open WhatsApp chat is the one titled {@code title}: its header (WhatsApp's own title view) reads
     * exactly that. Without that view, the title must stand alone near the top with the message box below.
     */
    static boolean inChat(AccessibilityNodeInfo root, String pkg, String title) {
        if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return false;
        List<AccessibilityNodeInfo> head = root.findAccessibilityNodeInfosByViewId(pkg + ":id/conversation_contact_name");
        if (head != null && !head.isEmpty()) {
            for (AccessibilityNodeInfo h : head) if (h != null && h.getText() != null && title.equals(h.getText().toString().trim())) return true;
            return false; // a header that names another chat
        }
        if (first(root.findAccessibilityNodeInfosByViewId(pkg + ":id/entry")) == null) return false;
        return exactText(root, title, true, 0) != null;
    }

    /** A visible, non-editable node whose words are exactly {@code title}; with {@code top}, only in the top quarter. */
    private static AccessibilityNodeInfo exactText(AccessibilityNodeInfo n, String title, boolean top, int depth) {
        if (n == null || depth > 30) return null;
        CharSequence t = n.getText();
        if (t != null && !n.isEditable() && !n.isPassword() && n.isVisibleToUser() && title.equals(t.toString().trim())) {
            if (!top) return n;
            Rect r = new Rect(); n.getBoundsInScreen(r);
            int h = WhatsAppSender.service() == null ? 0 : WhatsAppSender.service().getResources().getDisplayMetrics().heightPixels;
            if (h > 0 && r.bottom > 0 && r.top < h / 4) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo r = exactText(n.getChild(i), title, top, depth + 1); if (r != null) return r; }
        return null;
    }

    private static AccessibilityNodeInfo first(List<AccessibilityNodeInfo> l) { return l == null || l.isEmpty() ? null : l.get(0); }
}
