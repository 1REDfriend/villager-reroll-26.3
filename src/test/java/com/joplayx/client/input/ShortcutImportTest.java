package com.joplayx.client.input;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class ShortcutImportTest {
    @Test public void defaultsAndTheCollidingLAreNotCarriedOver() {
        assertTrue(Shortcuts.importFromControls(List.of(
                "key_key.villager-reroll.start_stop:key.keyboard.j",
                "key_key.villager-reroll.set_position:key.keyboard.l",
                "key_key.villager-reroll.open_config:key.keyboard.unknown",
                "key_key.advancements:key.keyboard.l")).isEmpty());
    }

    @Test public void labelsStayReadableOnOtherKeyboardLayouts() {
        assertEquals("J", Shortcuts.keyText("key.keyboard.j", "\u0e48")); // Thai mai ek
        assertEquals("N", Shortcuts.keyText("key.keyboard.n", "\u0442")); // Russian te
        assertEquals("A", Shortcuts.keyText("key.keyboard.q", "a"));       // French layout
        assertEquals("Left Alt", Shortcuts.keyText("key.keyboard.left.alt", "Left Alt"));
    }

    @Test public void changedKeysAreKept() {
        assertEquals(Map.of("start_stop", List.of("key.keyboard.p"), "select_villager", List.of("key.mouse.4")),
                Shortcuts.importFromControls(List.of(
                        "key_key.villager-reroll.start_stop:key.keyboard.p",
                        "key_key.villager-reroll.set_position:key.mouse.4")));
    }
}
