package com.joplayx;

import com.joplayx.client.util.ToolRules;
import com.joplayx.client.util.ToolRules.Result;
import com.joplayx.client.util.ToolRules.Tool;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class ToolRulesTest {
    private static Tool axe(int slot, double speed, int left, int max) { return new Tool(slot, speed, true, left, max, false); }
    private static Tool locked(int slot, double speed, int left, int max) { return new Tool(slot, speed, true, left, max, true); }
    private static Tool hand(int slot) { return new Tool(slot, 1, true, 0, 0, false); }
    private static ToolRules.Choice any(boolean protect, int percent, Tool... tools) { return ToolRules.pick(List.of(tools), 0, false, protect, percent); }
    private static ToolRules.Choice lock(boolean protect, int percent, Tool... tools) { return ToolRules.pick(List.of(tools), 0, true, protect, percent); }
    private static void ok(int slot, ToolRules.Choice choice) { assertEquals(Result.OK, choice.result()); assertEquals(slot, choice.slot()); }

    @Test public void stopsAtTheChosenPercentage() {
        assertFalse(ToolRules.worn(13, 250, true, 5));
        assertTrue(ToolRules.worn(12, 250, true, 5));
        assertTrue(ToolRules.worn(780, 1561, true, 50));
    }

    @Test public void protectionNeverSpendsTheLastUse() {
        // One use left on a wooden axe is 1.7 percent, which is above a limit of 1 percent.
        assertTrue(ToolRules.worn(1, 59, true, 1));
        assertFalse(ToolRules.worn(2, 59, true, 1));
    }

    @Test public void withoutProtectionToolsAreUsedUntilTheyBreak() {
        ok(0, any(false, 50, axe(0, 6, 1, 250), hand(1)));
    }

    @Test public void unbreakableToolsNeverWear() { ok(0, any(true, 50, axe(0, 6, 0, 0))); }

    @Test public void fastestHotbarToolWinsWithoutALock() {
        ok(1, any(true, 5, axe(0, 6, 200, 250), axe(1, 8, 1500, 1561), axe(20, 9, 2000, 2031)));
    }

    @Test public void nextToolTakesOverWhenOneIsWorn() {
        ok(1, any(true, 5, axe(0, 8, 10, 1561), axe(1, 4, 131, 131)));
    }

    @Test public void stopsInsteadOfContinuingByHandWhenEveryToolIsWorn() {
        var choice = any(true, 5, axe(0, 8, 10, 1561), hand(1));
        assertEquals(Result.WORN, choice.result());
        assertEquals(0, choice.slot());
    }

    @Test public void worksByHandWhenNoToolIsCarried() { ok(0, any(true, 5, hand(0), hand(1))); }

    @Test public void handIsPreferredOverWearingAnUnrelatedItem() {
        ok(1, any(true, 5, new Tool(0, 1, true, 200, 250, false), hand(1)));
    }

    @Test public void refusesWhenTheDropWouldBeLost() {
        assertEquals(Result.NONE, any(false, 5, new Tool(0, 6, false, 200, 250, false), new Tool(1, 1, false, 0, 0, false)).result());
    }

    @Test public void onlyLockedToolsAreUsed() {
        ok(20, lock(true, 5, axe(0, 9, 2000, 2031), locked(20, 6, 200, 250)));
    }

    @Test public void severalLockedToolsAreUsedInTurn() {
        ok(0, lock(true, 5, locked(0, 6, 200, 250), locked(3, 6, 250, 250)));
        ok(3, lock(true, 5, locked(0, 6, 12, 250), locked(3, 6, 250, 250)));
    }

    @Test public void wornLockedToolStopsEvenWithAnotherAxeAround() {
        assertEquals(Result.WORN, lock(true, 5, locked(0, 6, 12, 250), axe(1, 9, 2000, 2031), hand(2)).result());
    }

    @Test public void missingLockedToolStops() {
        assertEquals(Result.LOCKED_MISSING, lock(false, 5, axe(1, 9, 2000, 2031), hand(2)).result());
    }
}
