package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** "I'll remind you to pay rent", but "about the meeting" and "about loan emi kattali". */
public class ReminderNameTest {
    @Test public void aJobOrAThing() {
        for (String t : new String[]{"pay rent", "call Ravi", "go to the gym", "take medicine", "book appointment", "vacuum the house", "pick up the kids", "water the plants", "not eat sugar", "call amma at the hospital"}) assertEquals("to " + t, Reminders.about(t));
        for (String t : new String[]{"the meeting", "dentist", "gym", "water bill", "loan emi kattali", "my flight", "గ్యాస్ బుక్ చెయ్యాలి", "किराया देना है", "ravi's birthday", "meeting hai", "test results", "call with ravi", "gas book karna hai"}) assertEquals("about " + t, Reminders.about(t));
    }
}
