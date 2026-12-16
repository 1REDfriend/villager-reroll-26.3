package com.joplayx.client.state;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.config.*;
import com.joplayx.client.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.phys.*;
import java.util.*;

public class RerollController {
    private static final net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId MATCH_TOAST =
            new net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId(7000);
    private RerollState state = RerollState.IDLE;
    private String statusKey = "status.idle";
    private Object[] statusArgs = {};
    private final SessionStats stats = new SessionStats();
    private boolean sessionStarted;
    private ClientLevel sessionWorld;
    private UUID targetUuid;
    private int targetEntityId = -1;
    private int delay, waitTicks, breakTicks;
    private String lastTradeDescription = "", lastOfferSeen = "";
    private List<TradeUtil.TargetStatus> lastStatuses = List.of();
    private Workstation workstation = Workstation.LECTERN;
    private BlockPos workstationPos;

    // Auto-pickup walk. Sneaking moves ~1.3 blocks/s, so 200 ticks covers ~13 blocks.
    private static final int MAX_WALK_TICKS = 400, NEAR_PICKUP_TICKS = 8;
    /** Beyond this, vanilla will not pull the drop into the player, so walk to it at once. */
    private static final double FAR_PICKUP_DISTANCE_SQR = 2.25;
    private static final double HOME_TOLERANCE = 0.2, ITEM_SEARCH_RADIUS = 6.0;
    private int walkTicks, walkItemId = -1, placeRetries;
    private static final int MAX_PLACE_RETRIES = 4;
    /** Block the player was standing in when they pressed start, and its floor center. */
    private BlockPos anchor, returnGoal;
    private Vec3 homePos;
    private float homeYaw, homePitch;
    private List<BlockPos> route = List.of();
    private BlockPos routeGoal;
    private int routeCursor, pathMisses;
    private Vec3 lastWalkPos;
    private int stuckTicks;
    private boolean walkStuck;

    /** The villager to outline: the confirmed selection, otherwise the one being rerolled. */
    public int highlightedEntityId() {
        if (QuickSetup.hasSelection()) return QuickSetup.selectedEntityId();
        return running() || state == RerollState.FOUND ? targetEntityId : -1;
    }
    public Workstation workstation() { return workstation; }
    private boolean walking() {
        return state == RerollState.WALK_TO_ITEM || state == RerollState.WALK_BACK || state == RerollState.WAIT_FOR_PICKUP;
    }

    public void clearVillagerSelection() { targetUuid=null;targetEntityId=-1; }
    public RerollState getState() { return state; }
    public String getStatusMessage() { return Text.str(statusKey, statusArgs); }
    public String getLastTradeDescription() { return lastTradeDescription; }
    public String getLastOfferSeen() { return lastOfferSeen; }
    public List<TradeUtil.TargetStatus> getLastStatuses() { return lastStatuses; }
    public int getAttempts() { return stats.attempts(); }
    public long getElapsedSeconds() { return stats.seconds(); }
    public boolean running() { return state != RerollState.IDLE && state != RerollState.PAUSED
            && state != RerollState.FOUND && state != RerollState.ERROR; }

    public void toggleStartStop(Minecraft client) {
        if (running()) pause(client, "error.stopped_by_player");
        else resume(client);
    }
    public void emergencyStop(Minecraft client) {
        pause(client, "error.emergency_stop");
    }
    public void pauseForConfig(Minecraft client) {
        if (running()) pause(client, "session.editing");
    }
    public void onDisconnect(Minecraft client) {
        if (running()) pause(client, "error.null_player");
        sessionWorld = null;
        targetUuid = null;
        targetEntityId = -1;
        OffersStore.clear();
    }
    public void newSession(Minecraft client) {
        if (client.gameMode != null) client.gameMode.stopDestroyBlock();
        stats.reset();
        sessionStarted = true;
        targetUuid = null;
        targetEntityId = -1;
        lastOfferSeen = "";
        lastTradeDescription = "";
        lastStatuses = List.of();
        state = RerollState.PAUSED;
        resume(client);
    }
    public void resume(Minecraft client) {
        if (client.player == null || client.level == null) return;
        var cfg = RerollerConfig.get();
        if (cfg.targets.stream().anyMatch(t -> t.status == SearchTarget.Status.FOUND)) {
            setState(RerollState.FOUND, "session.choose_action", 0);
            client.gui.setScreen(new FoundTradeScreen(new EnchantTargetListScreen(null)));
            return;
        }
        if (!sessionStarted) { stats.reset(); sessionStarted = true; }
        if (sessionWorld != client.level) { targetUuid = null; targetEntityId = -1; }
        sessionWorld = client.level;
        if (cfg.targets.stream().filter(t -> t.appliesTo(cfg.workstation)).filter(SearchTarget::active).anyMatch(t -> t.targetId().isBlank())) {
            pause(client, "search.invalid"); return;
        }
        for(var t:cfg.targets) if(t.active() && t.appliesTo(cfg.workstation)) {
            var id=net.minecraft.resources.Identifier.tryParse(t.targetId());
            if(id==null || (t.kind==SearchTarget.Kind.ENCHANTMENT
                    ? client.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(id).isEmpty()
                    : !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))) {
                pause(client,"help.unavailable");return;
            }
        }
        workstation = Workstation.from(cfg.workstation);
        workstationPos = cfg.lecternPos();
        // Where the player is standing at the moment they press start. Later pickup walks return here.
        rememberHome(client.player);
        OffersStore.clear();
        waitTicks = 0; breakTicks = 0; placeRetries = 0;
        if (client.player.containerMenu instanceof MerchantMenu) client.player.closeContainer();
        setState(RerollState.PRE_CHECK, "session.resuming", 2);
    }
    private void pause(Minecraft client, String key, Object... args) {
        // Never leave forward/sneak held down after a stop mid-walk.
        if (state == RerollState.WALK_TO_ITEM || state == RerollState.WALK_BACK || state == RerollState.CONFIRM_PLACE)
            releaseMovement(client);
        if (client.gameMode != null) client.gameMode.stopDestroyBlock();
        OffersStore.clear();
        setState(RerollState.PAUSED, key, 0, args);
        if (client.player != null) client.player.sendSystemMessage(Text.tr("chat.stopped", Text.tr(key, args)));
    }
    private void setState(RerollState next, String key, int ticks, Object... args) {
        state = next; statusKey = key; statusArgs = args; delay = ticks;
    }
    private Villager target(ClientLevel level) {
        var entity = level.getEntity(targetEntityId);
        return entity instanceof Villager v && v.isAlive() && v.getUUID().equals(targetUuid) ? v : null;
    }
    private String profession(Villager v) {
        return v.getVillagerData().profession().unwrapKey().map(k -> k.identifier().getPath()).orElse("");
    }
    private Villager findVillager(LocalPlayer player, ClientLevel level) {
        // Prefer the villager under the crosshair, otherwise choose the nearest eligible novice.
        var hit = Minecraft.getInstance().hitResult;
        if (hit instanceof EntityHitResult e && e.getEntity() instanceof Villager v && eligible(v)) return v;
        return level.getEntities(player, player.getBoundingBox().inflate(6), e -> e instanceof Villager v && eligible(v))
                .stream().map(e -> (Villager)e)
                .min(Comparator.comparingDouble(v -> v.position().distanceToSqr(player.position()))).orElse(null);
    }
    private boolean eligible(Villager v) {
        return v.isAlive() && !v.isBaby() && v.getVillagerData().level() == 1
                && (profession(v).equals("none") || profession(v).equals(workstation.profession));
    }

    public void tick(Minecraft client) {
        if (!running()) return;
        if (client.player == null || client.level == null || client.gameMode == null) { onDisconnect(client); return; }
        if (client.level != sessionWorld) { pause(client, "session.world_changed"); return; }
        if (client.isPaused()) return;
        // On a server menus don't pause the game, and the stop keys don't reach an open screen.
        var screen = client.gui.screen();
        if (screen != null && !(screen instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen)) { pause(client, "session.menu_open"); return; }
        stats.tick();
        if (delay > 0) { delay--; return; }
        var player = client.player;
        var level = client.level;
        var cfg = RerollerConfig.get();
        if (state != RerollState.PRE_CHECK && !walking() && (target(level) == null
                || target(level).position().distanceToSqr(player.position()) > 36)) {
            pause(client, "error.villager_disappeared"); return;
        }
        switch (state) {
            case PRE_CHECK -> {
                if (cfg.targets.stream().filter(t -> t.appliesTo(cfg.workstation)).noneMatch(SearchTarget::active)) { pause(client, "error.no_targets"); return; }
                if (workstationPos == null) { pause(client, "error.no_position", VillagerRerollClient.setPositionKey.getTranslatedKeyMessage()); return; }
                Villager v = QuickSetup.hasSelection() ? QuickSetup.selected(client) : target(level);
                // Never move on to a different villager without the player knowing.
                if(v==null && QuickSetup.hasSelection()) { QuickSetup.clear(); pause(client,"setup.selection_lost"); return; }
                if(v==null) v=findVillager(player,level);
                if(v!=null&&!eligible(v)){pause(client,"setup.ineligible");return;}
                if (!player.isWithinBlockInteractionRange(workstationPos, 0)) { pause(client,"help.block_reach");return; }
                if(v!=null&&!player.isWithinEntityInteractionRange(v,0)){pause(client,"help.villager_reach");return;}
                if (v == null) { pause(client, "error.no_villager"); return; }
                targetUuid = v.getUUID(); targetEntityId = v.getId();
                if (!level.getBlockState(workstationPos).isAir() && !level.getBlockState(workstationPos).is(workstation.block)) {
                    pause(client, "error.position_blocked"); return;
                }
                if (level.getBlockState(workstationPos).is(workstation.block)) {
                    waitTicks = 0;
                    setState(RerollState.WAIT_FOR_PROFESSION, "status.waiting_for_librarian", 5);
                } else setState(RerollState.PLACE_LECTERN, "status.placing_lectern", 2);
            }
            case PLACE_LECTERN -> {
                if(!player.isWithinBlockInteractionRange(workstationPos,0)){pause(client,"help.block_reach");return;}
                if (level.getBlockState(workstationPos).is(workstation.block)) {
                    placeRetries = 0; waitTicks = 0;
                    setState(RerollState.WAIT_FOR_PROFESSION, "status.waiting_for_librarian", 5);
                    return;
                }
                if (!level.getBlockState(workstationPos).isAir()) { pause(client, "error.position_blocked"); return; }
                if (PlacementClearance.blocks(player.getBoundingBox(), workstationPos)) {
                    if (placeRetries >= MAX_PLACE_RETRIES) { pause(client, "error.place_blocked"); return; }
                    stepClear(player, "status.stepping_clear");
                    return;
                }
                // Hotbar, offhand or main inventory; deeper stacks are swapped into the hotbar.
                var hand = HotbarUtil.prepare(client, player, workstation.block.asItem());
                if (hand == null) {
                    // A drop lying nearby (e.g. after resuming) is fetched instead of giving up.
                    if (findDropped(player, level) != null) { waitTicks = 0; setState(RerollState.WAIT_FOR_PICKUP, "status.waiting_pickup", 0); return; }
                    pause(client, "error.no_lecterns", workstation.block.getName()); return;
                }
                client.gameMode.useItemOn(player, hand,
                        new BlockHitResult(Vec3.atBottomCenterOf(workstationPos), Direction.UP, workstationPos.below(), false));
                waitTicks = 0;
                setState(RerollState.CONFIRM_PLACE, "status.confirming_place", 4);
            }
            case CONFIRM_PLACE -> {
                if (level.getBlockState(workstationPos).is(workstation.block)) {
                    placeRetries = 0; waitTicks = 0;
                    setState(RerollState.WAIT_FOR_PROFESSION, "status.waiting_for_librarian", 10);
                    return;
                }
                boolean holding = HotbarUtil.find(player, workstation.block.asItem()) != HotbarUtil.Location.NONE;
                if (!holding && waitTicks++ < 6) return;
                placeRetries++;
                if (placeRetries > MAX_PLACE_RETRIES || !holding) {
                    pause(client, PlacementClearance.blocks(player.getBoundingBox(), workstationPos)
                            ? "error.place_blocked" : "error.place_failed");
                    return;
                }
                if (PlacementClearance.blocks(player.getBoundingBox(), workstationPos)) stepClear(player, "status.stepping_clear");
                else setState(RerollState.PLACE_LECTERN, "status.placing_lectern", 2);
            }
            case WAIT_FOR_PROFESSION -> {
                // A missing block is a failed place, not a villager who refused the job.
                if (!level.getBlockState(workstationPos).is(workstation.block)) {
                    if (++waitTicks >= 10) { waitTicks = 0; setState(RerollState.PLACE_LECTERN, "status.placing_lectern", 2); }
                    return;
                }
                if (profession(target(level)).equals(workstation.profession)) {
                    setState(RerollState.OPEN_VILLAGER, "status.librarian_found", 10);
                } else if (++waitTicks >= 200) pause(client, "status.profession_timeout");
            }
            case OPEN_VILLAGER -> {
                OffersStore.clear(); // Never evaluate offers left over from the previous reroll.
                var v = target(level);
                if(!player.isWithinEntityInteractionRange(v,0)){pause(client,"help.villager_reach");return;}
                client.gameMode.interact(player, v, new EntityHitResult(v), InteractionHand.MAIN_HAND);
                waitTicks = 0;
                setState(RerollState.WAIT_FOR_SCREEN, "status.waiting_for_screen", 2);
            }
            case WAIT_FOR_SCREEN -> {
                if (player.containerMenu instanceof MerchantMenu menu && OffersStore.get(menu.containerId) != null)
                    setState(RerollState.READ_TRADES, "status.reading_trades", 0);
                else if (++waitTicks >= 200) pause(client, "session.trade_timeout");
            }
            case READ_TRADES -> {
                if (!(player.containerMenu instanceof MerchantMenu menu) || OffersStore.get(menu.containerId) == null) {
                    pause(client, "session.trade_timeout"); return;
                }
                var result = TradeUtil.checkTrades(cfg, OffersStore.get(menu.containerId));
                stats.attempt();
                lastStatuses = result.statuses(); lastOfferSeen = result.lastOfferSeen();
                if (result.anyFound()) {
                    client.gameMode.stopDestroyBlock();
                    setState(RerollState.FOUND, "status.found", 0, result.matches().getFirst().description());
                    for (var match : result.matches()) {
                        var offer = match.offer();
                        match.target().record(offer.price(), offer.quantity(),
                                offer.enchantments().getOrDefault(match.target().enchantmentId, 0), offer.secondPrice(), match.description());
                        match.target().vanillaBaseMinimum = TradeUtil.vanillaBaseMinimum(match.target());
                        player.sendSystemMessage(Text.tr("chat.match_saved", match.description(), stats.attempts()));
                    }
                    lastTradeDescription = result.matches().getFirst().description();
                    RerollerConfig.save();
                    if(cfg.foundSoundEnabled) player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 1);
                    if(cfg.foundToastEnabled) net.minecraft.client.gui.components.toasts.SystemToast.addOrUpdate(
                        client.gui.toastManager(), MATCH_TOAST, Text.tr("hud.found"),
                        net.minecraft.network.chat.Component.literal(SearchNames.found(result.matches().getFirst().target())));
                    // Keep the merchant screen open so the player can acquire the trade. FOUND never ticks.
                } else if (OffersStore.villagerXp() > 0 || target(level).getVillagerData().level() > 1) {
                    pause(client, "session.locked");
                } else setState(RerollState.CLOSE_SCREEN, "status.no_match", 2);
            }
            case CLOSE_SCREEN -> {
                if (player.containerMenu instanceof MerchantMenu) player.closeContainer();
                OffersStore.clear();
                setState(RerollState.WAIT_AFTER_CLOSE, "status.waiting_before_break", cfg.closeDelayTicks);
            }
            case WAIT_AFTER_CLOSE -> {
                breakTicks = 0;
                setState(RerollState.BREAK_LECTERN, "status.breaking_lectern", 0);
            }
            case BREAK_LECTERN -> {
                if(!player.isWithinBlockInteractionRange(workstationPos,0)){pause(client,"help.block_reach");return;}
                if (level.getBlockState(workstationPos).isAir()) {
                    client.gameMode.stopDestroyBlock();
                    waitTicks = 0;
                    // A few ticks for the drop to appear. The longer retry delay applies before placing, not before walking.
                    setState(RerollState.WAIT_BEFORE_RETRY, "status.lectern_broken", 5);
                    return;
                }
                // Never destroy a replacement block placed by another player.
                if (!level.getBlockState(workstationPos).is(workstation.block)) { pause(client, "error.position_blocked"); return; }
                if (breakTicks++ == 0) {
                    if (!HotbarUtil.selectBestTool(player, level.getBlockState(workstationPos))) {
                        pause(client, "error.no_safe_tool", workstation.block.getName()); return;
                    }
                    client.gameMode.startDestroyBlock(workstationPos, Direction.UP);
                } else client.gameMode.continueDestroyBlock(workstationPos, Direction.UP);
                if (breakTicks >= 200) pause(client, "error.cannot_break");
            }
            case WAIT_BEFORE_RETRY, WAIT_BREAK_COMPLETE -> {
                // Trades only change once the villager loses its job. Otherwise the same offers come back.
                boolean holding = HotbarUtil.find(player, workstation.block.asItem()) != HotbarUtil.Location.NONE;
                if (holding) {
                    if (profession(target(level)).equals("none"))
                        setState(RerollState.PLACE_LECTERN, "status.attempt", cfg.retryDelayTicks, stats.attempts() + 1);
                    else if (++waitTicks >= 200) pause(client, "session.job_kept");
                    return;
                }
                var dropped = findDropped(player, level);
                // A drop that landed out of reach will never fly into the player. Walk to it now.
                if (dropped != null && dropped.distanceToSqr(player) > FAR_PICKUP_DISTANCE_SQR) {
                    if (!cfg.autoPickup) { pause(client, "pickup.out_of_range", workstation.block.getName()); return; }
                    beginItemWalk(player, dropped.getId());
                    return;
                }
                if (profession(target(level)).equals("none")) {
                    waitTicks = 0;
                    setState(RerollState.WAIT_FOR_PICKUP, "status.waiting_pickup", 0);
                } else if (++waitTicks >= 200) pause(client, "session.job_kept");
            }
            case WAIT_FOR_PICKUP -> {
                if (HotbarUtil.find(player, workstation.block.asItem()) != HotbarUtil.Location.NONE) {
                    setState(RerollState.PLACE_LECTERN, "status.attempt", cfg.retryDelayTicks, stats.attempts() + 1); return;
                }
                var dropped = findDropped(player, level);
                boolean far = dropped != null && dropped.distanceToSqr(player) > FAR_PICKUP_DISTANCE_SQR;
                if (!far && ++waitTicks < NEAR_PICKUP_TICKS) return;
                if (dropped == null) { pause(client, "error.no_lecterns", workstation.block.getName()); return; }
                if (!cfg.autoPickup) { pause(client, "pickup.out_of_range", workstation.block.getName()); return; }
                beginItemWalk(player, dropped.getId());
            }
            case WALK_TO_ITEM -> {
                if (HotbarUtil.find(player, workstation.block.asItem()) != HotbarUtil.Location.NONE) {
                    stepClear(player, "status.walking_back"); return;
                }
                var item = level.getEntity(walkItemId);
                if (!(item instanceof net.minecraft.world.entity.item.ItemEntity) || !item.isAlive()) {
                    var other = findDropped(player, level); // picked up by something else, merged or despawned
                    if (other == null) { pause(client, "pickup.item_gone"); return; }
                    walkItemId = other.getId(); item = other;
                }
                if (++walkTicks > MAX_WALK_TICKS || pathMisses > 40) { pause(client, "pickup.unreachable"); return; }
                follow(client, player, level, BlockPos.containing(item.position()), 0.8);
            }
            case WALK_BACK -> {
                if (anchor == null) rememberHome(player);
                if (returnGoal == null) returnGoal = anchor;
                if (++walkTicks > MAX_WALK_TICKS || pathMisses > 40) { pause(client, "pickup.cannot_return"); return; }
                if (!follow(client, player, level, returnGoal, HOME_TOLERANCE)) return;
                if (returnGoal.equals(anchor) && PlacementClearance.blocks(player.getBoundingBox(), workstationPos)) {
                    returnGoal = neighborClearOfWorkstation(level, anchor);
                    routeGoal = null;
                    walkTicks = 0;
                    return;
                }
                releaseMovement(client);
                player.setYRot(homeYaw); player.setYHeadRot(homeYaw); player.setXRot(homePitch);
                returnGoal = null;
                setState(RerollState.PLACE_LECTERN, "status.attempt", 10, stats.attempts() + 1);
            }
            default -> pause(client, "error.unknown_state", state);
        }
    }

    /** The dropped workstation item nearest the player, searched around the workstation spot. */
    private net.minecraft.world.entity.item.ItemEntity findDropped(LocalPlayer player, ClientLevel level) {
        if (workstationPos == null) return null;
        var item = workstation.block.asItem();
        return level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(workstationPos).inflate(ITEM_SEARCH_RADIUS),
                        e -> e.isAlive() && HotbarUtil.matches(e.getItem(), item))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
    }

    /**
     * Walks the next block of a path to {@code goal}. A wall makes a new path around it.
     * Jump is only for a one-block step up. Returns true on the marked center.
     */
    private boolean follow(Minecraft client, LocalPlayer player, ClientLevel level, BlockPos goal, double tolerance) {
        Vec3 spot = BlockPath.center(goal);
        if (player.position().distanceToSqr(spot) <= tolerance * tolerance) {
            releaseMovement(client);
            return true;
        }
        if (walkStuck || route.isEmpty() || routeGoal == null || !routeGoal.equals(goal)) {
            route = BlockPath.find(BlockPos.containing(player.position()), goal, p -> standable(level, p), 16);
            routeGoal = goal;
            routeCursor = 0;
            walkStuck = false;
            stuckTicks = 0;
            lastWalkPos = null;
            if (route.isEmpty()) pathMisses++;
            else pathMisses = 0;
        }
        if (route.isEmpty()) return false;
        BlockPos here = BlockPos.containing(player.position());
        while (routeCursor < route.size() - 1 && route.get(routeCursor).equals(here)) routeCursor++;
        BlockPos next = route.get(Math.min(routeCursor, route.size() - 1));
        boolean last = next.equals(goal);
        walkToward(client, player, BlockPath.center(next), last ? tolerance : 0.35, next.getY() > here.getY());
        return false;
    }

    private boolean standable(ClientLevel level, BlockPos feet) {
        return !blocksMove(level, feet) && !blocksMove(level, feet.above()) && blocksMove(level, feet.below());
    }

    private boolean blocksMove(ClientLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
    }

    /** A neighbor of the mark, on the mark's side of the workstation, that the body can stand in. */
    private BlockPos neighborClearOfWorkstation(ClientLevel level, BlockPos mark) {
        int dx = Integer.signum(mark.getX() - workstationPos.getX());
        int dz = Integer.signum(mark.getZ() - workstationPos.getZ());
        if (dx == 0 && dz == 0) dz = 1;
        BlockPos preferred = mark.offset(dx, 0, dz);
        if (standable(level, preferred)) return preferred;
        for (BlockPos next : List.of(mark.north(), mark.south(), mark.east(), mark.west()))
            if (standable(level, next)) return next;
        return mark;
    }

    /** Faces the next path block and holds forward. No sneak-jump into a wall. */
    private void walkToward(Minecraft client, LocalPlayer player, Vec3 target, double tolerance, boolean stepUp) {
        double dx = target.x - player.getX(), dz = target.z - player.getZ();
        client.options.keyLeft.setDown(false);
        client.options.keyRight.setDown(false);
        client.options.keyShift.setDown(false);
        client.options.keyJump.setDown(stepUp && player.onGround());
        if (Math.sqrt(dx * dx + dz * dz) <= tolerance) return;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        player.setYRot(yaw); player.setYHeadRot(yaw);
        if (lastWalkPos != null && player.position().distanceToSqr(lastWalkPos) < 0.0004) {
            if (++stuckTicks >= 12) walkStuck = true;
        } else stuckTicks = 0;
        lastWalkPos = player.position();
        client.options.keyUp.setDown(true);
    }

    private void resetStuck() { lastWalkPos = null; stuckTicks = 0; walkStuck = false; routeGoal = null; route = List.of(); }

    /** Marks the center of the block the player is standing in. Later walks return to this mark. */
    private void rememberHome(LocalPlayer player) {
        anchor = BlockPos.containing(player.position());
        homePos = BlockPath.center(anchor);
        returnGoal = null;
        homeYaw = player.getYRot();
        homePitch = player.getXRot();
    }

    private void beginItemWalk(LocalPlayer player, int itemId) {
        if (anchor == null) rememberHome(player);
        walkItemId = itemId;
        walkTicks = 0;
        pathMisses = 0;
        resetStuck();
        setState(RerollState.WALK_TO_ITEM, "status.walking_to_item", 0, workstation.block.getName());
    }

    private void stepClear(LocalPlayer player, String key) {
        if (anchor == null) rememberHome(player);
        returnGoal = anchor;
        walkTicks = 0;
        pathMisses = 0;
        resetStuck();
        setState(RerollState.WALK_BACK, key, 0);
    }

    private void releaseMovement(Minecraft client) {
        client.options.keyUp.setDown(false);
        client.options.keyShift.setDown(false);
        client.options.keyJump.setDown(false);
        client.options.keyLeft.setDown(false);
        client.options.keyRight.setDown(false);
    }
}
