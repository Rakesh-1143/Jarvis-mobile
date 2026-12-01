package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class ListsTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "] [" + c.message + "]";
    }

    @Test public void understandsListSentences() {
        assertEquals("LIST_ADD [shopping] [milk | eggs | bread]", said("add milk, eggs and some bread to my shopping list"));
        assertEquals("LIST_ADD [shopping] [tomatoes]", said("put tomatoes on the grocery list"));
        assertEquals("LIST_ADD [to-do] [call the bank]", said("add call the bank to my to do list"));
        assertEquals("LIST_ADD [packing] [charger | towel]", said("add charger and towel to my packing list"));
        assertEquals("LIST_ADD [shopping] [onions]", said("add to my shopping list onions"));
        assertEquals("LIST_READ [shopping] []", said("what's on my shopping list"));
        assertEquals("LIST_READ [to-do] []", said("read my todo list"));
        assertEquals("LIST_READ [shopping] []", said("what do i need to buy"));
        assertEquals("LIST_REMOVE [shopping] [milk]", said("remove milk from my shopping list"));
        assertEquals("LIST_REMOVE [shopping] [eggs]", said("cross eggs off the grocery list"));
        assertEquals("LIST_REMOVE [] [call the bank]", said("mark call the bank as done"));
        assertEquals("LIST_CLEAR [shopping] []", said("clear my shopping list"));
        assertEquals("LIST_CLEAR [shopping] []", said("remove everything from my shopping list"));
        // Telugu-English
        assertEquals("LIST_ADD [shopping] [milk]", said("shopping list lo milk add cheyyi"));
        assertEquals("LIST_ADD [shopping] [tomatoes]", said("tomatoes ni shopping list lo pettu"));
        assertEquals("LIST_READ [shopping] []", said("shopping list chadhuvu"));
        // Not lists
        assertNotEquals(VoiceCommand.Type.LIST_ADD, VoiceCommand.parse("add this song to my play list").type);
        assertEquals(VoiceCommand.Type.EXPENSE_ADD, VoiceCommand.parse("add an expense of 200 for lunch").type);
        assertEquals(VoiceCommand.Type.NOTE, VoiceCommand.parse("take a note buy milk").type);
    }

    @Test public void addRemoveAndSpeak() {
        Map<String, List<String>> all = new LinkedHashMap<>();
        assertEquals(Arrays.asList("milk", "eggs"), Lists.add(all, "shopping", Lists.items("milk and eggs")));
        assertEquals(Arrays.asList("dozen bananas"), Lists.add(all, "shopping", Lists.items("Milk, a dozen bananas"))); // duplicate "Milk" skipped
        assertEquals("Boss, your shopping list has 3 items: milk, eggs and dozen bananas.", Lists.speak(all, "shopping"));
        assertEquals(Arrays.asList("shopping|dozen bananas"), Lists.remove(all, "", Lists.items("bananas")));
        assertEquals(Arrays.asList("shopping|milk", "shopping|eggs"), Lists.remove(all, "shopping", Lists.items("milk and eggs")));
        assertEquals(0, all.size()); // empty lists go away
        assertEquals("Boss, your to do list is empty. Say: add milk to my to do list.", Lists.speak(all, "to-do"));
    }

    @Test public void listNames() {
        assertEquals("shopping", Lists.canonical("Groceries"));
        assertEquals("to-do", Lists.canonical("to do"));
        assertEquals("packing", Lists.canonical("packing"));
        assertEquals("milk, eggs and bread", Lists.join(Arrays.asList("milk", "eggs", "bread")));
    }
}
