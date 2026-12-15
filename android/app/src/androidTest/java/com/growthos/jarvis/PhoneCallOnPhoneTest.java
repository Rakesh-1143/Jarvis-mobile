package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.content.Context;
import android.media.AudioManager;
import android.telephony.TelephonyManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * On a (virtual) phone: a call rings (scripts/android-phone-tests.sh starts it with "adb emu gsm call"), Jarvis answers
 * it, then "call cut karo" is understood and really ends the call. Uses the same code the voice command runs.
 */
@RunWith(AndroidJUnit4.class)
public class PhoneCallOnPhoneTest {
    private Context ctx;

    @Before public void allowCalls() {
        ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try {
            InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(ctx.getPackageName(), Manifest.permission.ANSWER_PHONE_CALLS);
        } catch (RuntimeException alreadyGranted) { ErrorLog.ignored("PhoneCallOnPhoneTest.allowCalls", alreadyGranted); }
    }

    /** "ringing", "in call" or "idle": from the phone's call state, or its audio mode where the state can't be read. */
    private String state() {
        try {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            int s = tm.getCallState();
            return s == TelephonyManager.CALL_STATE_RINGING ? "ringing" : s == TelephonyManager.CALL_STATE_OFFHOOK ? "in call" : "idle";
        } catch (SecurityException e) {
            int m = ((AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).getMode();
            return m == AudioManager.MODE_RINGTONE ? "ringing" : m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION ? "in call" : "idle";
        }
    }

    private boolean waitFor(String want, long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) { if (want.equals(state())) return true; Thread.sleep(250); }
        return want.equals(state());
    }

    @Test public void answersThenHangsUpOnCallCutKaro() throws Exception {
        assertTrue("no call rang (the script starts one with adb emu gsm call)", waitFor("ringing", 30000));
        VoiceCommand answer = VoiceCommand.parse("answer the call");
        assertEquals(VoiceCommand.Type.CALL_CONTROL, answer.type);
        assertNull(PhoneActions.callControl(ctx, answer.target));
        assertTrue("the call was not answered", waitFor("in call", 15000));

        VoiceCommand cut = VoiceCommand.parse("call cut karo");
        assertEquals(VoiceCommand.Type.CALL_CONTROL, cut.type);
        assertEquals("end", cut.target);
        assertNull(PhoneActions.callControl(ctx, cut.target));
        assertTrue("the call did not end", waitFor("idle", 15000));
    }
}
