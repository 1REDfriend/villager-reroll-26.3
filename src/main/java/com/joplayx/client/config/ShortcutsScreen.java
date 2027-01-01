package com.joplayx.client.config;

import com.joplayx.client.input.*;
import com.joplayx.client.util.Text;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.*;

/** Records any combination of up to four keys for each action, for example Ctrl + V + F3. */
public class ShortcutsScreen extends Screen {
    private static final int ROW = 32, TOP = 24;
    private final Screen parent;
    private final Map<Shortcut, String> warnings = new EnumMap<>(Shortcut.class);
    private final Set<String> recorded = new LinkedHashSet<>();
    private Shortcut recording;
    private boolean rebuild;

    public ShortcutsScreen(Screen parent) { super(Text.tr("shortcuts.title")); this.parent = parent; }
    public boolean recording() { return recording != null; }

    @Override protected void init() {
        warnings.clear();
        int buttonWidth = Math.min(150, (width - 24) / 2), left = width - 78 - buttonWidth;
        int y = TOP;
        for (var shortcut : Shortcut.values()) {
            var conflicts = Shortcuts.conflicts(minecraft, shortcut);
            if (!conflicts.isEmpty()) warnings.put(shortcut, Text.str("shortcuts.conflict", String.join(", ", conflicts)));
            Component label = recording == shortcut ? Component.literal("> " + (recorded.isEmpty() ? Text.str("shortcuts.press") : Shortcuts.label(recorded)) + " <")
                    : Component.literal(Shortcuts.label(shortcut));
            addRenderableWidget(Button.builder(label, b -> { recording = shortcut; recorded.clear(); rebuild = true; })
                    .bounds(left, y, buttonWidth, 20).build());
            var reset = addRenderableWidget(Button.builder(Text.tr("shortcuts.reset_short"), b -> { Shortcuts.set(shortcut, shortcut.defaults); rebuild = true; })
                    .bounds(width - 74, y, 42, 20).build());
            reset.setTooltip(Tooltip.create(Text.tr("shortcuts.reset", Shortcuts.label(shortcut.defaults))));
            reset.active = !Shortcuts.keys(shortcut).equals(shortcut.defaults);
            var clear = addRenderableWidget(Button.builder(Component.literal("✕"), b -> { Shortcuts.set(shortcut, List.of()); rebuild = true; })
                    .bounds(width - 30, y, 22, 20).build());
            clear.setTooltip(Tooltip.create(Text.tr("shortcuts.clear")));
            clear.active = !Shortcuts.keys(shortcut).isEmpty();
            y += ROW;
        }
        addRenderableWidget(Button.builder(Text.tr("button.done"), b -> onClose()).bounds(width / 2 - 75, height - 26, 150, 20).build());
    }

    /** Takes over the keyboard while recording. Letting go of the first key saves what was held. */
    public boolean record(InputConstants.Key key, int action) {
        boolean mouse = key.getType() == InputConstants.Type.MOUSE;
        // Left and right click stay usable for the buttons on this screen.
        if (mouse && (key.getValue() == InputConstants.MOUSE_BUTTON_LEFT || key.getValue() == InputConstants.MOUSE_BUTTON_RIGHT)) return false;
        if (action == InputConstants.PRESS) {
            if (key.getValue() == InputConstants.KEY_ESCAPE && !mouse) { recording = null; recorded.clear(); }
            else if (recorded.size() < Shortcuts.MAX_KEYS) recorded.add(key.getName());
            rebuild = true;
        } else if (action == InputConstants.RELEASE && recorded.contains(key.getName())) {
            Shortcuts.set(recording, List.copyOf(recorded));
            recording = null; recorded.clear(); rebuild = true;
        }
        return true;
    }

    @Override public void tick() { if (rebuild) { rebuild = false; rebuildWidgets(); } }
    @Override public void onClose() { recording = null; minecraft.gui.setScreen(parent); }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Ui.frame(g, font, title, width, height);
        super.extractRenderState(g);
        int y = TOP, textWidth = width - 90 - Math.min(150, (width - 24) / 2);
        for (var shortcut : Shortcut.values()) {
            Ui.text(g, font, Text.str("shortcut." + shortcut.id), 8, y + 6, textWidth, Ui.TEXT);
            if (warnings.containsKey(shortcut)) Ui.text(g, font, warnings.get(shortcut), 8, y + 21, width - 16, Ui.GOLD);
            y += ROW;
        }
        Ui.text(g, font, Text.str(recording() ? "shortcuts.recording" : "shortcuts.hint"), 8, height - 40, width - 16, Ui.MUTED);
    }
}
