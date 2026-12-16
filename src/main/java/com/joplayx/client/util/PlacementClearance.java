package com.joplayx.client.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Keeps the player body out of the block cell a workstation is placed in. */
public final class PlacementClearance {
    private PlacementClearance() {}

    public static boolean blocks(AABB body, BlockPos pos) {
        return body.intersects(new AABB(pos));
    }

    /** Moves a body so its feet sit at the given point, keeping its size. */
    public static AABB atFeet(AABB body, Vec3 feet) {
        double dx = feet.x - (body.minX + body.maxX) / 2.0;
        double dy = feet.y - body.minY;
        double dz = feet.z - (body.minZ + body.maxZ) / 2.0;
        return body.move(dx, dy, dz);
    }

    /**
     * A feet position further from the cell along the current stance, or toward
     * {@code prefer} when the body is centered on the cell. {@code extra} inflates
     * the cell so a short stop still leaves the body clear.
     */
    public static Vec3 retreat(AABB body, BlockPos pos, Vec3 prefer, double extra) {
        double halfX = (body.maxX - body.minX) / 2.0;
        double halfZ = (body.maxZ - body.minZ) / 2.0;
        double feetY = body.minY;
        double height = body.maxY - body.minY;
        double cx = (body.minX + body.maxX) / 2.0;
        double cz = (body.minZ + body.maxZ) / 2.0;
        double bcx = pos.getX() + 0.5;
        double bcz = pos.getZ() + 0.5;
        double dx = cx - bcx;
        double dz = cz - bcz;
        if (dx * dx + dz * dz < 1.0e-6) {
            if (prefer != null) { dx = prefer.x - bcx; dz = prefer.z - bcz; }
            if (dx * dx + dz * dz < 1.0e-6) { dx = 0; dz = 1; }
        }
        double len = Math.sqrt(dx * dx + dz * dz);
        dx /= len;
        dz /= len;
        AABB reserved = new AABB(pos).inflate(Math.max(0, extra));
        for (double dist = 0.4; dist <= 3.0; dist += 0.1) {
            double x = bcx + dx * dist;
            double z = bcz + dz * dist;
            AABB moved = new AABB(x - halfX, feetY, z - halfZ, x + halfX, feetY + height, z + halfZ);
            if (!moved.intersects(reserved)) return new Vec3(x, feetY, z);
        }
        return new Vec3(bcx + dx * 3.0, feetY, bcz + dz * 3.0);
    }
}
