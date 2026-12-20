package com.growthos.jarvis;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import java.util.List;

/**
 * Set-of-mark sight, like Skyfall: the screen agent's screenshot gets each element's number drawn in a small box at
 * its top-left corner, the same numbers as the element list. The model then picks an icon or unlabeled button by its
 * number instead of guessing its place. Drawn only on the copy that is sent; never saved.
 */
final class ScreenMarks {
    static final int MAX_MARKS = 80; // the agent lists at most 80 elements
    private static final int TEXT_PX = 12, PAD = 2;

    private ScreenMarks() { }

    /** Where a badge goes on a picture scaled by scale: the element's top-left corner, kept inside the picture. */
    static int[] place(int left, int top, float scale, int picW, int picH, int badgeW, int badgeH) {
        int x = Math.round(left * scale), y = Math.round(top * scale);
        x = Math.max(0, Math.min(x, picW - badgeW));
        y = Math.max(0, Math.min(y, picH - badgeH));
        return new int[] {x, y};
    }

    /** True when an element is big enough on the small picture to carry a number. */
    static boolean worthMarking(int width, int height, float scale) { return width * scale >= 6 && height * scale >= 6; }

    /** Draws numbers 1..n for marks (screen coordinates) on pic, which is the screen scaled by scale. */
    static Bitmap draw(Bitmap pic, List<Rect> marks, float scale) {
        if (pic == null || marks == null || marks.isEmpty()) return pic;
        Bitmap out = pic.isMutable() ? pic : pic.copy(Bitmap.Config.ARGB_8888, true);
        if (out == null) return pic;
        Canvas c = new Canvas(out);
        Paint box = new Paint(), num = new Paint(Paint.ANTI_ALIAS_FLAG);
        box.setColor(0xE6000000);
        num.setColor(0xFFFFEB3B);
        num.setTextSize(TEXT_PX);
        num.setFakeBoldText(true);
        int bh = TEXT_PX + 2 * PAD;
        for (int i = 0; i < marks.size() && i < MAX_MARKS; i++) {
            Rect r = marks.get(i);
            if (r == null || !worthMarking(r.width(), r.height(), scale)) continue;
            String n = String.valueOf(i + 1);
            int bw = Math.round(num.measureText(n)) + 2 * PAD;
            int[] p = place(r.left, r.top, scale, out.getWidth(), out.getHeight(), bw, bh);
            c.drawRect(p[0], p[1], p[0] + bw, p[1] + bh, box);
            c.drawText(n, p[0] + PAD, p[1] + PAD + TEXT_PX - 2, num);
        }
        return out;
    }
}
