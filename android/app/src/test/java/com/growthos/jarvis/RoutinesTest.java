package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.Arrays;
import org.junit.Test;

public class RoutinesTest {
    private static String made(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        return c.type == VoiceCommand.Type.ROUTINE_SAVE ? c.target + " = " + c.message : c.type.name();
    }

    @Test public void makesRoutinesFromHowPeopleSayIt() {
        assertEquals("good night = turn on do not disturb | set an alarm for 6 am",
                made("When I say good night, turn on do not disturb and set an alarm for 6 am"));
        assertEquals("good night = turn on do not disturb | set an alarm for 6 am",
                made("hey jarvis when i say good night turn on do not disturb and set an alarm for 6 am"));
        assertEquals("lights out = turn off the torch | mute | lock the phone",
                made("whenever I say lights out, turn off the torch, mute and lock the phone"));
        assertEquals("office = put my phone on silent",
                made("create a routine called office that put my phone on silent"));
        assertEquals("work mode = open gmail | turn on do not disturb",
                made("make a new routine work mode to open gmail and turn on do not disturb"));
        assertEquals("bye = mute", made("when i say bye mute"));
        // Telugu-English steps work too.
        assertEquals("padukuntanu = torch off cheyyi | 6 ki alarm pettu", made("when i say padukuntanu torch off cheyyi and 6 ki alarm pettu"));
    }

    @Test public void keepsTeachingAppNamesAndRefusesUnclearSteps() {
        // "When I say X open Y" alone still teaches an app name.
        assertEquals("TEACH", made("when i say cloud open claude"));
        // Unknown steps, or more than 5: not a routine.
        assertNotEquals("ROUTINE_SAVE", VoiceCommand.parse("when i say party time dance with me").type.name());
        // A routine can't contain "stop listening" or another routine.
        assertNotEquals("ROUTINE_SAVE", VoiceCommand.parse("when i say quiet stop listening").type.name());
    }

    @Test public void listsAndDeletes() {
        assertEquals(VoiceCommand.Type.ROUTINE_LIST, VoiceCommand.parse("what are my routines").type);
        assertEquals(VoiceCommand.Type.ROUTINE_LIST, VoiceCommand.parse("list my routines").type);
        VoiceCommand d = VoiceCommand.parse("delete the good night routine");
        assertEquals(VoiceCommand.Type.ROUTINE_DELETE, d.type);
        assertEquals("good night", d.target);
        assertEquals("office", VoiceCommand.parse("remove routine office").target);
        assertEquals(VoiceCommand.Type.ROUTINE_LIST, VoiceCommand.fromBrain("ROUTINE_LIST", "", "").type);
        assertEquals(null, VoiceCommand.fromBrain("ROUTINE_SAVE", "x", "mute"));
    }

    @Test public void findsTheRoutineInWhatWasSaid() {
        assertEquals(Arrays.asList("good night"), Routines.candidates("good night"));
        assertEquals(Arrays.asList("start work mode", "work mode"), Routines.candidates("start work mode"));
        assertEquals(Arrays.asList("run my good night routine", "good night routine", "good night", "run my good night"),
                Routines.candidates("run my good night routine"));
        assertEquals("good night", Routines.candidates("Hey Jarvis, good night!").get(0));
    }

    @Test public void openThenAnotherStepIsTwoSteps() {
        assertEquals(Arrays.asList("open gmail", "turn on do not disturb"), VoiceCommand.stepTexts("open gmail and turn on do not disturb"));
        // A real app with "and" in its name typed as one command stays one command when the rest isn't a command.
        assertEquals(0, VoiceCommand.stepTexts("open tom and jerry").size());
    }
}
