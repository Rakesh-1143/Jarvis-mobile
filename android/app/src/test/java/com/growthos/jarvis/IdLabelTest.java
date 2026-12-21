package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

public class IdLabelTest {
    @Test public void developerNamesBecomeWords() {
        assertEquals("search", IdLabel.from("com.app:id/btn_search"));
        assertEquals("menu overflow", IdLabel.from("com.app:id/menuOverflow"));
        assertEquals("more options", IdLabel.from("com.whatsapp:id/iv_more_options"));
        assertEquals("send", IdLabel.from("com.whatsapp:id/send"));
        assertEquals("action bar back", IdLabel.from("action_bar_back_button"));
        assertEquals("email", IdLabel.from("com.app:id/et_email")); // a text box with no hint
        assertEquals("phone", IdLabel.from("com.app:id/input_phone_field"));
    }

    @Test public void meaninglessNamesGiveNothing() {
        assertEquals("", IdLabel.from(null));
        assertEquals("", IdLabel.from(""));
        assertEquals("", IdLabel.from("com.app:id/a1b"));
        assertEquals("", IdLabel.from("com.app:id/iv"));
        assertEquals("", IdLabel.from("com.app:id/image_view_123"));
        assertEquals("", IdLabel.from("com.app:id/xz"));
    }

    @Test public void aSendIconStillAsksFirst() {
        assertTrue(AgentRules.sensitive("icon: send"));
        assertFalse(AgentRules.sensitive("icon: search"));
    }
}
