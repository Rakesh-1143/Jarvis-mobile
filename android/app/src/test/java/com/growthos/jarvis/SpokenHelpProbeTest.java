package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * "What can you do", "is everything set up" and "open Jarvis setup" in the owner's words, through the same steps as
 * {@link IndianPhrasingsProbeTest#route} (wake word, polite starts and mishearings included).
 */
public class SpokenHelpProbeTest {

    static final String[][] SAID = {
            // the short help
            {"what can you do", "HELP"}, {"help", "HELP"}, {"hey jarvis what can you do", "HELP"}, {"kya kya kar sakte ho", "HELP"}, {"jarvis tum kya kya kar sakte ho", "HELP"},
            {"what commands do you know", "HELP"}, {"which commands do you know", "HELP"}, {"how do i use you", "HELP"}, {"how can i use you", "HELP"},
            {"what are you able to do", "HELP"}, {"help karo", "HELP"}, {"madad karo", "HELP"}, {"please tell me what all commands do you know", "HELP"},
            // examples stay examples
            {"give me some examples", "INFO:daily12:examples"},
            // the setup check: spoken only
            {"is everything set up", "READINESS"}, {"setup check", "READINESS:check"}, {"run a setup check", "READINESS:check"}, {"kya sab theek hai", "READINESS:check"},
            {"why aren't you working", "READINESS:check"}, {"jarvis why aren't you working", "READINESS:check"}, {"is everything okay", "READINESS:check"},
            {"sab theek hai kya", "READINESS:check"}, {"anni set ayyaya", "READINESS:check"}, {"are you set up", "READINESS"}, {"check setup", "READINESS"},
            // finishing setup still opens the next page
            {"what do you still need", "READINESS"}, {"finish the setup", "READINESS"},
            // the setup screen, at the right section
            {"open jarvis setup", "READINESS:open"}, {"open settings of jarvis", "READINESS:open"}, {"open jarvis settings", "READINESS:open"},
            {"hey jarvis open jarvis setup", "READINESS:open"}, {"please open the jarvis setup page", "READINESS:open"}, {"open kalki settings", "READINESS:open"},
            {"open jarvis setup ai key", "READINESS:open:ai"}, {"open ai key settings", "READINESS:open:ai"}, {"where do i paste my api key", "READINESS:open:ai"},
            {"open jarvis setup always on", "READINESS:open:always"}, {"open jarvis setup screen jobs", "READINESS:open:screen"},
            // still the phone's own pages
            {"open settings", "OPEN_APP:settings | OPEN_SETTINGS | SETTINGS_PAGE"}, {"open battery settings", "!READINESS"}, {"open wifi settings", "!READINESS"},
    };

    private static boolean fits(List<VoiceCommand> got, String want) {
        if (want.startsWith("!")) return got.size() != 1 || !got.get(0).type.name().equals(want.substring(1));
        for (String one : want.split(" \\| ")) {
            if (got.size() != 1) continue;
            VoiceCommand c = got.get(0);
            int colon = one.indexOf(':');
            String type = colon < 0 ? one : one.substring(0, colon);
            if (!c.type.name().equals(type)) continue;
            if (colon < 0 || c.target.trim().equals(one.substring(colon + 1))) return true;
        }
        return false;
    }

    @Test public void everyPhrasingLandsOnTheRightCommand() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            List<VoiceCommand> got = IndianPhrasingsProbeTest.route(s[0]);
            if (!fits(got, s[1])) wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(got) + "   (want " + s[1] + ")");
        }
        assertTrue(SAID.length >= 40);
        assertEquals(wrong.size() + " of " + SAID.length + " wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }
}
