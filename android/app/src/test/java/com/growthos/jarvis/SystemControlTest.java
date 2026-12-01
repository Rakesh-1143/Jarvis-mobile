package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SystemControlTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]";
    }

    @Test public void alarmsAndTimers() {
        assertEquals("ALARM_CONTROL [dismiss]", said("stop the alarm"));
        assertEquals("ALARM_CONTROL [dismiss]", said("turn off the alarm"));
        assertEquals("ALARM_CONTROL [dismiss]", said("alarm aapu"));
        assertEquals("ALARM_CONTROL [snooze]", said("snooze"));
        assertEquals("ALARM_CONTROL [snooze:10]", said("snooze the alarm for 10 minutes"));
        assertEquals("ALARM_CONTROL [cancel:06:00]", said("cancel my 6 am alarm"));
        assertEquals("ALARM_CONTROL [cancel:19:30]", said("turn off the alarm for 7:30 pm"));
        assertEquals("ALARM_CONTROL [all]", said("delete all my alarms"));
        assertEquals("ALARM_CONTROL [timer]", said("stop the timer"));
        assertEquals("Snoozed for 10 minutes, Boss.", SystemControl.alarmWords("snooze:10"));
        assertEquals("Turning off your 6:00 AM alarm, Boss.", SystemControl.alarmWords("cancel:06:00"));
    }

    @Test public void screensAndApps() {
        assertEquals("NOTIF_CLEAR []", said("clear all notifications"));
        assertEquals("NOTIF_CLEAR []", said("dismiss my notifications"));
        assertEquals("PHONE_ACTION [quick_settings]", said("open quick settings"));
        assertEquals("PHONE_ACTION [power_menu]", said("show the power menu"));
        assertEquals("PHONE_ACTION [split_screen]", said("split screen"));
        assertEquals("PHONE_ACTION [last_app]", said("switch to the last app"));
        assertEquals("PHONE_ACTION [close_all]", said("close all apps"));
        assertEquals("PHONE_ACTION [close_all]", said("clear recent apps"));
        assertEquals("CLOSE_APP [youtube]", said("close youtube"));
        assertEquals("CLOSE_APP []", said("close this app"));
        assertEquals("CLOSE_APP [instagram]", said("exit instagram app"));
    }

    @Test public void volumesFindAndText() {
        assertEquals("STREAM_VOLUME [ring:50]", said("ring volume 50 percent"));
        assertEquals("STREAM_VOLUME [alarm:100]", said("alarm volume max"));
        assertEquals("STREAM_VOLUME [notification:0]", said("mute notifications"));
        assertEquals("STREAM_VOLUME [ring:up]", said("increase the ringtone volume"));
        assertEquals("STREAM_VOLUME [call:down]", said("call volume down"));
        assertEquals("FIND_PHONE []", said("where is my phone"));
        assertEquals("FIND_PHONE []", said("i can't find my phone"));
        assertEquals("FIND_PHONE []", said("naa phone ekkada"));
        assertEquals("TEXT_EDIT [select_all]", said("select all"));
        assertEquals("TEXT_EDIT [copy]", said("copy that"));
        assertEquals("TEXT_EDIT [paste]", said("paste"));
        assertEquals("TEXT_EDIT [clear]", said("clear the text"));
    }

    @Test public void existingCommandsUnchanged() {
        assertEquals("CANCEL []", said("stop"));
        assertEquals("MEDIA [pause]", said("stop the music"));
        assertEquals("CALL_CONTROL [end]", said("cut the call"));
        assertEquals("VOLUME [mute]", said("mute"));
        assertEquals("VOLUME_SET [70]", said("media volume 70%"));
        assertEquals("ALARM [06:00]", said("set an alarm for 6 am"));
        assertEquals("NEXT_ALARM []", said("when is my next alarm"));
        assertEquals("RECALL [keys]", said("where are my keys"));
        assertEquals("LIST_CLEAR [shopping]", said("clear my shopping list"));
        assertEquals("CLEAR_NOTES []", said("clear my notes"));
        assertEquals("READ_NOTIFICATIONS []", said("read my notifications"));
    }
}
