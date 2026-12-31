package com.growthos.jarvis;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Share this video with Ravi", "send this reel to the family group": on YouTube, Instagram, Facebook, in a browser, a shop...
 * the link goes, as when one shares by hand; a picture of the screen was sent before. The app's own Share button and "Copy
 * link" are pressed, then {@link ChatSend} asks and pastes the link into the chat. "Share this video" only opens the Share
 * sheet, "copy the link" only copies. The words and button names are plain Java (ShareLinkTest).
 */
final class ShareLink {
    private static final String YOUTUBE = "com.google.android.youtube", INSTAGRAM = "com.instagram.android";
    /** The apps whose Share button gives a link, and what one shares there. */
    private static final Map<String, String> THINGS = new HashMap<>();
    static {
        for (String p : new String[]{YOUTUBE, "com.netflix.mediaclient", "in.startv.hotstar", "com.vimeo.android.videoapp"}) THINGS.put(p, "video");
        for (String p : new String[]{INSTAGRAM, "com.instagram.barcelona", "com.facebook.katana", "com.facebook.lite", "com.twitter.android", "com.reddit.frontpage", "com.linkedin.android", "com.pinterest"}) THINGS.put(p, "post");
        for (String p : new String[]{"com.google.android.apps.youtube.music", "com.spotify.music", "com.jio.media.jiobeats", "com.gaana", "com.bsbportal.music", "com.amazon.mp3"}) THINGS.put(p, "song");
        for (String p : new String[]{"com.flipkart.android", "in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping", "com.myntra.android", "com.meesho.supply", "com.ajio.app"}) THINGS.put(p, "product");
        THINGS.put("com.google.android.apps.maps", "place");
        THINGS.put("com.android.vending", "app");
    }
    private static final String KIND = "(?:video|reel|short|clip|song|track|playlist|album|episode|podcast|movie|post|tweet|thread|story|article|news|page|website|site|product|item|place|app)";
    private static final Pattern PICTURE = Pattern.compile(".*\\b(?:screen|screen ?shots?|photos?|pictures?|pics?|images?|selfie|messages?|chat)\\b.*"), SAID = Pattern.compile(".*?\\b(" + KIND + ")s?\\b.*");
    /** The Share button's names: "Share", "Share this video", "Share this product with friends", "Share button", "Share, 1,204 shares". */
    private static final Pattern SHARE = Pattern.compile("share(?:\\s*(?:…|\\.\\.\\.)|\\s+button|(?:\\s+(?:this|the))?\\s+" + KIND + "(?:\\s+with\\s+(?:friends|others))?)?(?:[.,:].{0,60})?");
    private static final Pattern SEND = Pattern.compile("(?:send|share)(?:\\s+(?:post|reel|clip|this))?"); // Instagram's paper plane
    private static final Pattern COPY = Pattern.compile("copy\\s+(?:the\\s+)?(?:link(?:\\s+to\\s+(?:clipboard|" + KIND + "))?|url|web address)"), MENU = Pattern.compile("more options|(?:open\\s+)?menu|customi[sz]e and control.*|more");
    private static final long SHEET_MS = 3000, COPIED_MS = 700;

    private final WakeWordService s;
    private final String heard, app;
    private final int turn;

    private ShareLink(WakeWordService s, String heard) { this.s = s; this.heard = heard; app = WhatsAppSender.foregroundApp(); turn = s.turn; }

    /** "video", "post", "page"...: what goes as a link from {@code app}. Null when the words mean a picture of the screen, or the app has no links. Pure. */
    static String thing(String heard, String app) {
        String usual = app == null ? null : WebSafe.browser(app) ? "page" : THINGS.get(app), h = heard == null ? "" : heard.toLowerCase(Locale.ROOT);
        if (usual == null || PICTURE.matcher(h).matches()) return null;
        Matcher m = SAID.matcher(h);
        return m.matches() ? m.group(1) : usual;
    }

    /** True for a button that opens {@code app}'s Share sheet. Pure. */
    static boolean shares(String label, String app) {
        String l = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        return SHARE.matcher(l).matches() || app != null && app.startsWith("com.instagram.") && SEND.matcher(l).matches();
    }

    /** True for "Copy link" in a Share sheet. Pure. */
    static boolean copies(String label) { return label != null && COPY.matcher(label.trim().toLowerCase(Locale.ROOT)).matches(); }

    /** "Share this with Ravi": copies the link, then asks and sends it. False when a picture of the screen is meant, or there is no Share button here. */
    static boolean send(WakeWordService s, String heard, String who) {
        String what = thing(heard, WhatsAppSender.foregroundApp()), pkg = Contacts.whatsappPackage(s);
        if (what == null || who.isEmpty() || pkg == null) return false;
        ShareLink l = new ShareLink(s, heard);
        return l.copy(true, () -> {
            List<String> names = s.people.several(who);
            new ChatSend(s, "the link of this " + what).start(heard, pkg, names == null ? Collections.singletonList(who) : names, "link");
        });
    }

    /** "Copy the link", "copy this video's link", in such an app. */
    static boolean copyOnly(WakeWordService s, String heard) {
        if (thing(heard, WhatsAppSender.foregroundApp()) == null) return false;
        ShareLink l = new ShareLink(s, heard);
        return l.copy(true, () -> { s.remember(heard, "copied the link"); s.say("Link copied, Boss.", s::endInteraction); });
    }

    /** "Share this video", "tap share": the Share button of such an app only opens a sheet to pick from, so no yes is needed. */
    static boolean open(WakeWordService s, String heard, String button) {
        return button.equalsIgnoreCase("share") && thing(heard, WhatsAppSender.foregroundApp()) != null && new ShareLink(s, heard).sheet("");
    }

    /** "Share this on WhatsApp": the Share sheet, and that app in it. */
    static void to(WakeWordService s, String heard, String where) {
        ShareLink l = new ShareLink(s, heard);
        if (!l.sheet(where)) l.none();
    }

    /** Opens the Share sheet and presses {@code where} in it, "" for nothing. False when there is no Share button. */
    private boolean sheet(String where) {
        if (!WhatsAppSender.clickNode(share())) return PlayerControls.turned(s.main, turn, () -> { if (!gone() && !sheet(where)) none(); });
        s.remember(heard, "opened the Share sheet");
        if (!where.isEmpty()) {
            Predicate<String> name = l -> l.equals(where) || l.startsWith(where + " ") && l.length() < where.length() + 12;
            WaitUntil.then(s.main, SHEET_MS, () -> gone() || find(name) != null, () -> {
                if (!gone()) s.say(WhatsAppSender.clickNode(find(name)) ? "Pick who gets it, Boss." : "Pick where to send it, Boss. I don't see " + (where.equals("whatsapp") ? "WhatsApp" : Character.toUpperCase(where.charAt(0)) + where.substring(1)) + " here.", s::endInteraction);
            });
        } else if (heard.toLowerCase(Locale.ROOT).matches(".*\\b(?:tap|press|click|hit|touch)\\b.*")) s.endInteraction(); else s.say("Pick where to send it, Boss.", s::endInteraction);
        return true;
    }

    /** Presses Share, unless its sheet is open already, and "Copy link". False when there is no Share button. */
    private boolean copy(boolean menu, Runnable then) {
        if (find(ShareLink::copies) != null) { pressCopy(then); return true; }
        if (WhatsAppSender.clickNode(share())) { WaitUntil.then(s.main, SHEET_MS, () -> gone() || copyButton() != null, () -> pressCopy(then)); return true; }
        if (menu && WebSafe.browser(app) && WhatsAppSender.clickNode(find(l -> MENU.matcher(l).matches()))) { // a browser keeps Share in its menu
            WaitUntil.then(s.main, SHEET_MS, () -> gone() || share() != null, () -> { if (!gone() && !copy(false, then)) { WhatsAppSender.back(); none(); } });
            return true;
        }
        return PlayerControls.turned(s.main, turn, () -> { if (!gone() && !copy(false, then)) none(); });
    }

    private void pressCopy(Runnable then) {
        if (gone()) return;
        if (!WhatsAppSender.clickNode(copyButton())) { s.remember(heard, "no Copy link in the Share sheet"); s.say("Boss, I see no copy link here. Pick where to send it.", s::endInteraction); return; }
        s.main.postDelayed(() -> {
            if (gone()) return;
            if (find(ShareLink::copies) != null) WhatsAppSender.back(); // some sheets stay open
            then.run();
        }, COPIED_MS);
    }

    private void none() { s.remember(heard, "no Share button on the screen"); s.say("Boss, I can't find the share button here.", s::endInteraction); }

    private boolean gone() { return s.mode != WakeWordService.Mode.RESPONDING || turn != s.turn; }

    private AccessibilityNodeInfo share() { return find(l -> shares(l, app)); }

    /** "Copy link"; Android's own sheet says only "Copy". */
    private AccessibilityNodeInfo copyButton() { AccessibilityNodeInfo n = find(ShareLink::copies); return n != null ? n : find("copy"::equals); }

    /** The button with such a name: the first one below the top third (a list of posts has one for each), else the last above. */
    private static AccessibilityNodeInfo find(Predicate<String> name) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null) return null;
        AccessibilityNodeInfo[] best = {null, null};
        look(root, name, best, WhatsAppSender.service().getResources().getDisplayMetrics().heightPixels * 0.3f, 0);
        return best[0] != null ? best[0] : best[1];
    }

    private static void look(AccessibilityNodeInfo n, Predicate<String> name, AccessibilityNodeInfo[] best, float from, int depth) {
        if (n == null || depth > 40 || best[0] != null || !n.isVisibleToUser()) return;
        if (!n.isEditable() && (named(n.getText(), name) || named(n.getContentDescription(), name))) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            best[r.centerY() >= from ? 0 : 1] = n;
        }
        for (int i = 0; i < n.getChildCount(); i++) look(n.getChild(i), name, best, from, depth + 1);
    }

    private static boolean named(CharSequence label, Predicate<String> name) {
        return label != null && label.length() > 0 && label.length() <= 80 && name.test(label.toString().trim().toLowerCase(Locale.ROOT));
    }
}
