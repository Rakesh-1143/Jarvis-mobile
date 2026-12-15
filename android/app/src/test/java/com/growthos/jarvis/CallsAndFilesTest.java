package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CallsAndFilesTest {
    private static String p(String s) {
        VoiceCommand v = VoiceCommand.parse(s);
        return v.type + "|" + v.target + "|" + v.message;
    }

    @Test public void missedCallsUnknownCallersAndDownloads() {
        assertEquals("CALL_BACK||", p("call my last missed call"));
        assertEquals("INFO|moto14:page|calls", p("silence unknown callers"));
        assertEquals("INFO|moto14:page|calls", p("unknown calls ko silent karo"));
        assertEquals("TAP|block|", p("block this number"));
        assertEquals("OPEN_SCREEN|downloads|", p("find the pdf i downloaded"));
        assertEquals("WEATHER||", p("what should i wear today"));
    }
}
