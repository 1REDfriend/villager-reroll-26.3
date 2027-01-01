package com.joplayx.client.config;

import com.joplayx.client.input.Shortcut;
import com.joplayx.client.input.Shortcuts;
import com.joplayx.client.util.QuickSetup;
import com.joplayx.client.util.Text;
import com.joplayx.client.util.ToolRules;
import com.joplayx.client.util.Workstation;
import dev.isxander.yacl3.api.*;
import dev.isxander.yacl3.api.controller.*;
import dev.isxander.yacl3.gui.YACLScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Every setting of the mod. Mod Menu, the search list and /reroll config more all open this screen. */
public class RerollerConfigScreen {
    private static final RerollerConfig.Config DEFAULTS = new RerollerConfig.Config();

    public static Screen create(Screen parent) {
        return YetAnotherConfigLib.createBuilder()
                .title(Text.tr("settings.title"))
                .save(RerollerConfigScreen::save)
                .category(nearby(parent))
                .category(workstation(parent))
                .category(tools())
                .category(timing())
                .category(hud())
                .category(notifications())
                .category(shortcuts())
                .build()
                .generateScreen(parent);
    }

    private static void save() {
        var cfg = RerollerConfig.get();
        // Entering one coordinate uses the numbers shown for the other two.
        if (cfg.lecternX != Integer.MIN_VALUE || cfg.lecternY != Integer.MIN_VALUE || cfg.lecternZ != Integer.MIN_VALUE) {
            if (cfg.lecternX == Integer.MIN_VALUE) cfg.lecternX = 0;
            if (cfg.lecternY == Integer.MIN_VALUE) cfg.lecternY = 64;
            if (cfg.lecternZ == Integer.MIN_VALUE) cfg.lecternZ = 0;
        }
        RerollerConfig.save();
    }

    private static ConfigCategory nearby(Screen parent) {
        var cfg = RerollerConfig.get();
        return category("category.nearby")
                .option(button("settings.search_list", Text.tr("settings.open"), screen ->
                        Minecraft.getInstance().gui.setScreen(parent instanceof EnchantTargetListScreen ? parent : new EnchantTargetListScreen(screen))))
                .option(toggle("option.auto_panel", DEFAULTS.autoPanel, () -> cfg.autoPanel, v -> cfg.autoPanel = v))
                .option(toggle("option.auto_outline", DEFAULTS.autoOutline, () -> cfg.autoOutline, v -> cfg.autoOutline = v))
                .option(distance("option.open_distance", DEFAULTS.openDistance, () -> cfg.openDistance, v -> cfg.openDistance = v, 1, 10))
                .option(distance("option.close_distance", DEFAULTS.closeDistance, () -> cfg.closeDistance, v -> cfg.closeDistance = v, 1.5, 16))
                .option(toggle("option.aim_first", DEFAULTS.aimFirst, () -> cfg.aimFirst, v -> cfg.aimFirst = v))
                .option(toggle("option.highlight", DEFAULTS.highlightVillager, () -> cfg.highlightVillager, v -> cfg.highlightVillager = v))
                .build();
    }

    private static ConfigCategory workstation(Screen parent) {
        var cfg = RerollerConfig.get();
        var mc = Minecraft.getInstance();
        return category("category.lectern_setup")
                .option(Option.<String>createBuilder().name(Text.tr("option.workstation")).description(describe("option.workstation"))
                        .binding(DEFAULTS.workstation, () -> cfg.workstation, id -> {
                            if (id.equals(cfg.workstation)) return;
                            cfg.workstation = id; cfg.clearLecternPos(); QuickSetup.clear();
                        })
                        .controller(o -> CyclingListControllerBuilder.create(o).values(Arrays.stream(Workstation.values()).map(s -> s.id).toList())
                                .formatValue(id -> Workstation.from(id).block.getName()))
                        .build())
                .option(ButtonOption.createBuilder().name(Text.tr("button.use_my_position"))
                        .description(OptionDescription.of(Text.tr("button.use_my_position.desc", Shortcuts.label(Shortcut.SELECT_VILLAGER))))
                        .text(Text.tr("button.use_my_position.set.no_pos"))
                        .action((screen, option) -> {
                            if (mc.player == null) return;
                            if (!(mc.hitResult instanceof BlockHitResult hit)) { mc.player.sendSystemMessage(Text.tr("chat.aim_first")); return; }
                            cfg.setLecternPos(hit.getBlockPos()); RerollerConfig.save();
                            mc.gui.setScreen(create(parent));
                        }).build())
                .option(ButtonOption.createBuilder().name(Text.tr("button.clear_position")).description(describe("button.clear_position"))
                        .text(cfg.hasLecternPos() ? Text.tr("button.clear_position.current", cfg.lecternPosString()) : Text.tr("button.clear_position.not_set"))
                        .action((screen, option) -> { cfg.clearLecternPos(); RerollerConfig.save(); mc.gui.setScreen(create(parent)); }).build())
                .option(coordinate("option.lectern_x", 0, () -> cfg.lecternX, v -> cfg.lecternX = v))
                .option(coordinate("option.lectern_y", 64, () -> cfg.lecternY, v -> cfg.lecternY = v))
                .option(coordinate("option.lectern_z", 0, () -> cfg.lecternZ, v -> cfg.lecternZ = v))
                .build();
    }

    private static ConfigCategory tools() {
        var cfg = RerollerConfig.get();
        return category("category.tools")
                .option(toggle("option.protect_tools", DEFAULTS.protectTools, () -> cfg.protectTools, v -> cfg.protectTools = v))
                .option(Option.<Integer>createBuilder().name(Text.tr("option.tool_limit")).description(describe("option.tool_limit"))
                        .binding(DEFAULTS.toolLimitPercent, () -> cfg.toolLimitPercent, v -> cfg.toolLimitPercent = v)
                        .controller(o -> IntegerSliderControllerBuilder.create(o).range(ToolRules.MIN_PERCENT, ToolRules.MAX_PERCENT).step(1)
                                .formatValue(v -> Component.literal(v + "%"))).build())
                .option(button("tools.title", Text.tr("tools.choose"), screen -> Minecraft.getInstance().gui.setScreen(new ToolsScreen(screen))))
                .build();
    }

    private static ConfigCategory timing() {
        var cfg = RerollerConfig.get();
        return category("category.timing")
                .option(ticks("option.close_delay", DEFAULTS.closeDelayTicks, () -> cfg.closeDelayTicks, v -> cfg.closeDelayTicks = v, 5, 100, 5))
                .option(ticks("option.retry_delay", DEFAULTS.retryDelayTicks, () -> cfg.retryDelayTicks, v -> cfg.retryDelayTicks = v, 10, 200, 10))
                .option(toggle("option.auto_pickup", DEFAULTS.autoPickup, () -> cfg.autoPickup, v -> cfg.autoPickup = v))
                .build();
    }

    private static ConfigCategory hud() {
        var cfg = RerollerConfig.get();
        var layout = List.of(
                percent("option.hud_scale", () -> cfg.hudScale, v -> cfg.hudScale = v),
                percent("option.hud_width", () -> cfg.hudScaleX, v -> cfg.hudScaleX = v),
                percent("option.hud_height", () -> cfg.hudScaleY, v -> cfg.hudScaleY = v),
                toggle("option.hud_snap", DEFAULTS.hudSnap, () -> cfg.hudSnap, v -> cfg.hudSnap = v));
        return category("category.display")
                .option(toggle("option.hud_overlay", DEFAULTS.hudEnabled, () -> cfg.hudEnabled, v -> cfg.hudEnabled = v))
                .option(toggle("hud.details", DEFAULTS.hudDetails, () -> cfg.hudDetails, v -> cfg.hudDetails = v))
                .option(button("hud.move", Text.tr("settings.open"), screen -> Minecraft.getInstance().gui.setScreen(new HudPositionScreen(screen) {
                    // The drag screen saves these itself, so stale values here must not overwrite them.
                    @Override public void onClose() { layout.forEach(Option::forgetPendingValue); super.onClose(); }
                })))
                .options(layout)
                .build();
    }

    private static ConfigCategory notifications() {
        var cfg = RerollerConfig.get();
        return category("category.notifications")
                .option(toggle("notification.sound", DEFAULTS.foundSoundEnabled, () -> cfg.foundSoundEnabled, v -> cfg.foundSoundEnabled = v))
                .option(toggle("notification.toast", DEFAULTS.foundToastEnabled, () -> cfg.foundToastEnabled, v -> cfg.foundToastEnabled = v))
                .build();
    }

    private static ConfigCategory shortcuts() {
        return category("category.shortcuts")
                .option(button("shortcuts.title", Text.tr("shortcuts.change"), screen -> Minecraft.getInstance().gui.setScreen(new ShortcutsScreen(screen))))
                .build();
    }

    // ---- option builders: the name is the key, the description is the key + ".desc"

    private static ConfigCategory.Builder category(String key) {
        return ConfigCategory.createBuilder().name(Text.tr(key)).tooltip(Text.tr(key + ".tooltip"));
    }
    private static OptionDescription describe(String key) { return OptionDescription.of(Text.tr(key + ".desc")); }
    private static Option<?> button(String key, Component text, Consumer<YACLScreen> action) {
        return ButtonOption.createBuilder().name(Text.tr(key)).description(describe(key)).text(text).action((screen, option) -> action.accept(screen)).build();
    }
    private static Option<Boolean> toggle(String key, boolean initial, Supplier<Boolean> get, Consumer<Boolean> set) {
        return Option.<Boolean>createBuilder().name(Text.tr(key)).description(describe(key))
                .binding(initial, get, set).controller(TickBoxControllerBuilder::create).build();
    }
    private static Option<Integer> ticks(String key, int initial, Supplier<Integer> get, Consumer<Integer> set, int min, int max, int step) {
        return Option.<Integer>createBuilder().name(Text.tr(key)).description(describe(key)).binding(initial, get, set)
                .controller(o -> IntegerSliderControllerBuilder.create(o).range(min, max).step(step)).build();
    }
    private static Option<Double> distance(String key, double initial, Supplier<Double> get, Consumer<Double> set, double min, double max) {
        return Option.<Double>createBuilder().name(Text.tr(key)).description(describe(key)).binding(initial, get, set)
                .controller(o -> DoubleSliderControllerBuilder.create(o).range(min, max).step(0.5).formatValue(v -> Text.tr("option.blocks", v))).build();
    }
    private static Option<Double> percent(String key, Supplier<Double> get, Consumer<Double> set) {
        return Option.<Double>createBuilder().name(Text.tr(key)).description(describe(key)).binding(1.0, get, set)
                .controller(o -> DoubleSliderControllerBuilder.create(o).range(0.5, 1.5).step(0.05).formatValue(v -> Component.literal(Math.round(v * 100) + "%"))).build();
    }
    /** An unset position shows a plain number, and only a changed one is stored. */
    private static Option<Integer> coordinate(String key, int unset, Supplier<Integer> get, Consumer<Integer> set) {
        return Option.<Integer>createBuilder().name(Text.tr(key)).description(describe(key))
                .binding(unset, () -> get.get() == Integer.MIN_VALUE ? unset : get.get(), set)
                .controller(IntegerFieldControllerBuilder::create).build();
    }
}
