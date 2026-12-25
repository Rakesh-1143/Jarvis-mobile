package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class VoiceUnlockTest {
    /** The notification once showed "Heard: blue mango" while the owner said the password, on the lock screen too. */
    @Test public void theSpokenPasswordIsNeverShownOrLogged() throws Exception {
        for (String f : new String[]{"PhoneRecognizer", "ListenTurns"}) {
            java.io.File file = new java.io.File("src/main/java/com/growthos/jarvis/" + f + ".java");
            String code = new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("updateNotification\\(\"Heard: \" \\+ (\\S+)|VoiceBus\\.heard\\((\\S+)").matcher(code);
            int seen = 0;
            while (m.find()) { seen++; assertTrue(f + ": " + m.group(), (m.group(1) == null ? m.group(2) : m.group(1)).startsWith("VoiceUnlockFlow.shown(s,")); }
            assertTrue(f, seen >= 2);
        }
    }

    @Test public void normalizesPasswords() {
        assertEquals("blue mango", VoiceUnlock.normalize("  Blue, Mango! "));
        assertEquals("blue mango", VoiceUnlock.stripPreamble(VoiceUnlock.normalize("My password is blue mango")));
        assertEquals("blue mango", VoiceUnlock.stripPreamble("blue mango"));
    }

    @Test public void hashMatchesOnlyTheSamePassword() throws Exception {
        byte[] salt = new byte[16];
        salt[0] = 7;
        byte[] a = VoiceUnlock.hash("blue mango", salt);
        assertArrayEquals(a, VoiceUnlock.hash("blue mango", salt));
        assertFalse(java.util.Arrays.equals(a, VoiceUnlock.hash("blue mangoes", salt)));
        byte[] other = new byte[16];
        assertFalse(java.util.Arrays.equals(a, VoiceUnlock.hash("blue mango", other)));
    }

    @Test public void parsesUnlockCommand() {
        assertEquals(VoiceCommand.Type.UNLOCK, VoiceCommand.parse("unlock my phone").type);
        assertEquals(VoiceCommand.Type.UNLOCK, VoiceCommand.parse("Hey Jarvis unlock").type);
        assertEquals(VoiceCommand.Type.UNLOCK, VoiceCommand.parse("please unlock the phone").type);
        assertEquals(VoiceCommand.Type.UNLOCK, VoiceCommand.parse("open my phone").type);
        assertEquals(VoiceCommand.Type.LOCK, VoiceCommand.parse("lock my phone").type);
        assertEquals(VoiceCommand.Type.OPEN_APP, VoiceCommand.parse("open phone").type);
    }
}
