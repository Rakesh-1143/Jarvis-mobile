package com.growthos.jarvis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** The lists of sentences in src/test/resources/knowledge: one sentence a line, # starts a remark. */
final class KnowledgeLists {
    private KnowledgeLists() { }

    static List<String> read(String name) { return lines("src/test/resources/knowledge/" + name); }

    static List<String> lines(String file) {
        Path p = Paths.get(file);
        if (!Files.exists(p)) p = Paths.get("android/app").resolve(file);
        List<String> all = new ArrayList<>();
        try {
            for (String l : Files.readAllLines(p, StandardCharsets.UTF_8)) if (!l.trim().isEmpty() && !l.startsWith("#")) all.add(l);
        } catch (IOException e) { throw new AssertionError(file, e); }
        return all;
    }
}
