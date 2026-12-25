package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Reading the AI's code, also while it arrives and when it is cut off, and what is sent for a change. */
public class CodeReplyTest {
    private static final String WHOLE = "SAY: I made a small counter, Boss.\nFILE: counter.py\n```python\ndef go():\n    for i in range(3):\n        print(i)\n\ngo()\n```\n===END===";
    private static final String CODE = "def go():\n    for i in range(3):\n        print(i)\n\ngo()";

    @Test public void readsTheWholeReply() {
        CodeReply r = CodeReply.read(WHOLE);
        assertEquals("I made a small counter, Boss.", r.say);
        assertEquals("counter.py", r.file);
        assertEquals("python", r.lang);
        assertEquals(CODE, r.code);
        assertTrue(r.complete);
        assertEquals(5, CodeReply.lines(r.code));
    }

    @Test public void readsLooserReplies() {
        CodeReply r = CodeReply.read("**SAY:** Done.\r\n**FILE:** `a/b/my page.html`\r\n```html\r\n<p>x</p>\r\n```\r\nHope that helps!");
        assertEquals("Done.", r.say);
        assertEquals("my_page.html", r.file);
        assertEquals("<p>x</p>", r.code);
        assertTrue(r.complete);
        r = CodeReply.read("Here you go.\n```js\nlet a = 1;\n```");
        assertEquals("Here you go.", r.say);
        assertEquals("code.js", r.file);
        r = CodeReply.read("SAY: It counts to three.\n===END===");
        assertEquals("It counts to three.", r.say);
        assertNull(r.code);
        assertTrue(r.complete);
        r = CodeReply.read("SAY: ok\nFILE: README.md\n```markdown\n# A\n```bash\nls\n```\nmore\n```\n===END===");
        assertEquals("# A\n```bash\nls\n```\nmore", r.code);
    }

    @Test public void everyCutIsNoticedAndJoinedWithoutLossOrRepeat() {
        int codeStart = WHOLE.indexOf("def"), codeEnd = WHOLE.indexOf("\n```\n===");
        for (int cut = codeStart; cut <= codeEnd; cut++) {
            String part = WHOLE.substring(0, cut);
            assertFalse("cut at " + cut, CodeReply.read(part).complete);
            String had = CodeReply.wholeLines(part), rest = WHOLE.substring(had.length());
            assertEquals("cut at " + cut, CODE, CodeReply.read(CodeReply.join(had, rest)).code);
            assertEquals("fence again, cut at " + cut, CODE, CodeReply.read(CodeReply.join(had, "```python\n" + rest)).code);
        }
    }

    @Test public void repeatedLinesAndRestartsAreDropped() {
        String had = WHOLE.substring(0, WHOLE.indexOf("        print"));
        String again = "    for i in range(3):\n        print(i)\n\ngo()\n```\n===END===";
        assertEquals(CODE, CodeReply.read(CodeReply.join(had, again)).code);
        assertEquals(CODE, CodeReply.read(CodeReply.join(had, WHOLE)).code);
        assertEquals("a {\n}\n}", CodeReply.read(CodeReply.join("FILE: a.txt\n```\na {\n}\n", "}\n```")).code);
    }

    @Test public void fileNamesAreSafe() {
        assertEquals("passwd.txt", CodeReply.fileName("../../etc/passwd", ""));
        assertEquals("x.sh", CodeReply.fileName(".x.sh", "bash"));
        assertEquals("code.html", CodeReply.fileName("", "html"));
        assertTrue(CodeReply.fileName("a".repeat(300) + ".py", "python").length() <= 60);
    }

    @Test public void theDeskKeepsVersionsAndTalk() throws Exception {
        CodeDesk d = new CodeDesk();
        assertFalse(d.undo());
        for (int i = 0; i < 9; i++) { d.put(new CodeDesk.Version("a.py", "python", "v" + i, true), i == 0); d.talked("ask " + i, "said " + i); }
        CodeDesk e = CodeDesk.of(d.json());
        assertEquals("v8", e.now.code);
        assertEquals(CodeDesk.TURNS, e.turns.size());
        assertEquals("ask 8", e.turns.get(CodeDesk.TURNS - 1).asked);
        for (int i = 7; i >= 9 - 1 - CodeDesk.UNDO; i--) { assertTrue(e.undo()); assertEquals("v" + i, e.now.code); }
        assertFalse(e.undo());
        e.put(new CodeDesk.Version("b.py", "python", "new", false), true);
        assertTrue(e.turns.isEmpty());
        assertFalse(CodeDesk.of(e.json()).now.complete);
    }

    @Test public void aChangeSendsTheCodeAndTheTalk() throws Exception {
        CodeDesk.Version v = new CodeDesk.Version("counter.py", "python", CODE, true);
        JSONObject b = CodeWriter.body("count to ten", v, Collections.singletonList(new CodeDesk.Turn("write a counter", "I made a counter.")), null, AiProvider.GEMINI, "");
        JSONArray c = b.getJSONArray("contents");
        assertEquals(3, c.length());
        String last = c.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getString("text");
        assertTrue(last, last.contains(CODE) && last.endsWith("The owner says: count to ten"));
        JSONArray more = CodeWriter.body("x", null, Collections.emptyList(), "SAY: a", AiProvider.GEMINI, "").getJSONArray("contents");
        assertEquals("model", more.getJSONObject(1).getString("role"));
        assertEquals("user", more.getJSONObject(2).getString("role"));
    }

    @Test public void aCutFileGoesOnFromItsLastWholeLine() {
        String begun = CodeWriter.begun(new CodeDesk.Version("counter.py", "python", "def go():\n    for i in ra", false));
        assertTrue(begun, begun.endsWith("```python\ndef go():\n"));
        assertEquals(CODE, CodeReply.read(CodeReply.join(begun, "    for i in range(3):\n        print(i)\n\ngo()\n```\n" + CodeReply.END)).code);
    }

    @Test public void onlyAFewSentencesAreSpoken() {
        assertEquals("Hi.", CodeTalk.spoken(" Hi. "));
        String s = CodeTalk.spoken("This sentence is repeated. ".repeat(40));
        assertTrue(s.length() <= 320 && s.endsWith("."));
        assertTrue(CodeTalk.spoken("word ".repeat(200)).length() <= 320);
    }
}
