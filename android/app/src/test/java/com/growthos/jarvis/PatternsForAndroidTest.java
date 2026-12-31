package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Android reads patterns with its own engine (ICU). It refuses a few that Java takes: "[:. ]" with a ":]" further on ended
 * Jarvis at every sentence, and no unit test could see it. This test writes all patterns of the app to
 * build/android-patterns.txt, and scripts/android-patterns.py then tries each of them with ICU.
 */
public class PatternsForAndroidTest {
    private final Set<String> lines = new HashSet<>();

    @Test public void allPatternsAreWrittenDown() throws Exception {
        Set<String> lines = all();
        Files.createDirectories(Paths.get("build"));
        try (PrintWriter w = new PrintWriter("build/android-patterns.txt", "UTF-8")) { for (String l : lines) w.println(l); }
    }

    /** Every pattern of the app: where it is, its flags, and the pattern in base64, with tabs between them. */
    static Set<String> all() throws Exception {
        PatternsForAndroidTest t = new PatternsForAndroidTest();
        t.collect();
        return t.lines;
    }

    private void collect() throws Exception {
        Path home = Paths.get(VoiceCommand.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (Files.isDirectory(home)) read(home);
        else try (FileSystem jar = FileSystems.newFileSystem(home, (ClassLoader) null)) { read(jar.getPath("/")); }
        assertTrue("only " + lines.size() + " patterns found in " + home, lines.size() > 5000);
    }

    private void read(Path home) throws IOException {
        List<Path> classes;
        VoiceCommand.parse("what is the time"); // sets the classes up in the app's own order: Words13 can't come before Reword13
        try (Stream<Path> all = Files.walk(home)) { classes = all.filter(p -> p.toString().contains("com/growthos/jarvis/") && p.toString().endsWith(".class")).sorted().collect(Collectors.toList()); }
        for (Path p : classes) {
            String name = p.toString().replaceFirst(".*(?=com/growthos/jarvis/)", "").replace(".class", "").replace('/', '.');
            if (name.replaceFirst("\\$.*", "").endsWith("Test")) continue;
            for (String s : strings(p)) {
                if (!s.matches("(?s).*[\\\\*+?\\[({|^$].*")) continue;
                try { java.util.regex.Pattern.compile(s); } catch (RuntimeException | StackOverflowError e) { continue; } // no pattern
                keep(name, 0, s);
            }
            try { // those put together while the app runs
                for (Field f : Class.forName(name).getDeclaredFields()) if (Modifier.isStatic(f.getModifiers())) { f.setAccessible(true); look(name + "." + f.getName(), f.get(null), 0); }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) { continue; } // needs a phone
        }
    }

    private void look(String at, Object v, int deep) {
        if (v == null || deep > 3) return;
        if (v instanceof Pattern) keep(at, ((Pattern) v).flags(), ((Pattern) v).pattern());
        else if (v instanceof Object[]) for (Object x : (Object[]) v) look(at, x, deep + 1);
        else if (v instanceof Iterable) for (Object x : (Iterable<?>) v) look(at, x, deep + 1);
        else if (v instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) { look(at, e.getKey(), deep + 1); look(at, e.getValue(), deep + 1); }
    }

    private void keep(String at, int flags, String pattern) { lines.add(at + "\t" + flags + "\t" + Base64.getEncoder().encodeToString(pattern.getBytes(StandardCharsets.UTF_8))); }

    /** The string constants of a class file. */
    private static List<String> strings(Path p) throws IOException {
        List<String> found = new ArrayList<>();
        try (DataInputStream d = new DataInputStream(new BufferedInputStream(Files.newInputStream(p)))) {
            d.readInt(); d.readInt();
            int n = d.readUnsignedShort();
            Map<Integer, String> text = new HashMap<>();
            List<Integer> constants = new ArrayList<>();
            for (int i = 1; i < n; i++) switch (d.readUnsignedByte()) {
                case 1: text.put(i, d.readUTF()); break;
                case 8: constants.add(d.readUnsignedShort()); break;
                case 7: case 16: case 19: case 20: d.readUnsignedShort(); break;
                case 5: case 6: d.readLong(); i++; break; // these two take two places
                case 15: d.readUnsignedByte(); d.readUnsignedShort(); break;
                default: d.readInt();
            }
            for (int i : constants) found.add(text.get(i));
        }
        return found;
    }
}
