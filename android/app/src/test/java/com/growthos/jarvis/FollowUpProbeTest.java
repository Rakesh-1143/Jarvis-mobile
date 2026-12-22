package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.Test;

/**
 * Follow-ups said right after Jarvis did something ("not clock, Claude", "wapas karo", "thoda aur", "also message Priya",
 * "the other one", "do it again"), through the same steps as {@link Conversation#handleCommand}: the first command is
 * read by the real parser, then the follow-up goes through the parser, {@link Heard#fix}, {@link Refer} (FixLast),
 * and the older follow-up readers (AGAIN / UNDO / IT_SWITCH, {@link Follow12}, {@link FollowUps}).
 * <p>
 * Expected: "TYPE:target" of what runs; "CORRECT:claude" = the app correction (forgets the wrong app, learns the words,
 * opens Claude); "PERSON:rahul sharma" = the person correction (asks before ending a call, asks before calling);
 * "UNDO>TOGGLE:wifi" = undo and what it does.
 */
public class FollowUpProbeTest {

    static final List<String> OFFERED = Arrays.asList("Ravi Kumar", "Ravi Teja");

    static final String[][] SAID = {
            // 1. corrections right after opening the wrong app
            {"open clock", "not clock, Claude", "CORRECT:claude"},
            {"open clock", "not clock claude", "CORRECT:claude"},
            {"open clock", "Claude not clock", "CORRECT:claude"},
            {"open clock", "no, I said Claude", "CORRECT:claude"},
            {"open clock", "I meant Claude", "CORRECT:claude"},
            {"open clock", "wrong app", "CORRECT:"},
            {"open clock", "galat app", "CORRECT:"},
            {"open clock", "galat app khol diya", "CORRECT:"},
            {"open clock", "nahi, Claude bola", "CORRECT:claude"},
            {"open clock", "nahi claude bola tha", "CORRECT:claude"},
            {"open clock", "maine claude bola", "CORRECT:claude"},
            {"open clock", "galat app, claude kholo", "CORRECT:claude"},
            {"open clock", "no open claude", "CORRECT:claude"},
            {"open clock", "kya bola", "REPEAT:"},
            // ... and after calling or messaging the wrong person
            {"call rahul kumar", "no, call Rahul Sharma not Rahul Kumar", "PERSON:rahul sharma"},
            {"call rahul kumar", "not rahul kumar, rahul sharma", "PERSON:rahul sharma"},
            {"call rahul kumar", "no I said rahul sharma", "PERSON:rahul sharma"},
            {"call rahul kumar", "wrong person", "PERSON:"},
            {"call rahul kumar", "galat number", "PERSON:"},
            {"call rahul kumar", "nahi rahul sharma ko call karo", "PERSON:rahul sharma"},
            {"message rahul i'm late", "no I meant priya", "PERSON:priya"},
            // 2. undo the last device change
            {"turn on wifi", "undo", "UNDO>TOGGLE:wifi"},
            {"turn on wifi", "turn it back", "UNDO>TOGGLE:wifi"},
            {"turn on wifi", "wapas karo", "UNDO>TOGGLE:wifi"},
            {"turn on wifi", "wapas kar do", "UNDO>TOGGLE:wifi"},
            {"turn on wifi", "pehle jaisa karo", "UNDO>TOGGLE:wifi"},
            {"turn on wifi", "never mind, turn it off", "IT_SWITCH:off"},
            {"turn on the torch", "never mind turn it off", "IT_SWITCH:off"},
            {"turn on the torch", "isko band karo", "IT_SWITCH:off"},
            {"turn on the torch", "sorry, undo that", "UNDO>TORCH:off"},
            {"volume up", "wapas karo", "UNDO>VOLUME:down"},
            {"brightness up", "revert that", "UNDO>BRIGHTNESS:down"},
            {"turn on do not disturb", "galti se, wapas karo", "UNDO>DND:off"},
            // 3. repeat and refer back
            {"volume up", "do it again", "AGAIN:"},
            {"volume up", "again", "AGAIN:"},
            {"volume up", "one more time", "AGAIN:"},
            {"volume up", "phir se karo", "AGAIN:"},
            {"turn on wifi", "the same for bluetooth", "TOGGLE:bluetooth"},
            {"turn on wifi", "and bluetooth too", "TOGGLE:bluetooth"},
            {"volume up", "louder", "VOLUME:up"},
            {"volume up", "more", "VOLUME:up"},
            {"volume up", "a bit more", "VOLUME:up"},
            {"volume down", "thoda aur", "VOLUME:down"},
            {"volume up", "less", "VOLUME:down"},
            {"set volume to 50", "a little more", "VOLUME:up"},
            {"set volume to 50", "make it 70", "VOLUME_SET:70"},
            {"set brightness to 50 percent", "thoda kam", "BRIGHTNESS:down"},
            {"message rahul i'm late", "also message Priya", "SEND_MESSAGE:priya"},
            {"message rahul i'm late", "priya ko bhi bhejo", "SEND_MESSAGE:priya"},
            {"message rahul i'm late", "send it to priya too", "SEND_MESSAGE:priya"},
            {"message rahul i'm late", "same to priya", "SEND_MESSAGE:priya"},
            {"message rahul i'm late", "also call priya", "CALL:priya"},
            {"call rahul", "priya ko bhi", "CALL:priya"},
            {"call rahul", "also call priya", "CALL:priya"},
            {"call ravi", "and the other one", "CALL:Ravi Teja"},
            {"call ravi", "the second one", "CALL:Ravi Teja"},
            {"call ravi", "dusra wala", "CALL:Ravi Teja"},
            {"message ravi happy birthday", "the other one too", "SEND_MESSAGE:Ravi Teja"},
            {"set an alarm for 6", "make it 7", "ALARM_CONTROL:cancel:06:00 + ALARM:07:00"},
            {"set an alarm for 6", "cancel that", "ALARM_CONTROL:cancel:06:00"},
    };

    /** What runs for a follow-up, said within a few seconds of the first command. */
    static String route(String firstWords, String said) {
        VoiceCommand last = VoiceCommand.parse(firstWords);
        String text = said;
        VoiceCommand c = VoiceCommand.parse(text);
        if (c.type == VoiceCommand.Type.UNKNOWN) {
            String fixed = Heard.fix(text);
            VoiceCommand fc = fixed.equals(text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim()) ? null : VoiceCommand.parse(fixed);
            if (fc != null && fc.type != VoiceCommand.Type.UNKNOWN) { c = fc; text = fixed; }
        }
        // FixLast: the "which one" question was answered with the first choice; the app just opened is the first command's.
        String lastOpen = last.type == VoiceCommand.Type.OPEN_APP ? last.target : "";
        Refer.Fix f = Refer.read(text, c.type, last, 5_000, true, lastOpen, 5_000, OFFERED, 0, 5_000, null);
        if (f != null) {
            switch (f.kind) {
                case APP: return "CORRECT:" + f.words;
                case PERSON: return "PERSON:" + f.words;
                default: c = f.run; break;
            }
        } else {
            if (c.type == VoiceCommand.Type.UNKNOWN && SayAgainOrSlower.command(text, null) != null) c = SayAgainOrSlower.command(text, null);
            if (c.type == VoiceCommand.Type.UNKNOWN) {
                String rest = Follow12.afterLead(text);
                if (rest != null) c = VoiceCommand.parse(rest);
                else if (Follow12.again(text)) c = new VoiceCommand(VoiceCommand.Type.AGAIN, "");
            }
            if (c.type == VoiceCommand.Type.UNKNOWN) {
                List<VoiceCommand> changed = FollowUps.adjust(last, text);
                if (changed == null) changed = Follow12.next(last, text, 5_000, Follow12.TOO_WINDOW_MS);
                if (changed != null) {
                    StringBuilder b = new StringBuilder();
                    for (VoiceCommand v : changed) b.append(b.length() == 0 ? "" : " + ").append(v.type).append(':').append(v.target);
                    return b.toString();
                }
            }
        }
        if (c.type == VoiceCommand.Type.UNDO) {
            VoiceCommand u = Refer.undo(last, null, null);
            return "UNDO>" + (u == null ? "nothing" : u.type + ":" + u.target);
        }
        return c.type + ":" + c.target;
    }

    @Test
    public void everyFollowUpLandsOnTheRightCommand() {
        assertTrue("at least 60 follow-ups", SAID.length >= 60);
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            String got = route(s[0], s[1]);
            if (!got.equals(s[2])) wrong.add("after \"" + s[0] + "\": " + s[1] + "  =>  " + got + "   (want " + s[2] + ")");
        }
        assertTrue(wrong.size() + " follow-ups went wrong:\n" + String.join("\n", wrong), wrong.isEmpty());
    }

    /** Late or overheard: nothing is changed by words said long after, or by talk that is no follow-up. */
    @Test
    public void lateOrUnrelatedWordsChangeNothing() {
        VoiceCommand wifi = VoiceCommand.parse("turn on wifi");
        assertTrue(Refer.read("wapas karo", VoiceCommand.Type.UNKNOWN, wifi, Refer.SOON_MS + 1, true, "", 0, null, -1, 0, null) == null);
        assertTrue(Refer.read("thoda aur", VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("volume up"), Refer.QUIET_MS + 1, false, "", 0, null, -1, 0, null) == null);
        // conversation mode, said without "Hey Jarvis" a few seconds after: still understood
        Refer.Fix quiet = Refer.read("thoda aur", VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("volume up"), 10_000, false, "", 0, null, -1, 0, null);
        assertTrue(quiet != null && quiet.run.type == VoiceCommand.Type.VOLUME && "up".equals(quiet.run.target));
        quiet = Refer.read("wapas karo", VoiceCommand.Type.UNKNOWN, wifi, 10_000, false, "", 0, null, -1, 0, null);
        assertTrue(quiet != null && quiet.run.type == VoiceCommand.Type.UNDO);
        for (String talk : new String[]{"what a match", "aur batao", "the other day", "no problem", "kya hua", "theek hai"})
            assertTrue(talk, Refer.read(talk, VoiceCommand.parse(talk).type, wifi, 5_000, false, "", 0, OFFERED, 0, 5_000, null) == null);
    }

    /** The hooks that put this in the real pipeline are in place. */
    @Test
    public void wiredIntoThePipeline() throws Exception {
        String conv = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/Conversation.java")), java.nio.charset.StandardCharsets.UTF_8);
        String runner = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/CommandRunner.java")), java.nio.charset.StandardCharsets.UTF_8);
        String people = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/growthos/jarvis/PeopleActions.java")), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(conv.contains("new FixLast(s).handle(text, c, guesses)"));
        assertTrue(conv.indexOf("new FixLast(s).handle(") < conv.indexOf("Follow12.afterLead(text)")); // before "also ..." is cut off
        assertTrue(conv.contains("FixLast.chose("));
        assertTrue(people.contains("FixLast.chose(labels, pick)"));
        assertTrue(runner.contains("FixLast.undo(last)"));
        assertTrue(runner.contains("FixLast.before(s, c)"));
        assertTrue(runner.contains("FixLast.preferredName(s, c.target)"));
    }
}
