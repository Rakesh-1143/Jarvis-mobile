package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Bills, recharges and bank balance get a plain no with what to do instead; Jarvis never opens payment apps. */
public class BillsAndBalanceTest {
    private static String said(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type + "|" + c.target + "|" + c.message; }

    @Test public void billsAndRecharges() {
        for (String t : new String[]{"recharge my phone", "pay my electricity bill", "pay my bill", "recharge jio for 299", "pay rent", "pay my credit card bill"}) {
            assertEquals(t, "MONEY||bill", said(t));
        }
        assertEquals("MONEY||", said("send money"));
        assertEquals("MONEY|ravi|500", said("send 500 rupees to ravi"));
    }

    @Test public void balance() {
        assertEquals("MONEY||balance", said("check my bank balance"));
        assertEquals("MONEY||balance", said("bank balance"));
        assertEquals("BATTERY||", said("battery balance"));
    }

    @Test public void words() {
        assertTrue(Everyday.moneyWords("", "balance").contains("bank app"));
        assertTrue(Everyday.moneyWords("", "bill").contains("never pay bills"));
        assertEquals("Boss, I never send money. Open Google Pay, PhonePe or Paytm and pay ravi yourself.", Everyday.moneyWords("ravi", "500"));
    }
}
