package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PhoneJobsTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void sendsOrdinaryTexts() {
        assertEquals("SMS [ravi] [i'm late]", said("send an sms to Ravi saying I'm late"));
        assertEquals("SMS [amma] [i reached]", said("text Amma on sms that I reached"));
        assertEquals("SMS [kiran] [call me]", said("sms Kiran saying call me"));
        assertEquals("SMS [kiran]", said("send a text message to Kiran"));
        assertEquals("SMS [boss] [running late]", said("message boss saying running late via sms"));
        assertEquals("SMS [98480 12345] [hello]", said("sms 98480 12345 saying hello"));
        // WhatsApp stays the default for plain "message" / "send a message"
        assertEquals("SEND_MESSAGE", VoiceCommand.parse("send message to Ravi saying hi").type.toString());
        assertEquals("SEND_MESSAGE", VoiceCommand.parse("text Ravi saying I am coming").type.toString());
    }

    @Test public void savesContacts() {
        assertEquals("CONTACT_ADD [kiran plumber] [9848012345]", said("save 98480 12345 as Kiran plumber"));
        assertEquals("CONTACT_ADD [ravi] [+919848012345]", said("add a new contact Ravi with number +91 98480 12345"));
        assertEquals("CONTACT_ADD [suresh] [9000011111]", said("save Suresh's number 90000 11111"));
        assertEquals("CONTACT_ADD [dr rao]", said("add Dr Rao to my contacts"));
        assertEquals("CONTACT_ADD []", said("create a new contact"));
        // "save this number" is the number on screen (unchanged)
        assertNotEquals(VoiceCommand.Type.CONTACT_ADD, VoiceCommand.parse("save this number").type);
    }

    @Test public void recordsVideos() {
        assertEquals("VIDEO [back]", said("record a video"));
        assertEquals("VIDEO [selfie]", said("record a selfie video"));
        assertEquals("VIDEO [selfie]", said("take a video of me"));
        assertEquals("VIDEO [back]", said("open the video camera"));
        assertEquals("VIDEO [stop]", said("stop the video recording"));
        assertEquals("MEDIA [pause]", said("stop video")); // a playing video: unchanged
        assertEquals("VIDEO [stop]", said("stop recording the video"));
        // Unchanged
        assertEquals("PHOTO [photo]", said("take a photo"));
        assertNotEquals(VoiceCommand.Type.VIDEO, VoiceCommand.parse("record audio").type);
        assertNotEquals(VoiceCommand.Type.VIDEO, VoiceCommand.parse("record my screen").type);
    }

    @Test public void helpers() {
        assertTrue(PhoneJobs.isNumber("98480 12345"));
        assertTrue(PhoneJobs.isNumber("+919848012345"));
        assertFalse(PhoneJobs.isNumber("Ravi"));
        assertEquals("+919848012345", PhoneJobs.digits("+91 98480-12345"));
        assertEquals("I'm late", PhoneJobs.sentence("i'm late"));
        assertEquals("", PhoneJobs.sentence(""));
    }

    @Test public void newJobsAreLockedWhenPrivateAndKnownToTheBrain() {
        assertTrue(VoiceCommand.isPrivate(VoiceCommand.Type.SMS));
        assertTrue(VoiceCommand.isPrivate(VoiceCommand.Type.CONTACT_ADD));
        assertFalse(VoiceCommand.isPrivate(VoiceCommand.Type.VIDEO));
        assertEquals(VoiceCommand.Type.SMS, VoiceCommand.fromBrain("SMS", "Ravi", "hi").type);
        assertEquals("selfie", VoiceCommand.fromBrain("VIDEO", "selfie", "").target);
        assertEquals(null, VoiceCommand.fromBrain("VIDEO", "rm -rf", ""));
        assertEquals("9848012345", VoiceCommand.fromBrain("CONTACT_ADD", "Kiran", "98480 12345").message);
    }
}
