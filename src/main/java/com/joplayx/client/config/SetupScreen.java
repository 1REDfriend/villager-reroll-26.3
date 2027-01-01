package com.joplayx.client.config;

import com.joplayx.client.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Manual selection: one card per nearby villager. The chosen one is outlined in the world beside the panel. */
public class SetupScreen extends Screen {
    private static final int ROW = 30, TOP = 24, SEARCH_DISTANCE = 8;
    private final Screen parent;
    private Villager selected;
    private List<QuickSetup.Candidate> stations = List.of();
    private int station;
    private Button stationButton, confirm;
    private Runnable pending;
    private String error = "";

    public SetupScreen(Screen parent, Villager preferred) {
        super(Text.tr("setup.title")); this.parent = parent; selected = preferred;
    }
    private int panelWidth() { return Math.min(250, width - 4); }

    @Override protected void init() {
        var villagers = minecraft.level == null ? List.<Villager>of() : NearbyVillagers.around(minecraft, SEARCH_DISTANCE);
        if (selected == null || !villagers.contains(selected))
            selected = villagers.stream().filter(QuickSetup::eligible).findFirst().orElse(null);
        int w = panelWidth(), half = (w - 16) / 2;
        var list = addRenderableWidget(new VillagerList(w - 4, Math.max(ROW, height - TOP - 78)));
        list.setX(4);
        for (var villager : villagers) list.add(villager);
        stationButton = addRenderableWidget(Button.builder(Component.empty(), b -> pending = () -> {
            station = (station + 1) % stations.size(); showStation();
        }).bounds(8, height - 50, w - 12, 20).build());
        confirm = addRenderableWidget(Button.builder(Text.tr("setup.confirm"), b -> pending = this::confirm).bounds(8, height - 26, half, 20).build());
        addRenderableWidget(Button.builder(Text.tr("button.cancel"), b -> pending = this::onClose).bounds(12 + half, height - 26, half, 20).build());
        select(selected);
    }
    private void select(Villager villager) {
        selected = villager; error = "";
        NearbyVillagers.preview(villager == null ? FocusPicker.NONE : villager.getId());
        stations = villager == null || !QuickSetup.eligible(villager) ? List.of() : QuickSetup.candidates(minecraft, villager);
        var best = villager == null || stations.isEmpty() ? null : QuickSetup.resolve(minecraft, villager);
        station = Math.max(0, stations.indexOf(best));
        showStation();
    }
    /** Which workstation goes with the villager. Clicking steps through the others nearby. */
    private void showStation() {
        boolean any = !stations.isEmpty();
        confirm.active = any;
        stationButton.setVisible(any);
        stationButton.active = stations.size() > 1;
        if (!any) return;
        var c = stations.get(station);
        stationButton.setMessage(Text.tr(stations.size() > 1 ? "setup.station_choice" : "setup.station",
                c.station().block.getName(), c.pos().toShortString(), station + 1, stations.size()));
        QuickSetup.preview(selected, c.pos());
    }
    private void confirm() {
        if (selected != null && !stations.isEmpty() && QuickSetup.confirm(minecraft, selected, stations.get(station)))
            minecraft.gui.setScreen(parent);
        else { rebuildWidgets(); error = Text.str("setup.changed"); }
    }
    @Override public void tick() { if (pending != null) { var action = pending; pending = null; action.run(); } }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean isInGameUi() { return true; }
    @Override public void removed() { NearbyVillagers.preview(FocusPicker.NONE); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    /** The world stays sharp, because the outline out there is what identifies the villager. */
    @Override public void extractBackground(GuiGraphicsExtractor g) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int w = panelWidth();
        Ui.frame(g, font, title, 2, 2, w, height - 4);
        super.extractRenderState(g);
        Ui.primary(g, confirm);
        String note = !error.isEmpty() ? error : selected == null ? Text.str("setup.none_nearby")
                : !QuickSetup.eligible(selected) ? Text.str("setup.ineligible") : stations.isEmpty() ? Text.str("setup.none")
                : Text.str(stations.size() > 1 ? "setup.check_marker" : "setup.note");
        Ui.text(g, font, note, 8, height - 64, w - 12, error.isEmpty() && confirm.active ? Ui.MUTED : Ui.GOLD);
    }

    private class VillagerList extends ObjectSelectionList<Row> {
        VillagerList(int w, int h) { super(SetupScreen.this.minecraft, w, h, TOP, ROW); }
        void add(Villager v) { addEntry(new Row(v)); }
        @Override public int getRowWidth() { return width - 16; }
        // Also reached with the arrow keys.
        @Override public void setSelected(Row row) {
            super.setSelected(row);
            if (row != null && row.villager != selected) pending = () -> select(row.villager);
        }
        @Override protected int scrollBarX() { return getX() + width - 6; }
    }
    private class Row extends ObjectSelectionList.Entry<Row> {
        private final Villager villager;
        Row(Villager villager) { this.villager = villager; }
        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) { pending = () -> select(villager); return true; }
        @Override public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            int x = getContentX(), y = getContentY(), w = getContentWidth(), h = ROW - 4;
            boolean chosen = villager == selected, usable = QuickSetup.eligible(villager);
            Ui.card(g, x, y, w, h);
            if (chosen || hovered) g.outline(x, y, w, h, chosen ? Ui.GREEN : Ui.MUTED);
            var job = NearbyVillagers.station(villager);
            if (job != null) g.item(new ItemStack(job.block.asItem()), x + 5, y + 5);
            String distance = NearbyVillagers.distance(minecraft, villager).getString();
            boolean locked = QuickSetup.selectedEntityId() == villager.getId();
            Ui.text(g, font, NearbyVillagers.name(villager) + (locked ? " · " + Text.str("nearby.locked") : ""),
                    x + 26, y + 4, w - 36 - font.width(distance), usable ? Ui.TEXT : Ui.MUTED);
            g.text(font, distance, x + w - 5 - font.width(distance), y + 4, Ui.MUTED);
            String state = usable ? Text.str(job == null ? "setup.state_unemployed" : "setup.state_ready")
                    : Text.str("nearby.trades_locked", villager.getVillagerData().level());
            Ui.text(g, font, state, x + 26, y + 15, w - 31, usable ? Ui.GREEN : Ui.RED);
        }
        @Override public Component getNarration() { return Component.literal(NearbyVillagers.name(villager)); }
    }
}
