package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

/** The phone's own pattern engine is not the computer's: {@link MessageTidy} must load and work there too. */
@RunWith(AndroidJUnit4.class)
public class MessageTidyOnPhoneTest {
    @Test public void tidiesOnThePhone() {
        assertEquals("I will be 10 minutes late", MessageTidy.clean("Um, I will be, uh, 10 minutes late"));
        assertEquals("i will come tomorrow", MessageTidy.clean("i will i will come tomorrow"));
        assertEquals("मैं कल आऊंगा", MessageTidy.clean("मैं मैं उम्म कल आऊंगा"));
        assertEquals("నేను రేపు వస్తాను", MessageTidy.clean("నేను నేను రేపు వస్తాను"));
        assertEquals("send 1,600", MessageTidy.clean("send 1,500 no 1,600"));
        assertEquals("chinna chinna pillalu", MessageTidy.clean("chinna chinna pillalu"));
    }
}
