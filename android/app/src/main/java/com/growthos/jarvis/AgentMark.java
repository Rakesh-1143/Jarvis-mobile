package com.growthos.jarvis;

import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * The green outline the screen agent draws, for under a second, around the button it is about to tap (like Skyfall's tap
 * rings). Touches pass through it, and as an accessibility overlay it needs no extra permission.
 */
final class AgentMark {
    private AgentMark() { }

    private static Handler main;
    private static View mark;

    private static Handler main() {
        if (main == null) main = new Handler(Looper.getMainLooper());
        return main;
    }

    /** Outlines node for ms milliseconds. */
    static void show(AccessibilityNodeInfo node, long ms) {
        WhatsAppSender s = WhatsAppSender.service();
        if (s == null || node == null) return;
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        if (r.width() <= 0 || r.height() <= 0) return;
        main().post(() -> {
            remove();
            float dp = s.getResources().getDisplayMetrics().density;
            View box = new View(s);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0x2200C853);
            bg.setStroke((int) (3 * dp), 0xFF00C853);
            bg.setCornerRadius(8 * dp);
            box.setBackground(bg);
            WindowManager.LayoutParams lp = ScreenAgent.overlayParams(r.width(), r.height(), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            lp.x = r.left;
            lp.y = r.top;
            try { ScreenAgent.wm(s).addView(box, lp); mark = box; } catch (Exception ex) { ErrorLog.ignored("AgentMark.show", ex); }
            main().postDelayed(AgentMark::remove, ms);
        });
    }

    private static void remove() {
        View v = mark;
        mark = null;
        WhatsAppSender s = WhatsAppSender.service();
        if (v != null && s != null) try { ScreenAgent.wm(s).removeView(v); } catch (Exception ex) { ErrorLog.ignored("AgentMark.remove", ex); }
    }
}
