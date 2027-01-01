package com.joplayx;

import com.joplayx.client.util.FocusPicker;
import com.joplayx.client.util.FocusPicker.Seen;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class FocusPickerTest {
    private static final int NONE = FocusPicker.NONE;
    private static int pick(int locked, int current, Seen... seen) { return FocusPicker.pick(List.of(seen), locked, current, 4, 5, true); }
    private static Seen at(int id, double distance) { return new Seen(id, distance, 90); }

    @Test public void opensInsideTheOpenDistanceOnly() {
        assertEquals(1, pick(NONE, NONE, at(1, 3.9)));
        assertEquals(NONE, pick(NONE, NONE, at(1, 4.5)));
    }

    @Test public void staysOpenUntilTheCloseDistance() {
        assertEquals(1, pick(NONE, 1, at(1, 4.9)));
        assertEquals(NONE, pick(NONE, 1, at(1, 5.1)));
    }

    @Test public void nearestWinsWhenNobodyIsAimedAt() { assertEquals(2, pick(NONE, NONE, at(1, 3), at(2, 2))); }

    @Test public void aimBeatsNearest() { assertEquals(1, pick(NONE, 2, new Seen(1, 3.5, 4), new Seen(2, 1.5, 60))); }

    @Test public void aimIsIgnoredWhenTurnedOff() {
        assertEquals(2, FocusPicker.pick(List.of(new Seen(1, 3.5, 4), new Seen(2, 1.5, 60)), NONE, NONE, 4, 5, false));
    }

    @Test public void doesNotFlickerBetweenNeighbours() {
        assertEquals(1, pick(NONE, 1, at(1, 2.4), at(2, 2.2)));
        assertEquals(2, pick(NONE, 1, at(1, 3.2), at(2, 2.2)));
    }

    @Test public void doesNotFlickerWhenLookingBetweenTwo() {
        assertEquals(1, pick(NONE, 1, new Seen(1, 2, 8), new Seen(2, 2, 7)));
        assertEquals(2, pick(NONE, 1, new Seen(1, 2, 14), new Seen(2, 2, 2)));
    }

    @Test public void lockBeatsAimAndDistance() { assertEquals(3, pick(3, 1, new Seen(1, 1, 0), at(3, 3.9))); }

    @Test public void farLockLetsNearbyVillagersShow() { assertEquals(1, pick(3, NONE, at(1, 2), at(3, 9))); }

    @Test public void closeDistanceNeverDropsBelowOpen() {
        assertEquals(1, FocusPicker.pick(List.of(at(1, 4.2)), NONE, 1, 4, 2, true));
        assertEquals(NONE, FocusPicker.pick(List.of(at(1, 4.6)), NONE, 1, 4, 2, true));
    }
}
