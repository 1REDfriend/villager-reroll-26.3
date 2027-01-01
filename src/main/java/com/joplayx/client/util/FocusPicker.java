package com.joplayx.client.util;

import java.util.*;

/** Picks the one villager the panel and outline follow. No game types, so the rules can be tested alone. */
public final class FocusPicker {
    public static final int NONE = -1;
    /** Degrees from the crosshair that still count as looking at a villager. */
    public static final double AIM_ANGLE = 15;
    /** The current villager is kept unless another one is better by these margins. */
    private static final double AIM_MARGIN = 3, DISTANCE_MARGIN = 0.75, MIN_GAP = 0.5;

    /** @param aimAngle degrees between the view direction and the villager */
    public record Seen(int id, double distance, double aimAngle) {}
    private FocusPicker() {}

    /** The close distance is always a little beyond the open one, so the edge cannot flicker. */
    public static double closeDistance(double open, double close) { return Math.max(close, open + MIN_GAP); }

    /** Locked villager first, then the one looked at, then the nearest. */
    public static int pick(List<Seen> seen, int locked, int current, double open, double close, boolean aimFirst) {
        double limit = closeDistance(open, close);
        var usable = seen.stream().filter(s -> s.distance() <= (s.id() == current ? limit : open)).toList();
        if (usable.isEmpty()) return NONE;
        if (locked != NONE && usable.stream().anyMatch(s -> s.id() == locked)) return locked;
        var kept = usable.stream().filter(s -> s.id() == current).findFirst().orElse(null);
        if (aimFirst) {
            var aimed = usable.stream().min(Comparator.comparingDouble(Seen::aimAngle)).orElseThrow();
            if (aimed.aimAngle() <= AIM_ANGLE)
                return kept != null && kept.aimAngle() <= aimed.aimAngle() + AIM_MARGIN ? kept.id() : aimed.id();
        }
        var nearest = usable.stream().min(Comparator.comparingDouble(Seen::distance)).orElseThrow();
        return kept != null && kept.distance() <= nearest.distance() + DISTANCE_MARGIN ? kept.id() : nearest.id();
    }
}
