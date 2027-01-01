package com.joplayx.client.util;

import java.util.Comparator;
import java.util.List;

/** Decides which tool breaks the workstation. No game types, so the rules can be tested alone. */
public final class ToolRules {
    public static final int MIN_PERCENT = 1, MAX_PERCENT = 50;
    private static final int HOTBAR = 9;
    private ToolRules() {}

    public enum Result { OK, WORN, LOCKED_MISSING, NONE }
    /**
     * One inventory slot, empty ones included.
     * @param speed above 1 when the item is the right kind of tool for the block
     * @param drops whether the block drops when broken with it
     * @param left  uses left; ignored when max is 0
     * @param max   full durability, or 0 for anything that never wears
     */
    public record Tool(int slot, double speed, boolean drops, int left, int max, boolean locked) {}
    /** With WORN, the slot is the worn tool that has the most left. */
    public record Choice(Result result, int slot) {}

    /** True when the tool has reached the limit. Protection also never spends the last use. */
    public static boolean worn(int left, int max, boolean protect, int percent) {
        return protect && max > 0 && (left <= 1 || left * 100L <= (long) percent * max);
    }

    /** @param lockApplies whether the player locked a tool of the kind this block needs */
    public static Choice pick(List<Tool> tools, int current, boolean lockApplies, boolean protect, int percent) {
        var suited = tools.stream().filter(t -> t.speed() > 1 && t.drops() && (lockApplies ? t.locked() : t.slot() < HOTBAR)).toList();
        if (lockApplies && suited.isEmpty()) return new Choice(Result.LOCKED_MISSING, -1);
        var best = suited.stream().filter(t -> !worn(t.left(), t.max(), protect, percent))
                .min(Comparator.comparingDouble((Tool t) -> -t.speed()).thenComparing(t -> t.slot() != current).thenComparingInt(Tool::slot));
        if (best.isPresent()) return new Choice(Result.OK, best.get().slot());
        // Carrying only worn tools means stop. Carrying none at all means the player wants to use their hand.
        if (!suited.isEmpty()) return new Choice(Result.WORN,
                suited.stream().max(Comparator.comparingDouble(t -> (double) t.left() / t.max())).orElseThrow().slot());
        return tools.stream().filter(t -> t.slot() < HOTBAR && t.drops() && !worn(t.left(), t.max(), protect, percent))
                .min(Comparator.comparing((Tool t) -> t.max() > 0).thenComparing(t -> t.slot() != current).thenComparingInt(Tool::slot))
                .map(t -> new Choice(Result.OK, t.slot())).orElse(new Choice(Result.NONE, -1));
    }
}
