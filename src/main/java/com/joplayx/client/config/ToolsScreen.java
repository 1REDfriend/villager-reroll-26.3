package com.joplayx.client.config;

import com.joplayx.client.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Lock one tool, several, or none. Each axe and pickaxe the player carries is one card. */
public class ToolsScreen extends Screen {
    private static final int ROW = 30, TOP = 36;
    private final Screen parent;
    private Runnable pending;
    private ToolList list;

    public ToolsScreen(Screen parent) { super(Text.tr("tools.title")); this.parent = parent; }

    @Override protected void init() {
        double scroll = list == null ? 0 : list.scrollAmount();
        list = addRenderableWidget(new ToolList(width - 8, height - TOP - 32));
        list.setX(4);
        var locks = RerollerConfig.get().lockedTools;
        if (minecraft.player != null) {
            var slots = Tools.lockedSlots(minecraft.player);
            var inv = minecraft.player.getInventory();
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++)
                if (Tools.isTool(inv.getItem(i))) list.add(new Row(inv.getItem(i), i, null, slots.contains(i)));
            for (int i = 0; i < slots.size(); i++) if (slots.get(i) < 0) list.add(new Row(locks.get(i).sample(), -1, locks.get(i), true));
        } else for (var lock : locks) list.add(new Row(ItemStack.EMPTY, -1, lock, true));
        list.setScrollAmount(scroll);
        int half = (width - 20) / 2;
        addRenderableWidget(Button.builder(Text.tr("tools.unlock_all"), b -> change(locks::clear)).bounds(8, height - 26, half, 20).build()).active = !locks.isEmpty();
        addRenderableWidget(Button.builder(Text.tr("button.done"), b -> onClose()).bounds(12 + half, height - 26, half, 20).build());
    }
    /** Runs after the click is handled, because it replaces the widgets. */
    private void change(Runnable action) { pending = () -> { action.run(); RerollerConfig.save(); rebuildWidgets(); }; }
    @Override public void tick() { if (pending != null) { var action = pending; pending = null; action.run(); } }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Ui.frame(g, font, title, width, height);
        super.extractRenderState(g);
        int locked = RerollerConfig.get().lockedTools.size();
        Ui.text(g, font, locked == 0 ? Text.str("tools.none_locked") : Text.str("tools.some_locked", locked), 8, 23, width - 16, locked == 0 ? Ui.MUTED : Ui.GREEN);
        if (list.children().isEmpty())
            g.centeredText(font, Text.tr(minecraft.player == null ? "tools.join_world" : "tools.empty"), width / 2, height / 2 - 4, Ui.MUTED);
    }

    private class ToolList extends ObjectSelectionList<Row> {
        ToolList(int w, int h) { super(ToolsScreen.this.minecraft, w, h, TOP, ROW); }
        void add(Row row) { addEntry(row); }
        @Override public int getRowWidth() { return Math.min(360, width - 16); }
        @Override protected int scrollBarX() { return getX() + width - 6; }
    }
    private class Row extends ObjectSelectionList.Entry<Row> {
        private final ItemStack stack;
        private final int slot;
        private final Tools.Locked missing;
        private final boolean locked;
        Row(ItemStack stack, int slot, Tools.Locked missing, boolean locked) { this.stack = stack; this.slot = slot; this.missing = missing; this.locked = locked; }

        private void toggle() {
            change(() -> {
                if (missing != null) RerollerConfig.get().lockedTools.remove(missing);
                else Tools.toggle(minecraft.player, slot);
            });
        }
        private String name() { return missing != null ? missing.label() : stack.getHoverName().getString(); }
        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) { toggle(); return true; }
        @Override public boolean keyPressed(KeyEvent event) {
            if (!event.isSelection()) return false;
            toggle();
            return true;
        }
        @Override public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            int x = getContentX(), y = getContentY(), w = getContentWidth(), h = ROW - 4;
            Ui.card(g, x, y, w, h);
            if (locked || hovered) g.outline(x, y, w, h, locked ? Ui.GREEN : Ui.MUTED);
            if (!stack.isEmpty()) g.item(stack, x + 5, y + 5);
            String chip = Text.str(locked ? "nearby.locked" : hovered ? "tools.click_to_lock" : "tools.not_locked");
            g.text(font, chip, x + w - 6 - font.width(chip), y + 4, locked ? Ui.GREEN : Ui.MUTED);
            Ui.text(g, font, name(), x + 26, y + 4, w - 40 - font.width(chip), missing != null ? Ui.MUTED : Ui.TEXT);
            if (missing != null) { Ui.text(g, font, Text.str(minecraft.player == null ? "tools.click_to_unlock" : "tools.missing"), x + 26, y + 15, w - 32, Ui.GOLD); return; }
            var cfg = RerollerConfig.get();
            int left = Tools.left(stack), max = stack.getMaxDamage();
            boolean worn = stack.isDamageableItem() && ToolRules.worn(left, max, cfg.protectTools, cfg.toolLimitPercent);
            String place = Text.str(slot < Inventory.SELECTION_SIZE ? "tools.hotbar" : "tools.inventory", slot + 1);
            String wear = !stack.isDamageableItem() ? Text.str("tools.unbreakable") : Text.str(worn ? "tools.at_limit" : "tools.durability", left, max, Math.round(left * 100.0 / max));
            g.text(font, place, x + w - 6 - font.width(place), y + 15, Ui.MUTED);
            Ui.text(g, font, wear, x + 26, y + 15, w - 40 - font.width(place), worn ? Ui.RED : Ui.MUTED);
        }
        @Override public Component getNarration() { return Component.literal(name()); }
    }
}
