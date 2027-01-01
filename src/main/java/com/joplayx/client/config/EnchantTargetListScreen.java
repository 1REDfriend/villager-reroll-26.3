package com.joplayx.client.config;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.input.*;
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
    private static final int ROW_HEIGHT = 34, HEADER = 52, FOOTER = 72;
    private static final int MUTED = Ui.MUTED, TEXT = Ui.TEXT;
    private final Screen parent;
    private TargetList list;
    private Button resumeButton;
    private double savedScroll;
    private boolean paired;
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
        // Opened next to a villager: start with its profession, so new searches fit it.
        var nearby = paired || QuickSetup.hasSelection() ? null : NearbyVillagers.focus(minecraft);
        if (nearby != null && NearbyVillagers.employed(nearby) && QuickSetup.eligible(nearby)) QuickSetup.pairWorkstation(minecraft, nearby);
        paired = true;
        list = addRenderableWidget(new TargetList(width, Math.max(ROW_HEIGHT, height - HEADER - FOOTER), HEADER));
        for (var target : cfg.targets) list.add(target);
        list.setScrollAmount(savedScroll);

        // Villager card: who is selected, and one button to change it.
        int gap = 4;
        addButton("list.change_villager", width - 8 - 74, 24, 74, () -> minecraft.gui.setScreen(new SetupScreen(this, NearbyVillagers.focus(minecraft))))
                .active = minecraft.player != null;
        var station = Workstation.from(cfg.workstation);
        var stationButton = addRenderableWidget(Button.builder(station.block.getName(), b -> {
            var next = Workstation.values()[(station.ordinal() + 1) % Workstation.values().length];
            cfg.workstation = next.id;
            cfg.clearLecternPos(); QuickSetup.clear();
            RerollerConfig.save();
            pending = this::rebuildWidgets;
        }).bounds(width - 8 - 74 - gap - 84, 24, 84, 20).build());
        stationButton.setTooltip(Tooltip.create(Text.tr("list.workstation.tooltip")));

        // Footer: edit the list on the first row, run it on the second.
        int w = (width - 16 - gap * 3) / 4, row1 = height - 66, row2 = height - 42;
        addButton("list.add", 8, row1, w, () -> minecraft.gui.setScreen(new TradePickerScreen(this, station == Workstation.LECTERN)));
        addButton("wishlists.title", 8 + w + gap, row1, w, () -> minecraft.gui.setScreen(new WishlistsScreen(this)));
        addButton("results.title", 8 + 2 * (w + gap), row1, w, () -> minecraft.gui.setScreen(new FoundTradeScreen(this)))
                .active = cfg.targets.stream().anyMatch(t -> t.bestPrice >= 0);
        addButton("button.more_settings_short", 8 + 3 * (w + gap), row1, w, () -> minecraft.gui.setScreen(RerollerConfigScreen.create(this)));
        boolean started = VillagerRerollClient.CONTROLLER.getState() != RerollState.IDLE;
        resumeButton = addButton(started ? "session.resume" : "session.start", 8, row2, 2 * w + gap, () -> {
            minecraft.gui.setScreen(null); VillagerRerollClient.CONTROLLER.resume(minecraft);
        });
        resumeButton.active = minecraft.player != null && cfg.targets.stream().anyMatch(t -> t.status != SearchTarget.Status.IGNORED);
        var fresh = addButton("session.new", 8 + 2 * (w + gap), row2, w, () -> {
            minecraft.gui.setScreen(null); VillagerRerollClient.CONTROLLER.newSession(minecraft);
        });
        fresh.active = minecraft.player != null && started;
        fresh.setTooltip(Tooltip.create(Text.tr("session.new.tooltip")));
        addButton("button.done", 8 + 3 * (w + gap), row2, w, this::onClose);
    }

    private Button addButton(String key, int x, int y, int w, Runnable action) {
        var button = addRenderableWidget(Button.builder(Text.tr(key), b -> pending = action).bounds(x, y, w, 20).build());
        return button;
    }

    @Override public void tick() {
        if (pending != null) { var action = pending; pending = null; action.run(); }
    }
    @Override public void removed() { if (list != null) savedScroll = list.scrollAmount(); }
    @Override public void onClose() { RerollerConfig.save(); minecraft.gui.setScreen(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Ui.frame(g, font, title, width, height);
        Ui.card(g, 6, 22, width - 12, 24);
        super.extractRenderState(g);
        var c = VillagerRerollClient.CONTROLLER;
        var cfg = RerollerConfig.get();

        // Session state on the right of the title bar.
        var state = c.getState();
        String chip = Text.str(state == RerollState.FOUND ? "hud.found" : state == RerollState.IDLE ? "list.idle" : "list.paused");
        g.text(font, chip, width - 10 - font.width(chip), 6, state == RerollState.FOUND ? Ui.GREEN : state == RerollState.IDLE ? MUTED : 0xFFE7C67A);

        // Item stacks need loaded registries, which the main menu does not have yet.
        if (minecraft.level != null) g.item(new ItemStack(Workstation.from(cfg.workstation).block.asItem()), 10, 26);
        var villager = QuickSetup.selected(minecraft);
        boolean locked = villager != null;
        if (!locked) villager = NearbyVillagers.focus(minecraft);
        int textWidth = width - 8 - 74 - 4 - 84 - 30 - 6;
        String name = villager == null ? Text.str("list.no_villager") : NearbyVillagers.name(villager) + (locked ? " · " + Text.str("nearby.locked") : "");
        String detail = villager == null ? Text.str("list.no_villager_hint", Shortcuts.label(Shortcut.SELECT_VILLAGER))
                : !locked ? NearbyVillagers.distance(minecraft, villager).getString()
                : cfg.lecternPos() == null ? Text.str("list.no_workstation") : cfg.lecternPos().toShortString();
        Ui.text(g, font, name, 30, 25, textWidth, TEXT);
        Ui.text(g, font, detail, 30, 35, textWidth, MUTED);

        if (cfg.targets.isEmpty()) {
            int mid = HEADER + (height - HEADER - FOOTER) / 2;
            g.centeredText(font, Text.tr("list.empty"), width / 2, mid - 10, TEXT);
            g.centeredText(font, Text.tr("list.empty_hint"), width / 2, mid + 4, MUTED);
        }
        Ui.primary(g, resumeButton);
        String stats = state == RerollState.PAUSED ? c.getStatusMessage()
                : state == RerollState.IDLE ? Text.str("list.keys", Shortcuts.label(Shortcut.START_STOP), Shortcuts.label(Shortcut.EMERGENCY_STOP))
                : Text.str("session.stats", c.getAttempts(), c.getElapsedSeconds());
        Ui.text(g, font, stats, 8, height - 16, width - 16, MUTED);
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
            remove = Button.builder(Component.literal("✕"), b -> pending = () -> {
                savedScroll = list.scrollAmount();
                RerollerConfig.get().targets.remove(target); RerollerConfig.save(); rebuildWidgets();
            }).bounds(0, 0, 20, 20).build();
            remove.setTooltip(Tooltip.create(Text.tr("button.remove")));
        }

        @Override public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            int x = getContentX(), y = getContentY(), w = getContentWidth(), h = ROW_HEIGHT - 4;
            int color = statusColor(target.status);
            g.fill(x - 2, y - 1, x + w + 2, y + h, hovered ? 0x70303840 : 0x50101418);
            g.fill(x - 2, y - 1, x, y + h, color);

            boolean book = target.kind == SearchTarget.Kind.ENCHANTMENT;
            var icon = SearchNames.item(book ? "minecraft:enchanted_book" : target.itemId);
            if (!icon.isEmpty()) g.item(icon, x + 4, y + 6);

            int textX = x + 26, buttonsX = x + w - 74, textWidth = Math.max(20, buttonsX - textX - 6);
            edit.setX(buttonsX); edit.setY(y + 5);
            remove.setX(buttonsX + 52); remove.setY(y + 5);

            String name = target.targetId().isBlank() ? Text.str("hud.not_set_short") : SearchNames.target(target);
            if (!book) name = target.minQuantity + " × " + name;
            String status = Text.str("hud.target." + target.status.name().toLowerCase(Locale.ROOT));
            int statusWidth = font.width(status);
            Ui.text(g, font, name, textX, y + 4, Math.max(10, textWidth - statusWidth - 8), TEXT);
            g.text(font, status, textX + textWidth - statusWidth, y + 4, color);

            String payment = SearchNames.name(book ? "minecraft:emerald" : target.paymentItemId, false);
            String detail = Text.str("hud.limit_short", target.maxEmeraldCost + " " + payment);
            if (target.bestPrice >= 0) detail += "  ·  " + Text.str("hud.best_short", target.bestPrice + " " + payment);
            Ui.text(g, font, detail, textX, y + 16, textWidth, MUTED);

            edit.extractRenderState(g); remove.extractRenderState(g);
        }
        @Override public List<? extends GuiEventListener> children() { return List.of(edit, remove); }
        @Override public List<? extends NarratableEntry> narratables() { return List.of(edit, remove); }
    }
}
