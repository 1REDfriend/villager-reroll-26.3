package com.joplayx;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.config.*;
import com.joplayx.client.hud.RerollerHud;
import com.joplayx.client.input.*;
import com.joplayx.client.state.RerollState;
import com.joplayx.client.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * A real trading hall: three librarians in one-block wooden cells side by side, each with a lectern
 * in front and a trapdoor above it. Villagers keep their AI, so taking and losing the job is real.
 */
public class TradingHallClientTest implements FabricClientGameTest {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static final int[] CELLS = {-2, 0, 2};
    private BlockPos base;
    private final List<Integer> ids = new ArrayList<>();

    private BlockPos lectern(int cell) { return base.offset(CELLS[cell], 0, 2); }

    private void stand(ClientGameTestContext context, TestSingleplayerContext world, double x, double z, int lookAt) {
        world.getServer().runOnServer(server -> world.getConnection().getServerPlayer()
                .teleportTo(base.getX() + 0.5 + x, base.getY(), base.getZ() + 0.5 + z));
        context.waitTicks(4);
        look(context, lookAt);
    }
    private void look(ClientGameTestContext context, int cell) {
        context.runOnClient(mc -> {
            var eye = mc.player.getEyePosition();
            // -1 looks away from the hall
            var to = cell < 0 ? eye.add(0, 0, -5) : Vec3.atBottomCenterOf(base.offset(CELLS[cell], 0, 3)).add(0, 1.5, 0);
            var d = to.subtract(eye);
            mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
        });
        context.waitTicks(3);
    }
    private static void press(ClientGameTestContext context, int... keys) {
        for (int key : keys) { context.getInput().holdKey(key); context.waitTick(); }
        for (int key : keys) { context.getInput().releaseKey(key); context.waitTick(); }
        context.waitTicks(2);
    }
    private static String panel(Minecraft mc) { return String.join("\n", RerollerHud.lines(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), false)); }

    private void build(TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var level = world.getConnection().getServerLevel();
            var wood = Blocks.OAK_PLANKS.defaultBlockState();
            for (int x = -3; x <= 3; x++) for (int y = 0; y <= 2; y++) for (int z = 2; z <= 4; z++) level.setBlockAndUpdate(base.offset(x, y, z), wood);
            for (int x : CELLS) {
                for (int y = 0; y <= 1; y++) level.setBlockAndUpdate(base.offset(x, y, 3), Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(base.offset(x, 0, 2), Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(base.offset(x, 1, 2), Blocks.OAK_TRAPDOOR.defaultBlockState()
                        .setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, Direction.NORTH));
                var v = new Villager(EntityTypes.VILLAGER, level);
                v.snapTo(Vec3.atBottomCenterOf(base.offset(x, 0, 3)));
                level.addFreshEntity(v);
                ids.add(v.getId());
            }
        });
    }

    @Override public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(960, 720);
        context.runOnClient(mc -> {
            mc.options.guiScale().set(2); mc.resizeGui();
            QuickSetup.clear();
            var cfg = RerollerConfig.get();
            cfg.targets.clear(); cfg.shortcuts.clear(); cfg.clearLecternPos();
            cfg.workstation = "lectern"; cfg.autoPanel = cfg.autoOutline = cfg.aimFirst = cfg.highlightVillager = cfg.autoPickup = true;
            cfg.protectTools = true; cfg.toolLimitPercent = 5; cfg.lockedTools.clear();
            cfg.openDistance = 4; cfg.closeDistance = 5; cfg.hudDetails = false; cfg.hudEnabled = true;
            // One emerald is below any real book price, so the run never ends by itself.
            cfg.targets.add(new RerollerConfig.EnchantTarget("minecraft:mending", 1, 1));
        });
        try (var world = context.worldBuilder().adjustSettings(s -> s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
            base = context.computeOnClient(mc -> mc.player.blockPosition());
            world.getServer().runCommand("time set day");
            build(world);
            stand(context, world, 0, -6, 1);
            context.waitFor(mc -> ids.stream().allMatch(id -> mc.level.getEntity(id) instanceof Villager v && NearbyVillagers.employed(v)), 600);

            proximity(context, world);
            neighbours(context, world);
            shortcuts(context, world);
            screens(context);
            realReroll(context, world);
            tools(context, world);
        }
        // Mod Menu opens the settings from the main menu, where no item stacks exist yet.
        context.setScreen(() -> new ToolsScreen(new TitleScreen()));
        context.waitTicks(2);
        context.takeScreenshot("ui-tools-main-menu");
        context.runOnClient(mc -> { RerollerConfig.get().lockedTools.clear(); RerollerConfig.get().protectTools = true; });
        context.runOnClient(mc -> { QuickSetup.clear(); RerollerConfig.get().targets.clear(); RerollerConfig.get().shortcuts.clear(); RerollerConfig.save(); });
        context.setScreen(TitleScreen::new);
    }

    /** Opens within 4 blocks, stays until 5, closes after that. */
    private void proximity(ClientGameTestContext context, TestSingleplayerContext world) {
        context.runOnClient(mc -> {
            check(NearbyVillagers.focusId() == FocusPicker.NONE, "far away: panel closed");
            check(VillagerRerollClient.CONTROLLER.highlightedEntityId() == FocusPicker.NONE, "far away: no outline");
        });
        context.takeScreenshot("hall-1-far");
        stand(context, world, 0, -0.5, 1);
        context.runOnClient(mc -> {
            check(NearbyVillagers.focusId() == ids.get(1), "within 4 blocks the panel opens for the villager in view");
            check(mc.shouldEntityAppearGlowing(mc.level.getEntity(ids.get(1))), "it is outlined");
            check(!mc.shouldEntityAppearGlowing(mc.level.getEntity(ids.get(0))) && !mc.shouldEntityAppearGlowing(mc.level.getEntity(ids.get(2))), "its neighbours are not");
            check(panel(mc).contains("Librarian") && panel(mc).contains("Ready"), "panel says who it is and that it can start: " + panel(mc));
        });
        context.takeScreenshot("hall-2-near");
        stand(context, world, 0, -1.6, 1);
        context.runOnClient(mc -> check(NearbyVillagers.focusId() == ids.get(1), "between 4 and 5 blocks it stays open"));
        stand(context, world, 0, -2.3, 1);
        context.runOnClient(mc -> check(NearbyVillagers.focusId() == FocusPicker.NONE, "past 5 blocks it closes"));
        stand(context, world, 0, -1.6, 1);
        context.runOnClient(mc -> check(NearbyVillagers.focusId() == FocusPicker.NONE, "and it does not reopen before 4 blocks"));
        stand(context, world, 0, 0.6, 1);
        context.runOnClient(mc -> {
            RerollerConfig.get().autoOutline = false;
            check(VillagerRerollClient.CONTROLLER.highlightedEntityId() == FocusPicker.NONE, "automatic outline can be turned off");
            RerollerConfig.get().autoOutline = true;
        });
    }

    /** Three librarians two blocks apart. */
    private void neighbours(ClientGameTestContext context, TestSingleplayerContext world) {
        for (int cell : new int[]{0, 1, 2, 1}) {
            look(context, cell);
            context.runOnClient(mc -> check(NearbyVillagers.focusId() == ids.get(cell), "looking at cell " + cell + " selects its villager"));
        }
        look(context, -1);
        var seen = new HashSet<Integer>();
        for (int i = 0; i < 40; i++) { seen.add(context.computeOnClient(mc -> NearbyVillagers.focusId())); context.waitTick(); }
        check(seen.size() == 1, "the choice does not jump around while standing still: " + seen);

        // Starting beside another villager uses that villager's own lectern.
        look(context, 2);
        context.runOnClient(mc -> {
            RerollerConfig.get().setLecternPos(lectern(0));
            VillagerRerollClient.CONTROLLER.resume(mc);
            check(VillagerRerollClient.CONTROLLER.targetEntityId() == ids.get(2), "starts on the villager in view");
            check(lectern(2).equals(RerollerConfig.get().lecternPos()), "with its own lectern, not the one saved for its neighbour");
            VillagerRerollClient.CONTROLLER.emergencyStop(mc);
        });
    }

    private void shortcuts(ClientGameTestContext context, TestSingleplayerContext world) {
        look(context, 1);
        press(context, InputConstants.KEY_LALT, InputConstants.KEY_V);
        context.runOnClient(mc -> {
            check(QuickSetup.selectedEntityId() == ids.get(1), "Alt + V locks the villager in view");
            check(lectern(1).equals(RerollerConfig.get().lecternPos()), "and finds its lectern without asking");
            check(mc.gui.screen() == null, "without opening a screen");
        });
        look(context, 0);
        context.runOnClient(mc -> {
            check(NearbyVillagers.focusId() == ids.get(1), "a lock holds while looking at a neighbour");
            check(panel(mc).contains("Locked"), "the panel shows the lock");
        });
        context.takeScreenshot("hall-3-locked");
        look(context, 1);
        press(context, InputConstants.KEY_LALT, InputConstants.KEY_V);
        context.runOnClient(mc -> check(!QuickSetup.hasSelection(), "pressing it again unlocks"));

        // Record Ctrl + V + F3 on the shortcut screen, then use it in the world.
        context.setScreen(() -> new ShortcutsScreen(null));
        context.waitTicks(2);
        context.takeScreenshot("ui-shortcuts");
        context.clickScreenButton(context.computeOnClient(mc -> Shortcuts.label(Shortcut.SELECT_VILLAGER)));
        context.waitTicks(2);
        press(context, InputConstants.KEY_LCONTROL, InputConstants.KEY_V, InputConstants.KEY_F3);
        context.runOnClient(mc -> check(Shortcuts.keys(Shortcut.SELECT_VILLAGER).equals(List.of("key.keyboard.left.control", "key.keyboard.v", "key.keyboard.f3")),
                "three keys are recorded: " + Shortcuts.keys(Shortcut.SELECT_VILLAGER)));
        context.runOnClient(mc -> check(!mc.debugEntries.isOverlayVisible(), "recording F3 does not open the F3 screen"));
        context.takeScreenshot("ui-shortcuts-recorded");
        context.setScreen(() -> null);
        context.waitTicks(2);
        press(context, InputConstants.KEY_LCONTROL, InputConstants.KEY_V, InputConstants.KEY_F3);
        context.runOnClient(mc -> {
            check(QuickSetup.selectedEntityId() == ids.get(1), "Ctrl + V + F3 locks the villager");
            check(!mc.debugEntries.isOverlayVisible(), "the F3 screen does not open");
        });
        press(context, InputConstants.KEY_F3, InputConstants.KEY_LCONTROL, InputConstants.KEY_V);
        context.runOnClient(mc -> {
            check(!QuickSetup.hasSelection(), "the same keys work in any order");
            check(!mc.debugEntries.isOverlayVisible(), "also when F3 is pressed first");
        });
        press(context, InputConstants.KEY_F3);
        context.runOnClient(mc -> check(mc.debugEntries.isOverlayVisible(), "F3 alone still opens the F3 screen"));
        press(context, InputConstants.KEY_F3);
        context.runOnClient(mc -> {
            check(!mc.debugEntries.isOverlayVisible(), "and closes it");
            RerollerConfig.load();
            check(Shortcuts.keys(Shortcut.SELECT_VILLAGER).size() == 3, "the shortcut survives a restart");
            Shortcuts.set(Shortcut.START_STOP, List.of("key.keyboard.l"));
            check(!Shortcuts.conflicts(mc, Shortcut.START_STOP).isEmpty(), "a key Minecraft uses is reported");
        });
        context.setScreen(() -> new ShortcutsScreen(null));
        context.waitTicks(2);
        context.takeScreenshot("ui-shortcuts-conflict");
        context.setScreen(() -> null);
        context.runOnClient(mc -> { Shortcuts.set(Shortcut.START_STOP, Shortcut.START_STOP.defaults); Shortcuts.set(Shortcut.SELECT_VILLAGER, Shortcut.SELECT_VILLAGER.defaults); QuickSetup.clear(); });
    }

    private void screens(ClientGameTestContext context) {
        for (int[] size : new int[][]{{960, 720}, {640, 480}}) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.waitTicks(2);
            String suffix = "-" + size[0];
            context.setScreen(() -> new SetupScreen(null, NearbyVillagers.focus(Minecraft.getInstance())));
            context.waitTicks(3);
            context.takeScreenshot("ui-villagers" + suffix);
            context.runOnClient(mc -> check(VillagerRerollClient.CONTROLLER.highlightedEntityId() != FocusPicker.NONE, "the chosen card is outlined"));
            context.setScreen(() -> new EnchantTargetListScreen(null));
            context.waitTicks(3);
            context.takeScreenshot("ui-list" + suffix);
            context.setScreen(() -> new TradePickerScreen(new EnchantTargetListScreen(null), true));
            context.waitTicks(3);
            context.takeScreenshot("ui-picker" + suffix);
            context.setScreen(() -> new WishlistsScreen(new EnchantTargetListScreen(null)));
            context.waitTicks(3);
            context.clickScreenButton("Armor enchantments");
            context.waitTicks(3);
            context.takeScreenshot("ui-wishlists" + suffix);
            context.setScreen(() -> new TargetEditScreen(new EnchantTargetListScreen(null), RerollerConfig.get().targets.getFirst()));
            context.waitTicks(3);
            context.takeScreenshot("ui-edit" + suffix);
            context.setScreen(() -> new ModMenuIntegration().getModConfigScreenFactory().create(null));
            context.waitTicks(5);
            context.takeScreenshot("ui-settings" + suffix);
        }
        context.setScreen(() -> null);
        context.getInput().resizeWindow(960, 720);
        context.waitTicks(3);
    }

    /** Survival, one spare lectern, real job changes: several rounds without touching the neighbours. */
    private void realReroll(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var player = world.getConnection().getServerPlayer();
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_AXE));
        });
        stand(context, world, 0, 0.6, 1);
        context.waitTicks(10);
        press(context, InputConstants.KEY_J);
        context.runOnClient(mc -> check(VillagerRerollClient.CONTROLLER.running(), "J starts: " + VillagerRerollClient.CONTROLLER.getStatusMessage()));
        var focused = new HashSet<Integer>();
        for (int i = 0; i < 2400; i++) {
            context.waitTick();
            int id = context.computeOnClient(mc -> VillagerRerollClient.CONTROLLER.running() ? NearbyVillagers.focusId() : -99);
            focused.add(id);
            if (id == -99 || context.computeOnClient(mc -> VillagerRerollClient.CONTROLLER.getAttempts()) >= 4) break;
        }
        context.takeScreenshot("hall-4-running");
        context.runOnClient(mc -> {
            var c = VillagerRerollClient.CONTROLLER;
            check(c.getAttempts() >= 4, "four real rounds, got " + c.getAttempts() + ": " + c.getState() + " " + c.getStatusMessage());
            check(focused.equals(Set.of(ids.get(1))), "panel and outline stay on the same villager while it loses its job: " + focused);
            for (int cell : new int[]{0, 2}) check(mc.level.getBlockState(lectern(cell)).is(Blocks.LECTERN), "neighbour lectern " + cell + " is untouched");
            c.emergencyStop(mc);
            check(c.getState() == RerollState.PAUSED, "stopped");
            if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        });
        world.getServer().runOnServer(server -> {
            for (int cell = 0; cell < 3; cell++) {
                var v = world.getConnection().getServerLevel().getEntity(ids.get(cell));
                check(v != null && v.blockPosition().equals(base.offset(CELLS[cell], 0, 3)), "villager " + cell + " stayed in its cell");
            }
        });
        stand(context, world, 0, -6, -1);
        context.runOnClient(mc -> check(NearbyVillagers.focusId() == FocusPicker.NONE, "walking away after a run closes the panel"));
    }

    private static int left(Minecraft mc, int slot) { return Tools.left(mc.player.getInventory().getItem(slot)); }
    private static void clickAt(ClientGameTestContext context, java.util.function.Function<Minecraft, double[]> gui) {
        double[] p = context.computeOnClient(mc -> {
            var at = gui.apply(mc);
            return new double[]{at[0] * mc.getWindow().getScreenWidth() / mc.gui.screen().width, at[1] * mc.getWindow().getScreenHeight() / mc.gui.screen().height};
        });
        context.getInput().setCursorPos(p[0], p[1]);
        context.waitTick();
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
    }
    private static void clickCard(ClientGameTestContext context, int index) {
        clickAt(context, mc -> {
            var list = (net.minecraft.client.gui.components.ObjectSelectionList<?>) mc.gui.screen().children().stream()
                    .filter(c -> c instanceof net.minecraft.client.gui.components.ObjectSelectionList<?>).findFirst().orElseThrow();
            var row = list.children().get(index);
            return new double[]{row.getContentX() + 40, row.getContentY() + 10};
        });
    }
    /** Starts with J and waits for the mod to stop by itself. Returns the rounds it read. */
    private int runUntilStopped(ClientGameTestContext context) {
        int before = context.computeOnClient(mc -> VillagerRerollClient.CONTROLLER.getAttempts());
        press(context, InputConstants.KEY_J);
        context.waitFor(mc -> VillagerRerollClient.CONTROLLER.getState() == RerollState.PAUSED, 2400);
        context.takeScreenshot("tools-stopped");
        return context.computeOnClient(mc -> {
            if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
            return VillagerRerollClient.CONTROLLER.getAttempts() - before;
        });
    }

    /** A worn iron axe is locked, with a better axe and an identical iron axe beside it. */
    private void tools(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var inv = world.getConnection().getServerPlayer().getInventory();
            inv.clearContent();
            inv.setItem(0, new ItemStack(Items.DIAMOND_AXE));
            inv.setItem(1, new ItemStack(Items.IRON_AXE));
            var worn = new ItemStack(Items.IRON_AXE);
            worn.setDamageValue(worn.getMaxDamage() - 14);
            inv.setItem(20, worn);
            inv.setItem(21, new ItemStack(Items.STONE_PICKAXE));
        });
        stand(context, world, 0, 0.6, 1);
        context.waitFor(mc -> mc.player.getInventory().getItem(21).is(Items.STONE_PICKAXE));

        context.setScreen(() -> new ToolsScreen(null));
        context.waitTicks(3);
        context.takeScreenshot("ui-tools-none");
        clickCard(context, 2);
        clickCard(context, 3);
        context.takeScreenshot("ui-tools-960");
        context.runOnClient(mc -> check(Tools.lockedSlots(mc.player).equals(List.of(20, 21)), "clicking locks several tools: " + Tools.lockedSlots(mc.player)));
        clickCard(context, 3);
        context.runOnClient(mc -> {
            RerollerConfig.load();
            check(Tools.lockedSlots(mc.player).equals(List.of(20)), "clicking again unlocks, and the lock survives a restart");
        });
        context.getInput().resizeWindow(640, 480);
        context.waitTicks(3);
        context.takeScreenshot("ui-tools-640");
        context.setScreen(() -> RerollerConfigScreen.create(null));
        context.waitTicks(5);
        context.getInput().resizeWindow(960, 720);
        context.waitTicks(3);
        clickAt(context, mc -> {
            var tab = tab(mc.gui.screen(), com.joplayx.client.util.Text.str("category.tools"));
            return new double[]{tab.getX() + tab.getWidth() / 2.0, tab.getY() + tab.getHeight() / 2.0};
        });
        context.waitTicks(5);
        context.takeScreenshot("ui-settings-tools");
        context.setScreen(() -> null);
        context.waitTicks(3);

        int rounds = runUntilStopped(context);
        context.runOnClient(mc -> {
            int slot = Tools.lockedSlots(mc.player).getFirst();
            check(slot >= 0 && slot < 9, "the locked axe is brought from the inventory into the hotbar");
            check(VillagerRerollClient.CONTROLLER.getStatusMessage().equals(com.joplayx.client.util.Text.str("tool.worn", mc.player.getInventory().getItem(slot).getHoverName(), 12, 250)),
                    "stops at 5 percent and says so: " + VillagerRerollClient.CONTROLLER.getStatusMessage());
            check(left(mc, slot) == 12 && rounds == 3, "two blocks broken, then stopped: " + left(mc, slot) + " left, " + rounds + " rounds");
            check(left(mc, 0) == 1561 && left(mc, 1) == 250, "axes that are not locked stay untouched");
            check(mc.level.getBlockState(lectern(1)).is(Blocks.LECTERN), "the lectern is left standing");
            RerollerConfig.get().protectTools = false;
        });

        // "Let it break": the last use is spent, and the identical axe in slot 1 is not taken instead.
        int lockedSlot = context.computeOnClient(mc -> Tools.lockedSlots(mc.player).getFirst());
        world.getServer().runOnServer(server -> {
            var axe = world.getConnection().getServerPlayer().getInventory().getItem(lockedSlot);
            axe.setDamageValue(axe.getMaxDamage() - 1);
        });
        context.waitFor(mc -> left(mc, lockedSlot) == 1);
        runUntilStopped(context);
        context.runOnClient(mc -> {
            check(!mc.player.getInventory().getItem(lockedSlot).is(Items.IRON_AXE), "the axe was used until it broke");
            check(VillagerRerollClient.CONTROLLER.getStatusMessage().equals(com.joplayx.client.util.Text.str("tool.locked_missing", Blocks.LECTERN.getName())),
                    "then it stops, because the locked axe is gone: " + VillagerRerollClient.CONTROLLER.getStatusMessage());
            check(left(mc, 0) == 1561 && left(mc, 1) == 250, "the identical axe is not mistaken for it");
        });
        context.setScreen(() -> new ToolsScreen(null));
        context.waitTicks(3);
        context.takeScreenshot("ui-tools-missing");
        context.setScreen(() -> null);
    }
    private static net.minecraft.client.gui.components.AbstractWidget tab(net.minecraft.client.gui.components.events.ContainerEventHandler parent, String label) {
        for (var child : parent.children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && w.getMessage().getString().equals(label)) return w;
            if (child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler c) {
                var found = tab(c, label);
                if (found != null) return found;
            }
        }
        return null;
    }
}
