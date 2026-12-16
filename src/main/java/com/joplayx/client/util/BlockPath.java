package com.joplayx.client.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Predicate;

/**
 * Short walk between two marked blocks. Goes around a solid block instead of
 * walking into it. The saved spot is the center of the block the player stood in.
 */
public final class BlockPath {
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private BlockPath() {}

    /** Center of the block's floor. This is the mark the player returns to. */
    public static Vec3 center(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    public static BlockPos feetBlock(Vec3 feet) {
        return BlockPos.containing(feet);
    }

    /**
     * Blocks from {@code start} through {@code goal}, including both.
     * Empty when no standable route exists inside {@code radius}.
     * {@code standable} is the feet block: air at the feet and head, floor below.
     */
    public static List<BlockPos> find(BlockPos start, BlockPos goal, Predicate<BlockPos> standable, int radius) {
        if (start.equals(goal)) return List.of(goal);
        Map<BlockPos, BlockPos> prev = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        prev.put(start, null);
        queue.add(start);
        int seen = 0;
        while (!queue.isEmpty() && seen++ < 1024) {
            BlockPos cur = queue.removeFirst();
            if (manhattan(cur, start) > radius) continue;
            for (int[] dir : DIRECTIONS) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = cur.offset(dir[0], dy, dir[1]);
                    if (prev.containsKey(next) || manhattan(next, start) > radius || !standable.test(next)) continue;
                    prev.put(next, cur);
                    if (next.equals(goal)) return rebuild(prev, next);
                    queue.add(next);
                }
            }
        }
        return List.of();
    }

    private static int manhattan(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getZ() - b.getZ());
    }

    private static List<BlockPos> rebuild(Map<BlockPos, BlockPos> prev, BlockPos goal) {
        var path = new ArrayList<BlockPos>();
        for (BlockPos pos = goal; pos != null; pos = prev.get(pos)) path.add(pos);
        Collections.reverse(path);
        return path;
    }
}
