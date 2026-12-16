package com.joplayx.client.config;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.state.RerollState;
import com.joplayx.client.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/**
 * Search list. Each search is a card with its icon, limit, saved best offer and status;
 * editing lives on a separate screen so rows never overlap the footer.
 */
public class EnchantTargetListScreen extends Screen {
    private static final int ROW_HEIGHT = 34, HEADER = 46, FOOTER = 96;
    private static final int GOLD = 0xFFFFC857, MUTED = 0xFFA8B0BA, TEXT = 0xFFF2F2F2;
    private final Screen parent;
    private TargetList list;
    private Button resumeButton;
    private double savedScroll;
    private Runnable pending;

    public EnchantTargetListScreen(Screen parent) { super(Text.tr("screen.title")); this.parent = parent; }

    /** Status colour shared by the card stripe and the status label. */
    static int statusColor(SearchTarget.Status status) {
        return switch (status) {
            case ACTIVE -> 0xFFFFC857;
            case FOUND -> 0xFF7EE08A;
            case ACQUIRED -> 0xFF7FC4F0;
            case IGNORED -> 0xFF8A8F96;
        };
    }

    @Override protected void init() {
        VillagerRerollClient.CONTROLLER.pauseForConfig(minecraft);
        var cfg = RerollerConfig.get();
        list = addRenderableWidget(new TargetList(width, Math.max(ROW_HEIGHT, height - HEADER - FOOTER), HEADER));
        for (var target : cfg.targets) list.add(target);
        list.setScrollAmount(savedScroll);

        // Top bar: workstation selector, then quick toggles for the helpers people change most.
        int toggle = 74, gap = 4, right = width - 8;
        addButton("hud.move", right - toggle, 20, toggle, () -> minecraft.gui.setScreen(new HudPositionScreen(this)));
        addToggle("toggle.outline", cfg.highlightVillager, right - 2 * toggle - gap, toggle,
                v -> cfg.highlightVillager = v, "option.highlight.desc");
        addToggle("toggle.pickup", cfg.autoPickup, right - 3 * toggle - 2 * gap, toggle,
                v -> cfg.autoPickup = v, "option.auto_pickup.desc");
        var station = Workstation.from(cfg.workstation);
        int stationWidth = Math.max(80, right - 3 * toggle - 3 * gap - 8);
        var stationButton = addRenderableWidget(Button.builder(Text.tr("list.workstation", station.block.getName()), b -> {
            var next = Workstation.values()[(station.ordinal() + 1) % Workstation.values().length];
            cfg.workstation = next.id;
            cfg.clearLecternPos(); QuickSetup.clear();
            RerollerConfig.save();
            pending = this::rebuildWidgets;
        }).bounds(28, 20, stationWidth - 20, 20).build());
        stationButton.setTooltip(Tooltip.create(Text.tr("list.workstation.tooltip")));

        // Footer, grouped by purpose: add searches, manage setup, run.
        int w = (width - 16 - gap * 2) / 3, col2 = 8 + w + gap, col3 = 8 + 2 * (w + gap);
        int row1 = height - 92, row2 = height - 68, row3 = height - 44;
        addButton("button.add_enchantment", 8, row1, w, () -> add(SearchTarget.Kind.ENCHANTMENT))
                .active = station == Workstation.LECTERN;
        addButton("button.add_item", col2, row1, w, () -> add(SearchTarget.Kind.ITEM));
        addButton("wishlists.title", col3, row1, w, () -> minecraft.gui.setScreen(new WishlistsScreen(this)));
        addButton("setup.title", 8, row2, w, () -> { minecraft.gui.setScreen(null); QuickSetup.fromCrosshair(minecraft); });
        addButton("results.title", col2, row2, w, () -> minecraft.gui.setScreen(new FoundTradeScreen(this)))
                .active = cfg.targets.stream().anyMatch(t -> t.bestPrice >= 0);
        addButton("button.more_settings_short", col3, row2, w, () -> minecraft.gui.setScreen(RerollerConfigScreen.create(this)));
        resumeButton = addButton("session.resume", 8, row3, w, () -> {
            minecraft.gui.setScreen(null); VillagerRerollClient.CONTROLLER.resume(minecraft);
        });
        resumeButton.active = minecraft.player != null;
        addButton("session.new", col2, row3, w, () -> {
            minecraft.gui.setScreen(null); VillagerRerollClient.CONTROLLER.newSession(minecraft);
        }).active = minecraft.player != null;
        addButton("button.done", col3, row3, w, this::onClose);
    }

    private Button addButton(String key, int x, int y, int w, Runnable action) {
        var button = addRenderableWidget(Button.builder(Text.tr(key), b -> pending = action).bounds(x, y, w, 20).build());
        if (key.equals("session.resume")) button.setTooltip(Tooltip.create(Component.literal(VillagerRerollClient.CONTROLLER.getStatusMessage())));
        return button;
    }

    private void addToggle(String key, boolean value, int x, int w, java.util.function.Consumer<Boolean> setter, String tooltip) {
        var button = addRenderableWidget(Button.builder(Text.tr(key, Text.tr(value ? "cmd.on" : "cmd.off")), b -> pending = () -> {
            setter.accept(!value); RerollerConfig.save(); rebuildWidgets();
        }).bounds(x, 20, w, 20).build());
        button.setTooltip(Tooltip.create(Text.tr(tooltip)));
    }

    private void add(SearchTarget.Kind kind) {
        minecraft.gui.setScreen(new TradePickerScreen(this, kind == SearchTarget.Kind.ENCHANTMENT));
    }

    @Override public void tick() {
        if (pending != null) { var action = pending; pending = null; action.run(); }
    }
    @Override public void removed() { if (list != null) savedScroll = list.scrollAmount(); }
    @Override public void onClose() { RerollerConfig.save(); minecraft.gui.setScreen(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        var c = VillagerRerollClient.CONTROLLER;
        var cfg = RerollerConfig.get();
        g.text(font, title, 8, 6, GOLD);

        // Session chip on the right of the title row.
        var state = c.getState();
        String chip = Text.str(state == RerollState.FOUND ? "hud.found" : state == RerollState.IDLE ? "list.idle" : "hud.paused");
        int chipColor = state == RerollState.FOUND ? 0xFF7EE08A : state == RerollState.IDLE ? MUTED : 0xFFE7C67A;
        int chipWidth = font.width(chip) + 12;
        g.fill(width - 8 - chipWidth, 4, width - 8, 16, 0xA0101418);
        g.fill(width - 8 - chipWidth, 4, width - 8 - chipWidth + 2, 16, chipColor);
        g.text(font, chip, width - 2 - chipWidth + 2, 6, chipColor);

        // Workstation icon in front of its selector.
        var station = Workstation.from(cfg.workstation);
        g.fill(6, 20, 26, 40, 0x80101418);
        // Item stacks need loaded registries, which the main menu does not have yet.
        if (minecraft.level != null) g.item(new ItemStack(station.block.asItem()), 8, 22);

        if (cfg.targets.isEmpty()) {
            int mid = HEADER + (height - HEADER - FOOTER) / 2;
            g.centeredText(font, Text.tr("list.empty"), width / 2, mid - 10, TEXT);
            g.centeredText(font, Text.tr("list.empty_hint"), width / 2, mid + 4, MUTED);
        }

        // A green frame marks the main action.
        if (resumeButton != null && resumeButton.active) {
            int x = resumeButton.getX() - 1, y = resumeButton.getY() - 1, r = resumeButton.getRight() + 1, b = resumeButton.getBottom() + 1;
            g.fill(x, y, r, y + 1, 0xFF7EE08A); g.fill(x, b - 1, r, b, 0xFF7EE08A);
            g.fill(x, y, x + 1, b, 0xFF7EE08A); g.fill(r - 1, y, r, b, 0xFF7EE08A);
        }

        String stats = state == RerollState.PAUSED ? c.getStatusMessage()
                : Text.str("session.stats", c.getAttempts(), c.getElapsedSeconds());
        g.text(font, font.plainSubstrByWidth(stats, width - 16), 8, height - 16, MUTED);
    }

    private class TargetList extends ContainerObjectSelectionList<TargetRow> {
        TargetList(int w, int h, int y) { super(EnchantTargetListScreen.this.minecraft, w, h, y, ROW_HEIGHT); }
        void add(RerollerConfig.EnchantTarget t) { addEntry(new TargetRow(t)); }
        @Override public int getRowWidth() { return Math.min(520, width - 32); }
    }

    private class TargetRow extends ContainerObjectSelectionList.Entry<TargetRow> {
        private final RerollerConfig.EnchantTarget target;
        private final Button edit, remove;
        TargetRow(RerollerConfig.EnchantTarget target) {
            this.target = target;
            edit = Button.builder(Text.tr("button.edit"), b -> pending = () ->
                    minecraft.gui.setScreen(new TargetEditScreen(EnchantTargetListScreen.this, target))).bounds(0, 0, 48, 20).build();
            remove = Button.builder(Text.tr("button.remove"), b -> pending = () -> {
                savedScroll = list.scrollAmount();
                RerollerConfig.get().targets.remove(target); RerollerConfig.save(); rebuildWidgets();
            }).bounds(0, 0, 56, 20).build();
        }

        @Override public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            int x = getContentX(), y = getContentY(), w = getContentWidth(), h = ROW_HEIGHT - 4;
            int color = statusColor(target.status);
            g.fill(x - 2, y - 1, x + w + 2, y + h, hovered ? 0x70303840 : 0x50101418);
            g.fill(x - 2, y - 1, x, y + h, color);

            boolean book = target.kind == SearchTarget.Kind.ENCHANTMENT;
            var icon = SearchNames.item(book ? "minecraft:enchanted_book" : target.itemId);
            if (!icon.isEmpty()) g.item(icon, x + 4, y + 6);

            int textX = x + 26, buttonsX = x + w - 108, textWidth = Math.max(20, buttonsX - textX - 6);
            edit.setX(buttonsX); edit.setY(y + 5);
            remove.setX(buttonsX + 52); remove.setY(y + 5);

            String name = target.targetId().isBlank() ? Text.str("hud.not_set_short") : SearchNames.target(target);
            if (!book) name = target.minQuantity + " × " + name;
            String status = Text.str("hud.target." + target.status.name().toLowerCase(Locale.ROOT));
            int statusWidth = font.width(status);
            g.text(font, font.plainSubstrByWidth(name, Math.max(10, textWidth - statusWidth - 8)), textX, y + 4, TEXT);
            g.text(font, status, textX + textWidth - statusWidth, y + 4, color);

            String payment = SearchNames.name(book ? "minecraft:emerald" : target.paymentItemId, false);
            String detail = Text.str("hud.limit_short", target.maxEmeraldCost + " " + payment);
            if (book) {
                var range = EnchantmentTiers.lookup(target.enchantmentId);
                if (range != null) detail = Text.str(range.single() ? "tier.single" : "tier.range", range.min(), range.max()) + "  ·  " + detail;
            }
            if (target.bestPrice >= 0) detail += "  ·  " + Text.str("hud.best_short", target.bestPrice + " " + payment);
            g.text(font, font.plainSubstrByWidth(detail, textWidth), textX, y + 16, MUTED);

            edit.extractRenderState(g); remove.extractRenderState(g);
        }
        @Override public List<? extends GuiEventListener> children() { return List.of(edit, remove); }
        @Override public List<? extends NarratableEntry> narratables() { return List.of(edit, remove); }
    }
}
