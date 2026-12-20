package com.growthos.jarvis;

import static org.junit.Assert.*;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

public class AgentQueueTest {
    private static JSONObject j(String s) {
        try { return new JSONObject(s); } catch (Exception e) { throw new AssertionError(e); }
    }

    @Test public void plainStepsCanBePlannedAhead() {
        List<JSONObject> p = AgentQueue.planned(j("{\"action\":\"tap\",\"id\":3,\"then\":[{\"action\":\"type\",\"id\":3,\"text\":\"shoes\",\"enter\":true}]}"));
        assertEquals(1, p.size());
        assertEquals("type", p.get(0).optString("action"));
    }

    @Test public void atMostTwoExtraSteps() {
        assertEquals(2, AgentQueue.planned(j("{\"action\":\"tap\",\"id\":1,\"then\":[{\"action\":\"tap\",\"id\":2},{\"action\":\"tap\",\"id\":3},{\"action\":\"tap\",\"id\":4}]}")).size());
    }

    @Test public void sensitiveOrOtherStepsAreNeverPlanned() {
        // The plan stops at a sensitive step, and nothing after it runs.
        assertEquals(0, AgentQueue.planned(j("{\"action\":\"tap\",\"id\":1,\"then\":[{\"action\":\"tap\",\"id\":2,\"sensitive\":true},{\"action\":\"tap\",\"id\":3}]}")).size());
        assertEquals(0, AgentQueue.planned(j("{\"action\":\"tap\",\"id\":1,\"then\":[{\"action\":\"done\",\"say\":\"ok\"}]}")).size());
        assertEquals(0, AgentQueue.planned(j("{\"action\":\"tap\",\"id\":1,\"then\":[{\"action\":\"open_app\",\"text\":\"x\"}]}")).size());
        // Nothing is planned after a sensitive first step or an ask.
        assertEquals(0, AgentQueue.planned(j("{\"action\":\"tap\",\"id\":1,\"sensitive\":true,\"then\":[{\"action\":\"tap\",\"id\":2}]}")).size());
        assertEquals(0, AgentQueue.planned(j("{\"action\":\"ask\",\"say\":\"which?\",\"then\":[{\"action\":\"tap\",\"id\":2}]}")).size());
        assertEquals(0, AgentQueue.planned(j("{\"action\":\"tap\",\"id\":1}")).size());
        assertEquals(0, AgentQueue.planned(null).size());
    }

    @Test public void aPlannedTapOnASendButtonGetsAFreshLook() {
        assertFalse(AgentQueue.mayRun(j("{\"action\":\"tap\",\"id\":5}"), "Send"));
        assertFalse(AgentQueue.mayRun(j("{\"action\":\"tap\",\"id\":5}"), "Pay now"));
        assertTrue(AgentQueue.mayRun(j("{\"action\":\"tap\",\"id\":5}"), "Search"));
    }

    @Test public void thePlanStopsWhenAStepMisses() {
        assertTrue(AgentQueue.lastStepOk("Tapped [3] \"Search\""));
        assertFalse(AgentQueue.lastStepOk("Tapped [3] \"Search\" (failed)"));
        assertFalse(AgentQueue.lastStepOk(StepCheck.NO_CHANGE));
        assertFalse(AgentQueue.lastStepOk("[3] \"Search\" moved or changed before the tap, so I did not tap it; look again"));
        assertFalse(AgentQueue.lastStepOk("type: no text box on screen"));
    }
}
