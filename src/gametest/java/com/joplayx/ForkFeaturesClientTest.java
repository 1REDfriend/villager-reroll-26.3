package com.joplayx;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.config.*;
import com.joplayx.client.state.RerollState;
import com.joplayx.client.util.HotbarUtil;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Features this fork adds on top of upstream: inventory placement, drop pickup walk, outline, list screen. */
public class ForkFeaturesClientTest implements FabricClientGameTest {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    @Override public void runTest(ClientGameTestContext context) {
        // List screen: empty state, then every status colour.
        context.runOnClient(mc -> { RerollerConfig.get().targets.clear(); RerollerConfig.get().workstation = "lectern"; });
        context.setScreen(() -> new EnchantTargetListScreen(new TitleScreen()));
        context.waitTicks(2);
        context.takeScreenshot("fork-list-empty");

        try (var world = context.worldBuilder().adjustSettings(c -> c.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
            var pos = context.computeOnClient(mc -> mc.player.blockPosition().east());
            var villager = world.getServer().computeOnServer(server -> {
                var level = world.getConnection().getServerLevel();
                var v = new Villager(EntityTypes.VILLAGER, level);
                v.snapTo(world.getConnection().getServerPlayer().position().add(2, 0, 0));
                v.setNoAi(true);
                level.addFreshEntity(v);
                return v;
            });
            world.getConnection().waitForClientboundEntityUpdates(EntityTypes.VILLAGER);

            context.runOnClient(mc -> {
                var cfg = RerollerConfig.get();
                cfg.targets.clear();
                cfg.targets.add(new RerollerConfig.EnchantTarget("minecraft:mending", 1, 20));
                var found = new RerollerConfig.EnchantTarget("minecraft:thorns", 3, 21);
                found.record(11, 1, 3, 1, "Thorns III"); cfg.targets.add(found);
                var acquired = new RerollerConfig.EnchantTarget("minecraft:unbreaking", 3, 30);
                acquired.status = SearchTarget.Status.ACQUIRED; cfg.targets.add(acquired);
                var item = new RerollerConfig.EnchantTarget(); item.kind = SearchTarget.Kind.ITEM;
                item.itemId = "minecraft:glass"; item.minQuantity = 4; item.maxEmeraldCost = 5; item.status = SearchTarget.Status.IGNORED;
                cfg.targets.add(item);
            });
            context.setScreen(() -> new EnchantTargetListScreen(null));
            context.waitTicks(2);
            context.takeScreenshot("fork-list-statuses");
            context.setScreen(() -> null);

            // 1. A workstation kept only in the main inventory is swapped into the hotbar and placed.
            context.runOnClient(mc -> {
                var cfg = RerollerConfig.get();
                cfg.targets.clear();
                cfg.targets.add(new RerollerConfig.EnchantTarget("minecraft:mending", 1, 20));
                cfg.workstation = "lectern"; cfg.setLecternPos(pos); cfg.autoPickup = true; cfg.highlightVillager = true;
            });
            world.getServer().runOnServer(server -> {
                var inv = world.getConnection().getServerPlayer().getInventory();
                inv.clearContent();
                inv.setItem(9, new ItemStack(Items.STONE, 64)); // fill the hotbar so the swap has to choose a slot
                for (int i = 0; i < 9; i++) inv.setItem(i, new ItemStack(Items.DIRT, 1));
                inv.setItem(20, new ItemStack(Items.LECTERN, 2));
            });
            context.waitFor(mc -> HotbarUtil.find(mc.player, Items.LECTERN) == HotbarUtil.Location.INVENTORY);
            context.runOnClient(mc -> VillagerRerollClient.CONTROLLER.newSession(mc));
            context.waitFor(mc -> mc.level.getBlockState(pos).is(Blocks.LECTERN), 200);
            context.runOnClient(mc -> {
                check(VillagerRerollClient.CONTROLLER.highlightedEntityId() == villager.getId(), "active villager is outlined");
                check(mc.shouldEntityAppearGlowing(mc.level.getEntity(villager.getId())), "outline mixin reports glow");
                VillagerRerollClient.CONTROLLER.emergencyStop(mc);
            });

            // 2. A workstation lying out of pickup range is fetched, then the player returns and places it.
            var home = context.computeOnClient(mc -> mc.player.position());
            world.getServer().runOnServer(server -> {
                var level = world.getConnection().getServerLevel();
                level.removeBlock(pos, false);
                world.getConnection().getServerPlayer().getInventory().clearContent();
                var drop = new ItemEntity(level, home.x + 4.5, home.y, home.z + 0.0, new ItemStack(Items.LECTERN));
                drop.setDeltaMovement(0, 0, 0); drop.setNoPickUpDelay();
                level.addFreshEntity(drop);
            });
            context.waitFor(mc -> mc.level.getBlockState(pos).isAir() && HotbarUtil.count(mc.player, Items.LECTERN) == 0);
            context.waitTicks(10);
            context.runOnClient(mc -> VillagerRerollClient.CONTROLLER.resume(mc));
            context.waitFor(mc -> VillagerRerollClient.CONTROLLER.getState() == RerollState.WALK_TO_ITEM, 200);
            context.waitTicks(8);
            context.takeScreenshot("fork-walking-to-drop");
            context.waitFor(mc -> mc.level.getBlockState(pos).is(Blocks.LECTERN), 600);
            context.runOnClient(mc -> {
                var c = VillagerRerollClient.CONTROLLER;
                check(mc.player.position().distanceTo(home) < 0.6, "player walked back to the starting spot");
                check(!mc.options.keyUp.isDown() && !mc.options.keyShift.isDown() && !mc.options.keyLeft.isDown() && !mc.options.keyRight.isDown(), "movement keys released after the walk");
                c.emergencyStop(mc);
            });

            // 3. With auto pickup off, the reroller pauses and says why instead of walking.
            world.getServer().runOnServer(server -> {
                var level = world.getConnection().getServerLevel();
                level.removeBlock(pos, false);
                world.getConnection().getServerPlayer().getInventory().clearContent();
                var drop = new ItemEntity(level, home.x + 4.5, home.y, home.z, new ItemStack(Items.LECTERN));
                drop.setDeltaMovement(0, 0, 0);
                level.addFreshEntity(drop);
            });
            context.waitFor(mc -> mc.level.getBlockState(pos).isAir() && HotbarUtil.count(mc.player, Items.LECTERN) == 0);
            context.waitTicks(10);
            context.runOnClient(mc -> { RerollerConfig.get().autoPickup = false; VillagerRerollClient.CONTROLLER.resume(mc); });
            context.waitFor(mc -> VillagerRerollClient.CONTROLLER.getState() == RerollState.PAUSED, 200);
            context.runOnClient(mc -> {
                String expected = com.joplayx.client.util.Text.str("pickup.out_of_range", Blocks.LECTERN.getName());
                check(VillagerRerollClient.CONTROLLER.getStatusMessage().equals(expected), "pause explains the drop is out of range");
            });

            // 4. With auto pickup off, standing in the workstation's cell pauses too. The mod must not move the player.
            var standing = context.computeOnClient(mc -> mc.player.position());
            world.getServer().runOnServer(server -> {
                var inv = world.getConnection().getServerPlayer().getInventory();
                inv.clearContent();
                inv.setItem(0, new ItemStack(Items.LECTERN));
            });
            context.waitFor(mc -> HotbarUtil.find(mc.player, Items.LECTERN) == HotbarUtil.Location.HOTBAR);
            context.runOnClient(mc -> {
                RerollerConfig.get().setLecternPos(mc.player.blockPosition());
                VillagerRerollClient.CONTROLLER.resume(mc);
            });
            context.waitFor(mc -> VillagerRerollClient.CONTROLLER.getState() == RerollState.PAUSED, 200);
            context.runOnClient(mc -> {
                String expected = com.joplayx.client.util.Text.str("pickup.standing_in_way", Blocks.LECTERN.getName());
                check(VillagerRerollClient.CONTROLLER.getStatusMessage().equals(expected), "pause explains the player is in the way");
                check(mc.player.position().distanceTo(standing) < 0.05, "player is not moved with auto pickup off");
                RerollerConfig.get().autoPickup = true;
            });
        }
    }
}
