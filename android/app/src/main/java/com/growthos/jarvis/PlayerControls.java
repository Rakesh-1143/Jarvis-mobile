package com.growthos.jarvis;

import android.graphics.Rect;
import android.os.Handler;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.regex.Pattern;

/**
 * A video player hides its buttons a few seconds after a touch, so "full screen" or "turn on captions" found nothing to press.
 * The video is then touched once, high in the middle where players keep no button, and the button is looked for again.
 * YouTube's "Skip ad" comes five seconds into an ad: Jarvis waits for it.
 */
final class PlayerControls {
    private PlayerControls() { }

    private static final String YOUTUBE = "com.google.android.youtube";
    /** How long the buttons need to appear, and an ad's Skip button. */
    private static final long SHOW_MS = 600, AD_MS = 7000;
    private static final Pattern SKIP = Pattern.compile("skip(?:\\s+(?:the\\s+|this\\s+)?ads?)?");
    private static final Pattern BUTTON = Pattern.compile("(?:the\\s+)?(?:(?:enter|exit|go|close)\\s+)?(?:full\\s*screen|(?:closed\\s+)?captions?|subtitles?|cc|settings|(?:video\\s+)?quality|(?:playback\\s+|video\\s+)?speed|more\\s+options|more"
            + "|options|minimi[sz]e|auto\\s*play|cast|chapters?|(?:next\\s+)?episodes?|audio(?:\\s+and\\s+subtitles)?|(?:skip\\s+)?(?:intro|recap)|lock(?:\\s+controls)?|rotate)(?:\\s+(?:button|icon|mode))?");
    private static final Pattern PLAYER = Pattern.compile("(?:.*_)?(?:watch_player|player_view|player|playerview|video_player|video_view|videoview|video_surface|surface_view|texture_view|player_container|player_surface|exo_content_frame)");
    /** Maps and cameras draw on the same kind of surface, and a touch there does something else. */
    private static final Pattern NO_VIDEO = Pattern.compile("(?i).*(?:\\.maps|\\.earth|camera|\\.lens).*");
    /** The request they were shown for: when the button isn't there then either, the video has none. */
    private static int shownFor = -1;

    /** True for the name of a button that a video player hides. Pure (unit-tested). */
    static boolean hides(String button) { return button != null && BUTTON.matcher(AppMatcher.norm(button)).matches(); }

    /** True when this part of the screen is a video, by the names apps give it. Pure (unit-tested). */
    static boolean player(String id, String label, String cls) {
        String i = id == null ? "" : id.replaceAll(".*/", "").toLowerCase(java.util.Locale.ROOT);
        return PLAYER.matcher(i).matches() || label != null && label.equalsIgnoreCase("video player") || cls != null && cls.matches(".*\\.(?:SurfaceView|TextureView|VideoView)");
    }

    /** True when the button may show in a moment; again then runs once, to press it. False when it can't be waited for, or was already for this request (turn). */
    static boolean later(Handler main, String button, int turn, Runnable again) {
        if (turn == shownFor) return false;
        if (SKIP.matcher(button).matches() && YOUTUBE.equals(WhatsAppSender.foregroundApp())) {
            shownFor = turn;
            WaitUntil.then(main, AD_MS, () -> WhatsAppSender.peek(button) != null, again);
            return true;
        }
        if (!show(button, turn)) return false;
        main.postDelayed(again, SHOW_MS);
        return true;
    }

    /** True when an ad's Skip button was waited for and didn't come. */
    static boolean noSkip(String button, int turn) { return turn == shownFor && SKIP.matcher(button).matches(); }

    /** As {@link #later}, for a button that only a video on the whole turned screen hides, such as Share. */
    static boolean turned(Handler main, int turn, Runnable again) {
        AccessibilityNodeInfo root = turn == shownFor ? null : WhatsAppSender.controlRoot();
        Rect screen = new Rect();
        if (root != null) root.getBoundsInScreen(screen);
        if (screen.width() <= screen.height() || !touch(turn)) return false;
        main.postDelayed(again, SHOW_MS);
        return true;
    }

    /** Touches the video so that its buttons show, once for each request (turn). False when no video is on the screen, or a Short, which a touch would pause. */
    private static boolean show(String button, int turn) { return hides(button) && !ScrollMove.onReels() && touch(turn); }

    private static boolean touch(int turn) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        Rect screen = new Rect(), video = new Rect();
        if (root == null || root.getPackageName() == null || NO_VIDEO.matcher(root.getPackageName()).matches()) return false;
        root.getBoundsInScreen(screen);
        find(root, video, 0);
        if (screen.isEmpty() || video.width() < screen.width() * 0.4f || video.height() < screen.height() * 0.12f) return false;
        int[] size = ScreenGestures.screenSize(WhatsAppSender.instance);
        if (!ScreenGestures.tapAt(video.exactCenterX() * 100f / size[0], (video.top + video.height() * 0.28f) * 100f / size[1])) return false;
        shownFor = turn;
        return true;
    }

    /** The largest visible video. */
    private static void find(AccessibilityNodeInfo n, Rect best, int depth) {
        if (n == null || depth > 40 || !n.isVisibleToUser()) return;
        if (player(n.getViewIdResourceName(), n.getContentDescription() == null ? null : n.getContentDescription().toString(), n.getClassName() == null ? null : n.getClassName().toString())) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if ((long) r.width() * r.height() > (long) best.width() * best.height()) best.set(r);
        }
        for (int i = 0; i < n.getChildCount(); i++) find(n.getChild(i), best, depth + 1);
    }
}
