package com.joplayx.client.util;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.config.RerollerConfig;
import com.joplayx.client.state.RerollState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Follows the one villager the player is dealing with. The nearby panel and the outline both use it. */
public final class NearbyVillagers {
    /** How far away a villager can be selected by looking at it. */
    public static final double SELECT_DISTANCE = 6;
    private static int focus = FocusPicker.NONE, preview = FocusPicker.NONE;
    private NearbyVillagers() {}

    public static int focusId() { return focus; }
    public static Villager focus(Minecraft mc) {
        return mc.level != null && mc.level.getEntity(focus) instanceof Villager v && v.isAlive() ? v : null;
    }
    /** Outlines this villager while a selection screen is open. */
    public static void preview(int id) { preview = id; }
    public static int previewId() { return preview; }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) { focus = preview = FocusPicker.NONE; return; }
        var cfg = RerollerConfig.get();
        var controller = VillagerRerollClient.CONTROLLER;
        int session = controller.targetEntityId();
        // During a run the villager loses its job every round. It must not drop out of focus then.
        if (session != FocusPicker.NONE && (controller.running() || controller.getState() == RerollState.FOUND
                && mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen)) { focus = session; return; }
        int locked = QuickSetup.selectedEntityId();
        double reach = FocusPicker.closeDistance(cfg.openDistance, cfg.closeDistance);
        var seen = new ArrayList<FocusPicker.Seen>();
        for (var v : around(mc, reach)) {
            if (!employed(v) && v.getId() != locked && v.getId() != session) continue;
            seen.add(new FocusPicker.Seen(v.getId(), mc.player.distanceTo(v), aimAngle(mc, v)));
        }
        focus = FocusPicker.pick(seen, locked, focus, cfg.openDistance, cfg.closeDistance, cfg.aimFirst);
    }

    /** Living adult villagers within the distance, nearest first. Nitwits never trade, so they are left out. */
    public static List<Villager> around(Minecraft mc, double distance) {
        return mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(distance + 1),
                        e -> e instanceof Villager v && v.isAlive() && !v.isBaby() && !QuickSetup.profession(v).equals("nitwit"))
                .stream().map(e -> (Villager) e).filter(v -> mc.player.distanceTo(v) <= distance)
                .sorted(Comparator.comparingDouble(v -> v.distanceToSqr(mc.player))).toList();
    }

    /** The villager being looked at, even when a trapdoor or a workstation covers part of it. */
    public static Villager aimed(Minecraft mc) {
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Villager v) return v;
        return around(mc, SELECT_DISTANCE).stream().filter(v -> aimAngle(mc, v) <= FocusPicker.AIM_ANGLE)
                .min(Comparator.comparingDouble(v -> aimAngle(mc, v))).orElse(null);
    }

    private static double aimAngle(Minecraft mc, Villager v) {
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == v) return 0;
        LocalPlayer player = mc.player;
        Vec3 look = player.getViewVector(1), eye = player.getEyePosition();
        double best = 180;
        for (double height : new double[]{0.4, 0.9, 1.3, 1.7}) {
            double cos = look.dot(v.position().add(0, height, 0).subtract(eye).normalize());
            best = Math.min(best, Math.toDegrees(Math.acos(Math.clamp(cos, -1.0, 1.0))));
        }
        return best;
    }

    public static boolean employed(Villager v) { return station(v) != null; }
    /** Null for villagers without a job. */
    public static Workstation station(Villager v) {
        String profession = QuickSetup.profession(v);
        for (var station : Workstation.values()) if (station.profession.equals(profession)) return station;
        return null;
    }
    public static String name(Villager v) {
        return employed(v) ? v.getVillagerData().profession().value().name().getString() : Text.str("nearby.unemployed");
    }
    public static Component distance(Minecraft mc, Villager v) {
        return Text.tr("nearby.distance", String.format(Locale.ROOT, "%.1f", mc.player.distanceTo(v)));
    }
}
