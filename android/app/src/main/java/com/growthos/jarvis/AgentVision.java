package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Speed-up: a screenshot makes each AI step slower (a bigger upload and more for the AI to read), so it goes only
 * when it helps: buttons without words on screen, a screen with almost no text, a step that missed, or a job about
 * how things look, or a view whose content the accessibility tree can't show (an empty web area, a Flutter or game
 * surface). Screens fully described by their text go without one. The owner's sight switch still turns
 * screenshots off altogether, and money and password apps never get one.
 */
final class AgentVision {
    private static final Pattern LOOKS = Pattern.compile(".*\\b(photo|picture|pic|image|video thumbnail|thumbnail|icon|logo|colou?r|red|blue|green|yellow|black|white|looks? like|wallpaper|sticker|emoji|gif|map|chart|graph)s?\\b.*");

    private AgentVision() { }

    static boolean needsShot(int unlabeledButtons, int elements, boolean lastStepOk, int sameScreen, String goal) {
        return needsShot(unlabeledButtons, elements, 0, lastStepOk, sameScreen, goal);
    }

    /** opaqueViews: views whose content only a picture shows (AgentScreen.Snapshot.opaque). */
    static boolean needsShot(int unlabeledButtons, int elements, int opaqueViews, boolean lastStepOk, int sameScreen, String goal) {
        if (unlabeledButtons > 0 || opaqueViews > 0 || elements < 4 || !lastStepOk || sameScreen > 0) return true;
        return goal != null && LOOKS.matcher(goal.toLowerCase(Locale.ROOT)).matches();
    }
}
