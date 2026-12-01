package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import org.junit.Test;

public class ExpensesTest {
    private static long at(int day, int hour) { // November 2026; the 30th is a Monday
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, Calendar.NOVEMBER, day, hour, 0, 0); return c.getTimeInMillis();
    }
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    @Test public void understandsSpendingSentences() {
        assertEquals("EXPENSE_ADD [200] [lunch]", said("I spent 200 on lunch"));
        assertEquals("EXPENSE_ADD [500] [petrol]", said("paid 500 rupees for petrol"));
        assertEquals("EXPENSE_ADD [150] [auto]", said("add an expense of rs 150 for auto"));
        assertEquals("EXPENSE_ADD [99.50] [coffee]", said("spent ₹99.50 on coffee"));
        assertEquals("EXPENSE_ADD [1200] [shoes]", said("i bought shoes for 1200"));
        assertEquals("EXPENSE_ADD [500] [petrol]", said("spent five hundred on petrol"));
        assertEquals("EXPENSE_ADD [2500] [rent share]", said("paid two thousand five hundred for rent share"));
        assertEquals("EXPENSE_ADD [200] [lunch]", said("lunch ki 200 kharchu"));
        assertEquals("EXPENSE_ADD [500] [petrol]", said("petrol ki 500 pettanu"));
        assertEquals("EXPENSE_TOTAL [week] []", said("how much did i spend this week"));
        assertEquals("EXPENSE_TOTAL [today] []", said("how much have i spent today"));
        assertEquals("EXPENSE_TOTAL [month] [food]", said("how much did i spend on food this month"));
        assertEquals("EXPENSE_TOTAL [month] [travel]", said("how much did i spend on petrol"));
        assertEquals("EXPENSE_TOTAL [today] []", said("my expenses today"));
        assertEquals("EXPENSE_TOTAL [today] []", said("ivvala entha kharchu ayyindi"));
        assertEquals("EXPENSE_UNDO [] []", said("delete the last expense"));
        // Not spending: unchanged.
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, VoiceCommand.parse("send message to ravi saying i paid 200 for lunch").type);
        assertEquals(VoiceCommand.Type.CALCULATE, VoiceCommand.parse("what is 200 plus 300").type);
    }

    @Test public void brainMappingIsChecked() {
        assertEquals("food", VoiceCommand.fromBrain("EXPENSE_TOTAL", "week", "food").message);
        assertNull(VoiceCommand.fromBrain("EXPENSE_ADD", "-5", "x"));
        assertNull(VoiceCommand.fromBrain("EXPENSE_ADD", "200", ""));
        assertNull(VoiceCommand.fromBrain("EXPENSE_TOTAL", "forever", ""));
    }

    @Test public void categoriesAndMoney() {
        assertEquals("food", Expenses.category("chicken biryani"));
        assertEquals("travel", Expenses.category("uber to office"));
        assertEquals("groceries", Expenses.category("milk and eggs"));
        assertEquals("bills", Expenses.category("mobile recharge"));
        assertEquals("other", Expenses.category("something"));
        assertEquals("1,250", Expenses.money(1250));
        assertEquals("12,50,000", Expenses.money(1250000));
        assertEquals("99.50", Expenses.money(99.5));
        assertEquals("200", Expenses.money(200));
    }

    @Test public void totalsByPeriod() {
        List<Expenses.Entry> log = new ArrayList<>();
        log.add(new Expenses.Entry(at(30, 9), 200, "lunch", "food"));       // Monday (this week, today)
        log.add(new Expenses.Entry(at(30, 18), 500, "petrol", "travel"));
        log.add(new Expenses.Entry(at(29, 12), 300, "movie", "fun"));        // Sunday (last week, yesterday)
        log.add(new Expenses.Entry(at(2, 12), 1000, "rent", "bills"));       // this month
        long now = at(30, 20);
        assertEquals(700, Expenses.total(log, "today", "", now), 0.001);
        assertEquals(300, Expenses.total(log, "yesterday", "", now), 0.001);
        assertEquals(700, Expenses.total(log, "week", "", now), 0.001);
        assertEquals(300, Expenses.total(log, "last week", "", now), 0.001);
        assertEquals(2000, Expenses.total(log, "month", "", now), 0.001);
        assertEquals(200, Expenses.total(log, "month", "food", now), 0.001);
        assertEquals("Boss, you spent 700 rupees today: travel 500, food 200.", Expenses.summary(log, "today", "", now));
        assertEquals("Boss, you spent 200 rupees on food this month.", Expenses.summary(log, "month", "food", now));
        assertEquals("Boss, you haven't logged any spending last month.", Expenses.summary(log, "last month", "", now));
    }
}
