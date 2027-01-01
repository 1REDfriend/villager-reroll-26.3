package com.joplayx.client.util;

import com.joplayx.client.config.RerollerConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import java.util.stream.Collectors;

/** The tools the player allows for breaking workstations, and getting the right one in hand. */
public final class Tools {
    private Tools() {}

    /**
     * A locked tool, recognised by what does not change with use: item, custom name and enchantments.
     * Slot and damage are where it was last seen, which tells two identical axes apart.
     */
    public static class Locked {
        public String item = "", name = "", enchantments = "";
        public int slot = -1, damage;
        /** Set before a use that can break the tool, so an identical one is not mistaken for it afterwards. */
        public boolean lastUse;

        boolean matches(ItemStack stack) {
            return !stack.isEmpty() && item.equals(id(stack)) && name.equals(customName(stack)) && enchantments.equals(enchantments(stack));
        }
        /** A fresh stack of the same item, for its icon, name and kind. */
        public ItemStack sample() {
            var id = Identifier.tryParse(item);
            return id == null || !BuiltInRegistries.ITEM.containsKey(id) ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(id));
        }
        /** Works in the main menu too, where item stacks cannot be made yet. */
        public String label() {
            var id = Identifier.tryParse(item);
            return !name.isEmpty() ? name : id == null || !BuiltInRegistries.ITEM.containsKey(id) ? item
                    : net.minecraft.network.chat.Component.translatable(BuiltInRegistries.ITEM.getValue(id).getDescriptionId()).getString();
        }
    }

    public static boolean isTool(ItemStack stack) { return stack.is(ItemTags.AXES) || stack.is(ItemTags.PICKAXES); }
    private static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }
    private static String customName(ItemStack stack) {
        var name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? "" : name.getString();
    }
    private static String enchantments(ItemStack stack) {
        return stack.getEnchantments().entrySet().stream()
                .map(e -> e.getKey().unwrapKey().map(k -> k.identifier().toString()).orElse("?") + " " + e.getIntValue())
                .sorted().collect(Collectors.joining(", "));
    }
    public static int left(ItemStack stack) { return stack.getMaxDamage() - stack.getDamageValue(); }

    /** The inventory slot of each locked tool, in the same order as the saved list. -1 when it is not carried. */
    public static List<Integer> lockedSlots(Player player) {
        var locks = RerollerConfig.get().lockedTools;
        var inv = player.getInventory();
        var result = new ArrayList<>(Collections.nCopies(locks.size(), -1));
        for (int i = 0; i < locks.size(); i++) {
            int slot = locks.get(i).slot;
            if (slot >= 0 && slot < Inventory.INVENTORY_SIZE && !result.contains(slot) && locks.get(i).matches(inv.getItem(slot))) result.set(i, slot);
        }
        for (int i = 0; i < locks.size(); i++) {
            var lock = locks.get(i);
            if (result.get(i) < 0 && !lock.lastUse) for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
                if (result.contains(slot) && result.get(i) != slot || !lock.matches(inv.getItem(slot))) continue;
                int best = result.get(i);
                if (best < 0 || Math.abs(inv.getItem(slot).getDamageValue() - lock.damage) < Math.abs(inv.getItem(best).getDamageValue() - lock.damage)) result.set(i, slot);
            }
            if (result.get(i) >= 0) { lock.slot = result.get(i); lock.damage = inv.getItem(lock.slot).getDamageValue(); }
        }
        return result;
    }

    public static void toggle(Player player, int slot) {
        var locks = RerollerConfig.get().lockedTools;
        int index = lockedSlots(player).indexOf(slot);
        if (index >= 0) locks.remove(index);
        else {
            var stack = player.getInventory().getItem(slot);
            if (!isTool(stack)) return;
            var lock = new Locked();
            lock.item = id(stack); lock.name = customName(stack); lock.enchantments = enchantments(stack);
            lock.slot = slot; lock.damage = stack.getDamageValue();
            locks.add(lock);
        }
        RerollerConfig.save();
    }

    /** Puts the tool for this block in the main hand, or says why none may be used. */
    public static ToolRules.Choice prepare(Minecraft mc, Player player, BlockState state) {
        var cfg = RerollerConfig.get();
        var inv = player.getInventory();
        // Creative mining costs no durability and never drops the block.
        boolean creative = player.getAbilities().instabuild;
        boolean lockApplies = !creative && cfg.lockedTools.stream().anyMatch(l -> l.sample().getDestroySpeed(state) > 1);
        var locked = lockApplies ? lockedSlots(player) : List.<Integer>of();
        var tools = new ArrayList<ToolRules.Tool>();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            var stack = inv.getItem(i);
            boolean wears = stack.isDamageableItem();
            tools.add(new ToolRules.Tool(i, stack.isEmpty() ? 1 : stack.getDestroySpeed(state),
                    creative || !state.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(state),
                    wears ? left(stack) : 0, wears ? stack.getMaxDamage() : 0, locked.contains(i)));
        }
        var choice = ToolRules.pick(tools, inv.selected, lockApplies, cfg.protectTools && !creative, cfg.toolLimitPercent);
        if (choice.result() != ToolRules.Result.OK) return choice;
        int slot = choice.slot();
        var lock = lockApplies ? cfg.lockedTools.get(locked.indexOf(slot)) : null;
        if (slot >= Inventory.SELECTION_SIZE) {
            if (mc.gameMode == null) return new ToolRules.Choice(ToolRules.Result.NONE, -1);
            int target = HotbarUtil.swapTarget(inv);
            mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot, target, ContainerInput.SWAP, player);
            slot = target;
            // Another locked tool may have been moved the other way.
            if (lock != null) lock.slot = slot;
        }
        if (lock != null) {
            var stack = inv.getItem(slot);
            boolean last = stack.isDamageableItem() && left(stack) <= 1;
            if (lock.lastUse != last) { lock.lastUse = last; RerollerConfig.save(); }
        }
        inv.selected = slot;
        return new ToolRules.Choice(ToolRules.Result.OK, slot);
    }
}
