package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** "Call mom" must find "Amma ❤️"; "call raavi" must find "Ravi Kumar"; unknown names find no one. */
public class NameMatchTest {
    @Test public void findsPeopleTheWayTheyAreSpoken() {
        String[] book = {"Amma ❤️", "Nanna", "Ravi Kumar", "Ravi Teja Office", "Sita Akka", "Kiran Anna", "Priya (Wife)", "Suresh Bava", "Thammudu Raju",
                "Chinni Chelli", "Dr. Rao", "Lakshmi Aunty", "Venkat Uncle", "Mahesh Babu", "Rakesh", "Moulali", "Pizza Hut", "Office Reception", "Bhanu Prakash"};
        List<AppMatcher.App> people = new ArrayList<>();
        for (int i = 0; i < book.length; i++) people.add(new AppMatcher.App(book[i], "91987654320" + i));
        String[][] tests = {{"amma", "Amma ❤️"}, {"mom", "Amma ❤️"}, {"mother", "Amma ❤️"}, {"mummy", "Amma ❤️"}, {"my mom", "Amma ❤️"},
            {"nanna", "Nanna"}, {"dad", "Nanna"}, {"father", "Nanna"}, {"daddy", "Nanna"}, {"papa", "Nanna"},
            {"wife", "Priya (Wife)"}, {"my wife", "Priya (Wife)"}, {"priya", "Priya (Wife)"},
            {"akka", "Sita Akka"}, {"sister", "Sita Akka"}, {"anna", "Kiran Anna"}, {"brother", "Kiran Anna"}, {"thammudu", "Thammudu Raju"},
            {"chelli", "Chinni Chelli"}, {"bava", "Suresh Bava"}, {"doctor", "Dr. Rao"}, {"doctor rao", "Dr. Rao"},
            {"ravi", "Ravi Kumar"}, {"ravi kumar", "Ravi Kumar"}, {"ravi teja", "Ravi Teja Office"}, {"raavi", "Ravi Kumar"},
            {"kiran", "Kiran Anna"}, {"rakesh", "Rakesh"}, {"rakesh garu", "Rakesh"}, {"mahesh", "Mahesh Babu"}, {"bhanu", "Bhanu Prakash"},
            {"lakshmi aunty", "Lakshmi Aunty"}, {"venkat", "Venkat Uncle"}, {"mowlali", "Moulali"},
            {"uncle", "Venkat Uncle"}, {"aunty", "Lakshmi Aunty"}, {"office", "Office Reception"},
            {"nobody here", null}, {"john", null}};
        StringBuilder wrong = new StringBuilder();
        for (String[] t : tests) {
            AppMatcher.App m = AppMatcher.matchName(t[0], people);
            String got = m == null ? null : m.label;
            if (got == null ? t[1] != null : !got.equals(t[1])) wrong.append("\n  ").append(t[0]).append(" -> ").append(got);
        }
        assertEquals("wrong person:" + wrong, 0, wrong.length());
    }
}
