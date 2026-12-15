package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDate;
import org.junit.Test;

/** Round 12: a call with a time is a reminder, "sms me" is no contact, "the list" is the shopping list, date arithmetic. */
public class RoundTwelveCallsTest {

    private static void is(String heard, VoiceCommand.Type type, String target, String message) {
        VoiceCommand c = VoiceCommand.parse(heard);
        assertEquals(heard, type, c.type);
        assertEquals(heard + " (target)", target, c.target.trim());
        if (message != null) assertEquals(heard + " (message)", message, c.message.trim());
    }

    @Test public void callWithATimeIsAReminderToCall() {
        is("call ravi at 5 pm", VoiceCommand.Type.REMINDER, "17:00", "call ravi");
        is("call ravi tomorrow at 5", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 17:00", "call ravi");
        is("call amma in 10 minutes", VoiceCommand.Type.REMINDER, "+600", "call amma");
        is("call papa after 2 hours", VoiceCommand.Type.REMINDER, "+7200", "call papa");
        is("call ravi kumar at 6 pm", VoiceCommand.Type.REMINDER, "18:00", "call ravi kumar");
        is("call ravi at five pm", VoiceCommand.Type.REMINDER, "17:00", "call ravi");
        is("give a call to ravi at 5 pm", VoiceCommand.Type.REMINDER, "17:00", "call ravi");
    }

    @Test public void hindiCallAtATimeIsAReminder() {
        assertEquals("remind me at 5 to call ravi", HeardGaps.fix("ravi ko 5 baje call karna hai"));
        assertEquals("remind me tomorrow at 5 to call ravi", HeardGaps.fix("kal ravi ko 5 baje call karna hai"));
        assertEquals(VoiceCommand.Type.REMINDER, VoiceCommand.parse("ravi ko 5 baje call karna hai").type);
        assertEquals("call ravi", VoiceCommand.parse("ravi ko 5 baje call karna hai").message.trim());
        is("amma ko kal 6 baje call karna", VoiceCommand.Type.REMINDER_PLAN, "tomorrow 18:00", "call amma");
        is("ravi ko call karo", VoiceCommand.Type.CALL, "ravi", null);
    }

    @Test public void plainCallsStayCalls() {
        is("call ravi", VoiceCommand.Type.CALL, "ravi", null);
        is("call 9876543210", VoiceCommand.Type.CALL, "9876543210", null);
        is("call 100", VoiceCommand.Type.CALL, "100", null);
        is("call ravi on mobile", VoiceCommand.Type.CALL, "ravi", null);
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("call ravi at work").type);
    }

    @Test public void smsMeIsNotAContactCalledMe() {
        for (String s : new String[]{"sms me", "send sms to me", "sms me saying hi", "sms to me saying hi", "text me", "message me"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertNotEquals(s, VoiceCommand.Type.SMS, c.type);
            assertNotEquals(s, VoiceCommand.Type.SEND_MESSAGE, c.type);
        }
        is("sms ravi hi", VoiceCommand.Type.SMS, "ravi hi", null);
    }

    @Test public void theListIsTheShoppingList() {
        is("add milk and bread to the list", VoiceCommand.Type.LIST_ADD, "shopping", "milk | bread");
        is("add milk to my list", VoiceCommand.Type.LIST_ADD, "shopping", "milk");
        is("add milk to list", VoiceCommand.Type.LIST_ADD, "shopping", "milk");
        is("remove eggs from the list", VoiceCommand.Type.LIST_REMOVE, "shopping", "eggs");
        is("what's on the list", VoiceCommand.Type.LIST_READ, "shopping", null);
        is("clear the list", VoiceCommand.Type.LIST_CLEAR, "shopping", null);
        is("add tent to my packing list", VoiceCommand.Type.LIST_ADD, "packing", "tent");
        assertEquals("shopping", Lists.canonical("the"));
        assertEquals("shopping", Lists.canonical(""));
        assertEquals("shopping", Lists.canonical("my grocery"));
        assertEquals("to-do", Lists.canonical("my to do"));
    }

    @Test public void daysAfterADateIsDateArithmetic() {
        is("what date is 30 days after 5 march", VoiceCommand.Type.INFO, "more:plus:30:03-05", null);
        is("2 weeks before 15 august", VoiceCommand.Type.INFO, "more:plus:-14:08-15", null);
        is("10 days from now", VoiceCommand.Type.INFO, "more:plus:10:today", null);
        is("how many days since 5 march", VoiceCommand.Type.INFO, "more:since:03-05", null);
        assertNotEquals(VoiceCommand.Type.INFO, VoiceCommand.parse("days after 5 march").type);
        assertNull(MoreAnswers.parse("days after 5 march"));
        LocalDate today = LocalDate.of(2026, 12, 13);
        assertEquals("30 days after 5 March is Saturday, 4 April, Boss.", MoreAnswers.answer("more:plus:30:03-05", today));
        assertEquals("2 weeks before 15 August is Saturday, 1 August, Boss.", MoreAnswers.answer("more:plus:-14:08-15", today));
        assertEquals("10 days after today is Wednesday, 23 December, Boss.", MoreAnswers.answer("more:plus:10:today", today));
        assertEquals("45 days after 1 January 2025 is Saturday, 15 February 2025, Boss.", MoreAnswers.answer("more:plus:45:2025-01-01", today));
    }
}
