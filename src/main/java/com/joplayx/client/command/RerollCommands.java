package com.joplayx.client.command;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.config.*;
import com.joplayx.client.util.EnchantmentTiers;
import com.joplayx.client.util.HotbarUtil;
import com.joplayx.client.util.QuickSetup;
import com.joplayx.client.util.Text;
import com.joplayx.client.util.ToolRules;
import com.joplayx.client.util.Workstation;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Objects;
import java.util.function.Supplier;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * /reroll client commands. Registered through Fabric's client command API, so they are
 * handled on this client and never sent to the server. Useful when another mod takes
 * over the pause-menu button that Mod Menu normally uses.
 */
public final class RerollCommands {
    private RerollCommands() {}

    // Chat closes its own screen after a command runs, so screens open on the next tick.
    private static Supplier<Screen> pendingScreen;

    public static void tick(Minecraft mc) {
        if (pendingScreen == null) return;
        var next = pendingScreen;
        pendingScreen = null;
        VillagerRerollClient.CONTROLLER.pauseForConfig(mc);
        mc.gui.setScreen(next.get());
    }

    private static int open(Supplier<Screen> screen) { pendingScreen = screen; return 1; }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandBuildContext context) {
        var c = VillagerRerollClient.CONTROLLER;
        dispatcher.register(literal("reroll")
                .executes(RerollCommands::help)
                .then(literal("help").executes(RerollCommands::help))
                .then(literal("start").executes(ctx -> { c.resume(ctx.getSource().getClient()); return 1; }))
                .then(literal("stop").executes(ctx -> { c.emergencyStop(ctx.getSource().getClient()); return 1; }))
                .then(literal("new").executes(ctx -> { c.newSession(ctx.getSource().getClient()); return 1; }))

                .then(literal("pos")
                        .executes(RerollCommands::posFromCrosshair)
                        .then(literal("clear").executes(ctx -> {
                            RerollerConfig.get().clearLecternPos(); RerollerConfig.save();
                            return say(ctx, "cmd.pos_cleared");
                        }))
                        .then(argument("x", IntegerArgumentType.integer()).then(argument("y", IntegerArgumentType.integer())
                                .then(argument("z", IntegerArgumentType.integer()).executes(ctx -> setPos(ctx, new BlockPos(
                                        IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y"),
                                        IntegerArgumentType.getInteger(ctx, "z"))))))))

                .then(literal("villager")
                        .executes(ctx -> {
                            var mc = ctx.getSource().getClient();
                            if (mc.player == null || com.joplayx.client.util.NearbyVillagers.aimed(mc) == null
                                    && com.joplayx.client.util.NearbyVillagers.focus(mc) == null) return fail(ctx, "cmd.villager_aim");
                            // Asks for the workstation only when several could belong to the villager.
                            mc.execute(() -> QuickSetup.lock(mc, false));
                            return 1;
                        })
                        .then(literal("clear").executes(ctx -> { QuickSetup.clear(); return say(ctx, "cmd.villager_cleared"); })))

                .then(literal("add").then(argument("enchant", IdentifierArgument.id()).suggests(ENCHANTMENTS)
                        .executes(ctx -> add(ctx, -1, 64))
                        .then(argument("tier", IntegerArgumentType.integer(0, 255))
                                .executes(ctx -> add(ctx, IntegerArgumentType.getInteger(ctx, "tier"), 64))
                                .then(argument("maxCost", IntegerArgumentType.integer(1, 64))
                                        .executes(ctx -> add(ctx, IntegerArgumentType.getInteger(ctx, "tier"),
                                                IntegerArgumentType.getInteger(ctx, "maxCost")))))))
                .then(literal("remove").then(argument("enchant", IdentifierArgument.id()).suggests(TARGETS).executes(RerollCommands::remove)))
                .then(literal("list").executes(RerollCommands::list))
                .then(literal("clear").executes(ctx -> {
                    RerollerConfig.get().targets.clear(); RerollerConfig.save();
                    return say(ctx, "cmd.targets_cleared");
                }))

                .then(literal("hud")
                        .then(literal("on").executes(ctx -> toggle(ctx, "cmd.hud", true, v -> RerollerConfig.get().hudEnabled = v)))
                        .then(literal("off").executes(ctx -> toggle(ctx, "cmd.hud", false, v -> RerollerConfig.get().hudEnabled = v)))
                        .then(literal("details").then(argument("enabled", BoolArgumentType.bool())
                                .executes(ctx -> toggle(ctx, "cmd.hud_details", BoolArgumentType.getBool(ctx, "enabled"), v -> RerollerConfig.get().hudDetails = v))))
                        .then(literal("move").executes(ctx -> open(() -> new HudPositionScreen(null)))))

                .then(literal("delay")
                        .then(literal("close").then(argument("ticks", IntegerArgumentType.integer(5, 100)).executes(ctx -> {
                            RerollerConfig.get().closeDelayTicks = IntegerArgumentType.getInteger(ctx, "ticks"); RerollerConfig.save();
                            return say(ctx, "cmd.close_delay", RerollerConfig.get().closeDelayTicks);
                        })))
                        .then(literal("retry").then(argument("ticks", IntegerArgumentType.integer(10, 200)).executes(ctx -> {
                            RerollerConfig.get().retryDelayTicks = IntegerArgumentType.getInteger(ctx, "ticks"); RerollerConfig.save();
                            return say(ctx, "cmd.retry_delay", RerollerConfig.get().retryDelayTicks);
                        }))))

                .then(literal("pickup").then(argument("enabled", BoolArgumentType.bool())
                        .executes(ctx -> toggle(ctx, "cmd.pickup", BoolArgumentType.getBool(ctx, "enabled"), v -> RerollerConfig.get().autoPickup = v))))
                .then(literal("highlight").then(argument("enabled", BoolArgumentType.bool())
                        .executes(ctx -> toggle(ctx, "cmd.highlight", BoolArgumentType.getBool(ctx, "enabled"), v -> RerollerConfig.get().highlightVillager = v))))

                .then(literal("tools").executes(ctx -> open(() -> new ToolsScreen(null))))
                .then(literal("durability")
                        .then(literal("off").executes(ctx -> {
                            RerollerConfig.get().protectTools = false; RerollerConfig.save();
                            return say(ctx, "cmd.durability_off");
                        }))
                        .then(argument("percent", IntegerArgumentType.integer(ToolRules.MIN_PERCENT, ToolRules.MAX_PERCENT)).executes(ctx -> {
                            var cfg = RerollerConfig.get();
                            cfg.protectTools = true; cfg.toolLimitPercent = IntegerArgumentType.getInteger(ctx, "percent"); RerollerConfig.save();
                            return say(ctx, "cmd.durability", cfg.toolLimitPercent);
                        })))

                .then(literal("settings").executes(RerollCommands::settings))
                .then(literal("config")
                        .executes(ctx -> open(() -> new EnchantTargetListScreen(null)))
                        .then(literal("more").executes(ctx -> open(() -> RerollerConfigScreen.create(null)))))
                .then(literal("debug").executes(RerollCommands::debug)));
    }

    private static final SuggestionProvider<FabricClientCommandSource> ENCHANTMENTS = (ctx, builder) -> {
        var mc = ctx.getSource().getClient();
        if (mc.level == null) return builder.buildFuture();
        return suggestIds(mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .listElements().map(ref -> ref.key().identifier()), builder);
    };

    private static final SuggestionProvider<FabricClientCommandSource> TARGETS = (ctx, builder) ->
            suggestIds(RerollerConfig.get().targets.stream()
                    .filter(t -> t.kind == SearchTarget.Kind.ENCHANTMENT)
                    .map(t -> Identifier.tryParse(t.enchantmentId)).filter(Objects::nonNull), builder);

    /** Suggests ids whose full form or path starts with what has been typed. */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestIds(
            java.util.stream.Stream<Identifier> ids, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        String typed = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
        ids.filter(id -> id.toString().startsWith(typed) || id.getPath().startsWith(typed))
                .map(Identifier::toString).sorted().forEach(builder::suggest);
        return builder.buildFuture();
    }

    private static int help(CommandContext<FabricClientCommandSource> ctx) {
        for (int i = 0; i <= 10; i++) ctx.getSource().sendFeedback(Text.tr("cmd.help." + i));
        return 1;
    }

    private static int posFromCrosshair(CommandContext<FabricClientCommandSource> ctx) {
        var mc = ctx.getSource().getClient();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit)) return fail(ctx, "cmd.pos_aim");
        var pos = hit.getBlockPos();
        for (var station : Workstation.values()) {
            if (mc.level.getBlockState(pos).is(station.block)) {
                RerollerConfig.get().workstation = station.id;
                return setPos(ctx, pos);
            }
        }
        // Looking at the floor: the workstation goes in the empty space on the face you look at.
        return setPos(ctx, pos.relative(hit.getDirection()));
    }

    private static int setPos(CommandContext<FabricClientCommandSource> ctx, BlockPos pos) {
        var cfg = RerollerConfig.get();
        cfg.setLecternPos(pos);
        RerollerConfig.save();
        QuickSetup.preview(null, pos);
        return say(ctx, "cmd.pos_set", Workstation.from(cfg.workstation).block.getName(), cfg.lecternPosString());
    }

    private static int add(CommandContext<FabricClientCommandSource> ctx, int tier, int maxCost) {
        var id = ctx.getArgument("enchant", Identifier.class);
        var mc = ctx.getSource().getClient();
        if (mc.level != null && mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(id).isEmpty())
            return fail(ctx, "cmd.unknown_enchant", id.toString());
        var range = EnchantmentTiers.lookup(id.toString());
        // Omit the tier argument (-1) to lock the registry max. 0 stays "any".
        int stored = tier < 0 ? (range == null ? 1 : range.max()) : EnchantmentTiers.clamp(range, tier);
        var targets = RerollerConfig.get().targets;
        var existing = targets.stream().filter(t -> t.kind == SearchTarget.Kind.ENCHANTMENT && t.enchantmentId.equals(id.toString()))
                .findFirst().orElse(null);
        if (existing != null) {
            existing.minLevel = stored; existing.maxEmeraldCost = maxCost; existing.reset();
        } else {
            var target = new RerollerConfig.EnchantTarget(id.toString(), stored, maxCost);
            target.workstation = Workstation.LECTERN.id;
            targets.add(target);
        }
        RerollerConfig.save();
        String shown = stored <= 0 ? Text.str("tier.any") : Integer.toString(stored);
        return say(ctx, existing != null ? "cmd.target_updated" : "cmd.target_added", id.toString(), shown, maxCost);
    }

    private static int remove(CommandContext<FabricClientCommandSource> ctx) {
        var id = ctx.getArgument("enchant", Identifier.class).toString();
        if (!RerollerConfig.get().targets.removeIf(t -> t.kind == SearchTarget.Kind.ENCHANTMENT && t.enchantmentId.equals(id)))
            return fail(ctx, "cmd.not_in_list", id);
        RerollerConfig.save();
        return say(ctx, "cmd.target_removed", id);
    }

    private static int list(CommandContext<FabricClientCommandSource> ctx) {
        var targets = RerollerConfig.get().targets;
        if (targets.isEmpty()) return say(ctx, "cmd.list_empty");
        say(ctx, "cmd.list_header", targets.size());
        for (var t : targets) {
            ctx.getSource().sendFeedback(Component.literal(" • " + com.joplayx.client.util.SearchNames.target(t))
                    .append(" ").append(Text.tr("cmd.status." + t.status.name().toLowerCase(java.util.Locale.ROOT))));
        }
        return 1;
    }

    private static int toggle(CommandContext<FabricClientCommandSource> ctx, String key, boolean value, java.util.function.Consumer<Boolean> setter) {
        setter.accept(value);
        RerollerConfig.save();
        return say(ctx, key, onOff(value));
    }

    private static int settings(CommandContext<FabricClientCommandSource> ctx) {
        var cfg = RerollerConfig.get();
        say(ctx, "cmd.settings.header");
        say(ctx, "cmd.settings.station", Workstation.from(cfg.workstation).block.getName(), cfg.lecternPosString());
        say(ctx, "cmd.settings.targets", cfg.targets.size());
        say(ctx, "cmd.settings.delays", cfg.closeDelayTicks, cfg.retryDelayTicks);
        say(ctx, "cmd.settings.helpers", onOff(cfg.autoPickup), onOff(cfg.highlightVillager));
        say(ctx, "cmd.settings.tools", cfg.protectTools ? cfg.toolLimitPercent + "%" : Text.str("cmd.off"), cfg.lockedTools.size());
        return say(ctx, "cmd.settings.hud", onOff(cfg.hudEnabled), onOff(cfg.hudDetails), Math.round(cfg.hudScale * 100));
    }

    private static int debug(CommandContext<FabricClientCommandSource> ctx) {
        var mc = ctx.getSource().getClient();
        var player = ctx.getSource().getPlayer();
        var item = Workstation.from(RerollerConfig.get().workstation).block.asItem();
        var c = VillagerRerollClient.CONTROLLER;
        say(ctx, "cmd.debug.state", c.getState().name(), c.getStatusMessage());
        say(ctx, "cmd.debug.item", Workstation.from(RerollerConfig.get().workstation).block.getName(), HotbarUtil.find(player, item).name().toLowerCase(java.util.Locale.ROOT), HotbarUtil.count(player, item));
        say(ctx, "cmd.debug.mode", mc.gameMode != null ? mc.gameMode.getPlayerMode().getName() : "?");
        String slots = HotbarUtil.describe(player, item);
        ctx.getSource().sendFeedback(Component.literal(slots.isEmpty() ? "-" : slots));
        return 1;
    }

    private static int say(CommandContext<FabricClientCommandSource> ctx, String key, Object... args) {
        ctx.getSource().sendFeedback(Text.tr(key, args));
        return 1;
    }

    private static int fail(CommandContext<FabricClientCommandSource> ctx, String key, Object... args) {
        ctx.getSource().sendError(Text.tr(key, args));
        return 0;
    }

    private static Component onOff(boolean value) { return Text.tr(value ? "cmd.on" : "cmd.off"); }
}
