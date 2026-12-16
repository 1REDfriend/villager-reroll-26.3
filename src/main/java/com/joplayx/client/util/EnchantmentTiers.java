package com.joplayx.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;

/** Tier bounds taken from the loaded enchantment registry. 0 means "any level". */
public final class EnchantmentTiers {
    public record Range(int min, int max) {
        public Range {
            if (min < 1) min = 1;
            if (max < min) max = min;
        }
        public boolean single() { return min == max; }
    }

    private EnchantmentTiers() {}

    /** Registry min and max for this id, or null when the world registry is not available. */
    public static Range lookup(String enchantmentId) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || enchantmentId == null || enchantmentId.isBlank()) return null;
        var id = Identifier.tryParse(enchantmentId);
        if (id == null) return null;
        var holder = mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(id);
        if (holder.isEmpty()) return null;
        var enchantment = holder.get().value();
        return new Range(enchantment.getMinLevel(), enchantment.getMaxLevel());
    }

    /** New searches start at max tier. Without a registry, leave the caller on level 1. */
    public static int defaultTier(String enchantmentId) {
        var range = lookup(enchantmentId);
        return range == null ? 1 : range.max();
    }

    /** 0 stays "any". A positive tier is clamped into the registry range. A single-tier enchantment collapses to that only level. */
    public static int clamp(Range range, int tier) {
        if (tier <= 0) return 0;
        if (range == null) return tier;
        if (range.single()) return range.min();
        return Math.min(range.max(), Math.max(range.min(), tier));
    }

    /** Step stays inside the registry range. From "any" (0), plus moves to min and minus stays unspecified. */
    public static int step(Range range, int current, int delta) {
        if (range == null) return Math.max(0, current + delta);
        if (range.single()) return range.min();
        if (current <= 0) return delta < 0 ? 0 : range.min();
        return Math.min(range.max(), Math.max(range.min(), current + delta));
    }
}
