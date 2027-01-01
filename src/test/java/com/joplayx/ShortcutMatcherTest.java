package com.joplayx;

import com.joplayx.client.input.ShortcutMatcher;
import org.junit.Test;

import java.util.*;

import static org.junit.Assert.*;

public class ShortcutMatcherTest {
    private static Map<String, List<String>> combos(Object... pairs) {
        var map = new LinkedHashMap<String, List<String>>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], List.of(((String) pairs[i + 1]).split("\\+")));
        return map;
    }

    @Test public void singleKeyFiresWhileWalkingAndSprinting() {
        assertEquals("start", ShortcutMatcher.match(combos("start", "j"), Set.of("w", "ctrl", "j"), "j"));
    }

    @Test public void comboNeedsEveryKey() {
        var c = combos("select", "ctrl+v+f3");
        assertNull(ShortcutMatcher.match(c, Set.of("ctrl", "v"), "v"));
        assertEquals("select", ShortcutMatcher.match(c, Set.of("ctrl", "v", "f3"), "f3"));
    }

    @Test public void comboWorksInAnyPressOrder() {
        var c = combos("select", "ctrl+v+f3");
        for (var last : List.of("ctrl", "v", "f3")) assertEquals("select", ShortcutMatcher.match(c, Set.of("ctrl", "v", "f3"), last));
    }

    @Test public void longestComboWinsOverItsParts() {
        var c = combos("short", "v", "long", "ctrl+v");
        assertEquals("long", ShortcutMatcher.match(c, Set.of("ctrl", "v"), "v"));
        assertEquals("short", ShortcutMatcher.match(c, Set.of("v"), "v"));
    }

    @Test public void unrelatedKeyDoesNotRepeatAHeldCombo() {
        assertNull(ShortcutMatcher.match(combos("select", "alt+v"), Set.of("alt", "v", "w"), "w"));
    }

    @Test public void clearedShortcutNeverFires() {
        var c = new LinkedHashMap<String, List<String>>();
        c.put("off", List.of());
        assertNull(ShortcutMatcher.match(c, Set.of("j"), "j"));
    }
}
