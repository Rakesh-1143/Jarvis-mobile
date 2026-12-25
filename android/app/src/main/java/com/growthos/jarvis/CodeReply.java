package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the AI's reply to a coding request: a line to say, a file name and the whole file between code fences (the form
 * {@link CodeWriter#RULES} asks for). Also reads a reply that is still arriving, tells when one was cut off, and joins
 * the rest onto it. Plain Java, unit-tested.
 */
final class CodeReply {
    static final String END = "===END===";
    private static final Pattern SAY = Pattern.compile("(?i)^[*\\s]*say[*\\s]*:[*\\s]*(.*)$");
    private static final Pattern FILE = Pattern.compile("(?i)^[*\\s]*file[*\\s]*:[*\\s]*(.*)$");
    private static final Pattern OPEN = Pattern.compile("^\\s{0,3}(?:```+|~~~+)\\s*([A-Za-z0-9+#._-]*).*$");
    private static final Pattern CLOSE = Pattern.compile("^(?:```+|~~~+)\\s*$");

    /** The words to speak ("" when none). */
    final String say;
    final String file, lang;
    /** The file's text, or null when the reply has no code (an answer or a question). */
    final String code;
    /** False when the reply stops in the middle of the file. */
    final boolean complete;

    private CodeReply(String say, String file, String lang, String code, boolean complete) {
        this.say = say; this.file = file; this.lang = lang; this.code = code; this.complete = complete;
    }

    static CodeReply read(String reply) {
        String text = reply == null ? "" : reply.replace("\r", "");
        int endAt = text.lastIndexOf("\n" + END);
        boolean ended = endAt >= 0 || text.startsWith(END);
        if (endAt >= 0) text = text.substring(0, endAt);
        else if (ended) text = "";
        String[] lines = text.split("\n", -1);
        StringBuilder say = new StringBuilder();
        String file = "", lang = "";
        int open = -1;
        boolean named = false;
        for (int i = 0; i < lines.length && open < 0; i++) {
            Matcher f = FILE.matcher(lines[i]), o = OPEN.matcher(lines[i]), s = SAY.matcher(lines[i]);
            if (o.matches()) { open = i; lang = o.group(1).toLowerCase(Locale.ROOT); }
            else if (f.matches()) { file = f.group(1).replaceAll("[`*]", "").trim(); named = true; }
            else if (!named) say.append(s.matches() ? s.group(1) : lines[i]).append(' ');
        }
        String words = say.toString().replaceAll("[`*]", "").replaceAll("\\s+", " ").trim();
        if (open < 0) return new CodeReply(words, file, "", null, ended || !named);
        int close = closing(lines, open, lang, file);
        int last = close >= 0 ? close : lines.length;
        StringBuilder code = new StringBuilder();
        for (int i = open + 1; i < last; i++) code.append(lines[i]).append(i + 1 < last ? "\n" : "");
        return new CodeReply(words, fileName(file, lang), lang, code.toString(), close >= 0 || ended);
    }

    /** The line that closes the file. A Markdown file has fences of its own, so there it is the last one. */
    private static int closing(String[] lines, int open, String lang, String file) {
        boolean markdown = lang.equals("markdown") || lang.equals("md") || file.toLowerCase(Locale.ROOT).endsWith(".md");
        int found = -1;
        for (int i = open + 1; i < lines.length; i++) if (CLOSE.matcher(lines[i]).matches()) { found = i; if (!markdown) break; }
        return found;
    }

    /**
     * A cut-off reply, ready to be continued: a last line that is only half there goes, so the AI starts again with a
     * whole line and nothing is doubled or lost. One very long line (a minified file) is kept as it is.
     */
    static String wholeLines(String cut) {
        int nl = cut.lastIndexOf('\n');
        return nl < 0 || cut.length() - nl > 2000 ? cut : cut.substring(0, nl + 1);
    }

    /** Joins a continuation onto a cut-off reply: without a repeated opening or repeated last lines. */
    static String join(String before, String more) {
        String m = more.replace("\r", "");
        CodeReply again = read(m);
        if (SAY.matcher(m.trim().split("\n", 2)[0]).matches() && again.code != null) {
            // It began again from the top: use that if it got further.
            return again.complete || m.length() > before.length() ? m : before;
        }
        String[] lines = m.split("\n", -1);
        int from = 0;
        while (from < lines.length && lines[from].trim().isEmpty()) from++;
        if (from < lines.length && OPEN.matcher(lines[from]).matches()) {
            boolean label = !CLOSE.matcher(lines[from]).matches(), closesLater = false;
            for (int i = from + 1; i < lines.length; i++) closesLater |= CLOSE.matcher(lines[i]).matches();
            from = label || closesLater ? from + 1 : 0; // a lone fence here closes the file
        } else from = 0;
        String[] had = before.split("\n", -1);
        int hadCount = before.endsWith("\n") ? had.length - 1 : had.length;
        for (int k = Math.min(30, Math.min(hadCount, lines.length - from)); k > 0; k--) {
            int size = 0;
            boolean same = true;
            for (int i = 0; i < k && same; i++) {
                same = had[hadCount - k + i].equals(lines[from + i]);
                size += lines[from + i].trim().length();
            }
            if (same && size >= 8) { from += k; break; } // a lone "}" may well be the next line, not a repeat
        }
        StringBuilder b = new StringBuilder(before);
        for (int i = from; i < lines.length; i++) b.append(lines[i]).append(i + 1 < lines.length ? "\n" : "");
        return b.toString();
    }

    private static final String[][] ENDINGS = {{"python", "py"}, {"py", "py"}, {"javascript", "js"}, {"js", "js"}, {"typescript", "ts"}, {"html", "html"},
            {"css", "css"}, {"java", "java"}, {"kotlin", "kt"}, {"c", "c"}, {"cpp", "cpp"}, {"c++", "cpp"}, {"csharp", "cs"}, {"c#", "cs"}, {"go", "go"}, {"rust", "rs"},
            {"php", "php"}, {"ruby", "rb"}, {"swift", "swift"}, {"dart", "dart"}, {"sql", "sql"}, {"bash", "sh"}, {"sh", "sh"}, {"shell", "sh"}, {"json", "json"},
            {"xml", "xml"}, {"yaml", "yml"}, {"markdown", "md"}, {"r", "r"}};

    /** A safe file name: no folders, no odd characters, and an ending that fits the language. */
    static String fileName(String said, String lang) {
        String n = said == null ? "" : said.trim().replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[^\\p{L}\\p{N}._-]+", "_").replaceAll("^[._]+", "");
        if (n.length() > 60) n = n.substring(n.length() - 60).replaceAll("^[._]+", "");
        if (n.isEmpty()) n = "code";
        if (n.indexOf('.') >= 0) return n;
        for (String[] e : ENDINGS) if (e[0].equals(lang)) return n + "." + e[1];
        return n + ".txt";
    }

    /** How many lines the code has. */
    static int lines(String code) { return code == null || code.isEmpty() ? 0 : code.split("\n", -1).length - (code.endsWith("\n") ? 1 : 0); }
}
