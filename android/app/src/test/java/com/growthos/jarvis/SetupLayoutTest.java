package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** The setup screen: AI service and key first, then the other groups, most used first; no button lost in the tidy-up. */
public class SetupLayoutTest {
    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    }

    private static final String SETUP = "src/main/java/com/growthos/jarvis/AssistantSetupActivity.java";

    @Test public void groupsComeInOrderWithTheKeyFirst() throws Exception {
        String s = read(SETUP);
        String[] order = {"healthCheck();", "group(\"ai\", \"AI service and key\", true)", "group(\"basics\", \"Basics to get started\", true)",
                "group(\"voice\", \"Hey Jarvis and your voice\", false)", "group(\"screen\", \"Screen jobs\", false)", "group(\"always\", \"Always on\", false)",
                "group(\"myvoice\", \"Jarvis speaking in your voice\", false)", "group(\"memory\", \"Memory and lessons\", false)", "group(\"advanced\", \"Advanced\", false)"};
        int at = s.indexOf("private void renderChecks()");
        for (String g : order) {
            int next = s.indexOf(g, at);
            assertTrue(g + " should come after the group before it", next > at);
            at = next;
        }
    }

    @Test public void theKeySectionHasEveryKeyButton() throws Exception {
        String s = read(SETUP);
        int a = s.indexOf("private void aiSection()"), b = s.indexOf("\n    }\n", a);
        String ai = s.substring(a, b);
        for (String label : new String[]{"\"Change AI service\"", "\"Choose AI and paste key\"", " model\"", " key\"", "\"Switch to another saved key\"",
                "\"Remove AI key\"", "AiVoice.savedLine(", "switch to Claude"}) assertTrue(label, ai.contains(label));
        String dialogs = read("src/main/java/com/growthos/jarvis/AiSetupDialogs.java");
        assertTrue(dialogs.contains("AiProvider.switchTo(a, p)"));
    }

    @Test public void closedGroupsStayInTheReportAndRememberTheirState() throws Exception {
        String s = read("src/main/java/com/growthos/jarvis/SetupList.java");
        int g = s.indexOf("    void group(");
        String group = s.substring(g, s.indexOf("\n    }\n", g));
        assertTrue(group.contains("\"open_\" + key") && group.contains("report.append"));
        assertTrue("a closed group is filled like an open one, only not shown", s.contains("body.setVisibility(open ? View.VISIBLE : View.GONE);"));
        assertTrue("rows go to the open group", group.contains("into = body;") && s.contains("into.addView(card, "));
    }
}
