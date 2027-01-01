package com.joplayx.client.input;

import java.util.*;

/** Decides which shortcut a key press completes. Keys are plain names, so this can be tested without the game. */
public final class ShortcutMatcher {
    private ShortcutMatcher() {}

    /**
     * The shortcut completed by pressing {@code last}, or null. Other held keys (walking, sprinting) are
     * allowed, and the combination with the most keys wins, so V does not also fire on Ctrl + V.
     */
    public static String match(Map<String, List<String>> combos, Set<String> pressed, String last) {
        String best = null;
        int size = 0;
        for (var entry : combos.entrySet()) {
            var keys = entry.getValue();
            if (keys.size() > size && keys.contains(last) && pressed.containsAll(keys)) {
                best = entry.getKey();
                size = keys.size();
            }
        }
        return best;
    }
}
