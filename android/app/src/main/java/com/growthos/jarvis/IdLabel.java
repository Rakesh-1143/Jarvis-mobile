package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Direct screen reading for icons: a button with no words often still has a developer name ("com.app:id/btn_search",
 * "menuOverflow"), which Android shares with Jarvis control. Turned into words ("search", "menu overflow"), the
 * agent can pick the icon from the screen's text alone, so fewer steps need a screenshot (faster). Made-up or
 * shortened names ("a1b", "iv") give nothing.
 */
final class IdLabel {
    private static final Set<String> FILLER = new HashSet<>(Arrays.asList(
            "btn", "button", "iv", "img", "image", "imageview", "view", "layout", "container", "wrapper", "holder", "root", "id",
            "ib", "imagebutton", "fab", "tv", "txt", "text", "textview", "ic", "item", "widget", "frame", "content", "main", "custom",
            "et", "edt", "edittext", "input", "field"));

    private IdLabel() { }

    /** Words for a view id, or "" when it says nothing useful. */
    static String from(String viewId) {
        if (viewId == null || viewId.isEmpty()) return "";
        String name = viewId.contains("/") ? viewId.substring(viewId.lastIndexOf('/') + 1) : viewId;
        name = name.replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ').replace('-', ' ').toLowerCase(Locale.ROOT);
        List<String> words = new ArrayList<>();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty() || FILLER.contains(w) || w.matches("\\d+") || !w.matches("[a-z]{2,}\\d*") || !w.matches(".*[aeiouy].*")) continue;
            words.add(w.replaceAll("\\d+$", ""));
        }
        String out = String.join(" ", words).trim();
        return out.length() < 3 || out.length() > 40 ? "" : out;
    }
}
