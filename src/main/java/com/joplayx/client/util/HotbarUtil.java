package com.joplayx.client.util;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Hotbar slot management utilities.
 *
 * Inventory.selected is a public field in 26.1.2 — confirmed not in the
 * transitive access wideners (meaning it's already accessible).
 */
public class  HotbarUtil {

	private static final int MIN_DURABILITY = 10;

	public static boolean hasItemInHotbar(Player player, Item item) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).is(item)) return true;
		}
		return false;
	}

	/** Where a workstation item was found, so messages can say exactly what the mod saw. */
	public enum Location { HOTBAR, OFFHAND, INVENTORY, NONE }

	/**
	 * Matches by item instance first, then by registry id. The id fallback covers
	 * servers that rewrite item stacks (protocol translation plugins and the like),
	 * where the decoded stack can end up pointing at a different Item instance.
	 */
	public static boolean matches(ItemStack stack, Item item) {
		if (stack.isEmpty()) return false;
		if (stack.is(item)) return true;
		var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
		return id.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
	}

	public static Location find(Player player, Item item) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) if (matches(inv.getItem(i), item)) return Location.HOTBAR;
		if (matches(player.getOffhandItem(), item)) return Location.OFFHAND;
		for (int i = Inventory.SELECTION_SIZE; i < Inventory.INVENTORY_SIZE; i++) if (matches(inv.getItem(i), item)) return Location.INVENTORY;
		return Location.NONE;
	}

	public static int count(Player player, Item item) {
		Inventory inv = player.getInventory();
		int total = 0;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) if (matches(inv.getItem(i), item)) total += inv.getItem(i).getCount();
		if (matches(player.getOffhandItem(), item)) total += player.getOffhandItem().getCount();
		return total;
	}

	/**
	 * Gets the item ready to place and returns the hand to place it with, or null when
	 * the player has none. Hotbar first (selects that slot), then the offhand, then a
	 * stack deeper in the inventory is swapped into the hotbar.
	 */
	public static net.minecraft.world.InteractionHand prepare(net.minecraft.client.Minecraft mc, Player player, Item item) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) {
			if (matches(inv.getItem(i), item)) { inv.selected = i; return net.minecraft.world.InteractionHand.MAIN_HAND; }
		}
		if (matches(player.getOffhandItem(), item)) return net.minecraft.world.InteractionHand.OFF_HAND;
		if (mc.gameMode == null) return null;
		for (int i = Inventory.SELECTION_SIZE; i < Inventory.INVENTORY_SIZE; i++) {
			if (!matches(inv.getItem(i), item)) continue;
			int slot = swapTarget(inv);
			mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, i, slot,
					net.minecraft.world.inventory.ContainerInput.SWAP, player);
			inv.selected = slot;
			return net.minecraft.world.InteractionHand.MAIN_HAND;
		}
		return null;
	}

	/** An empty hotbar slot, otherwise one that does not hold a tool the reroller needs. */
	private static int swapTarget(Inventory inv) {
		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) if (inv.getItem(i).isEmpty()) return i;
		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) {
			ItemStack s = inv.getItem(i);
			if (!s.is(ItemTags.AXES) && !s.is(ItemTags.PICKAXES) && !s.isDamageableItem()) return i;
		}
		return inv.selected;
	}

	/** One line per non-empty hotbar slot plus the offhand, for /reroll debug. */
	public static String describe(Player player, Item highlight) {
		Inventory inv = player.getInventory();
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) append(sb, "slot " + i + (i == inv.selected ? "*" : ""), inv.getItem(i), highlight);
		append(sb, "offhand", player.getOffhandItem(), highlight);
		return sb.toString();
	}

	private static void append(StringBuilder sb, String label, ItemStack stack, Item highlight) {
		if (stack.isEmpty()) return;
		if (!sb.isEmpty()) sb.append('\n');
		sb.append(label).append(": ").append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))
				.append(" x").append(stack.getCount()).append(matches(stack, highlight) ? "  <-" : "");
	}

	public static void selectItem(Player player, Item item) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).is(item)) {
				inv.selected = i;
				return;
			}
		}
	}

	public static void selectBestAxe(Player player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).is(ItemTags.AXES)) {
				inv.selected = i;
				return;
			}
		}
		// No axe found — leave current slot as-is
	}

    /** Returns false when breaking the block would ruin a tool or lose the block's drop. */
    public static boolean selectBestTool(Player player, net.minecraft.world.level.block.state.BlockState state) {
        Inventory inv = player.getInventory();
        int current = inv.selected;
        int best = -1;
        float speed = -1;
        if (usable(player, inv.getItem(current), state)) { best = current; speed = inv.getItem(current).getDestroySpeed(state); }
        for (int i = 0; i < 9; i++) {
            float candidate = inv.getItem(i).getDestroySpeed(state);
            if (candidate > speed && usable(player, inv.getItem(i), state)) { best = i; speed = candidate; }
        }
        if (best < 0) return false;
        inv.selected = best;
        return true;
    }

    private static boolean usable(Player player, ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        // Creative mining costs no durability and never drops the block.
        if (player.getAbilities().instabuild) return true;
        if (state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state)) return false;
        return !isLowDurability(stack);
    }

	public static boolean isLowDurability(ItemStack stack) {
		if (stack.isEmpty() || !stack.isDamageableItem()) return false;
		return (stack.getMaxDamage() - stack.getDamageValue()) <= MIN_DURABILITY;
	}
}
