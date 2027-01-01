package com.joplayx.client.input;

import com.joplayx.VillagerReroll;
import com.joplayx.client.config.RerollerConfig;
import com.joplayx.client.config.ShortcutsScreen;
import com.joplayx.client.util.Text;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Key combinations such as Ctrl + V + F3, set on the mod's own shortcut screen. Minecraft's Controls
 * screen can only hold one key per action, and the old single-key default collided with Advancements.
 */
public final class Shortcuts {
    public static final int MAX_KEYS = 4;
    private static final Set<String> pressed = new LinkedHashSet<>();
    /** Keys vanilla never saw being pressed, so it must not see them repeat or be let go either. */
    private static final Set<String> swallowed = new HashSet<>();
    private static final Deque<Shortcut> fired = new ArrayDeque<>();
    private Shortcuts() {}

    public static List<String> keys(Shortcut shortcut) {
        return RerollerConfig.get().shortcuts.getOrDefault(shortcut.id, shortcut.defaults);
    }
    public static void set(Shortcut shortcut, List<String> keys) {
        // Only changes are stored, so an untouched shortcut follows the mod's default.
        if (keys.equals(shortcut.defaults)) RerollerConfig.get().shortcuts.remove(shortcut.id);
        else RerollerConfig.get().shortcuts.put(shortcut.id, List.copyOf(keys));
        RerollerConfig.save();
    }
    public static String label(Shortcut shortcut) { return label(keys(shortcut)); }
    public static String label(Collection<String> keys) {
        if (keys.isEmpty()) return Text.str("shortcuts.none");
        return keys.stream().map(k -> keyText(k, InputConstants.getKey(k).getDisplayName().getString())).collect(Collectors.joining(" + "));
    }
    /** With a Thai or Russian layout active the game names J after that layout's letter, so the Latin letter is shown instead. */
    static String keyText(String name, String display) {
        if (display.length() != 1) return display;
        String latin = name.substring(name.lastIndexOf('.') + 1);
        return (display.charAt(0) > 127 && latin.length() == 1 ? latin : display).toUpperCase(Locale.ROOT);
    }

    /** Called for every key and mouse button. Returns true when vanilla must not handle the event. */
    public static boolean onInput(Minecraft mc, InputConstants.Key key, int action) {
        String name = key.getName();
        if (mc.gui.screen() instanceof ShortcutsScreen screen && screen.recording()) {
            if (action == InputConstants.RELEASE) { pressed.remove(name); swallowed.remove(name); }
            boolean taken = screen.record(key, action);
            if (taken && action == InputConstants.PRESS) swallowed.add(name);
            return taken;
        }
        if (action == InputConstants.RELEASE) { pressed.remove(name); return swallowed.remove(name); }
        if (action != InputConstants.PRESS) return swallowed.contains(name);
        // Losing window focus can hide a release, so keys that are no longer down are dropped here.
        pressed.removeIf(k -> InputConstants.getKey(k).getType() == InputConstants.Type.KEYBOARD
                && !InputConstants.isKeyDown(InputConstants.getKey(k).getValue()));
        pressed.add(name);
        if (mc.gui.screen() != null || mc.player == null) return false;
        var combos = new LinkedHashMap<String, List<String>>();
        for (var shortcut : Shortcut.values()) combos.put(shortcut.id, keys(shortcut));
        String match = ShortcutMatcher.match(combos, pressed, name);
        if (match == null) return false;
        fired.add(Shortcut.byId(match));
        // A combination is deliberate, so it takes priority over what its last key does on its own.
        if (combos.get(match).size() < 2) return false;
        swallowed.add(name);
        return true;
    }
    /** True when the held keys include Minecraft's debug key, whose release would open the F3 screen. */
    public static boolean holdsDebugKey(Minecraft mc) { return pressed.contains(mc.options.keyDebugModifier.saveString()); }

    /** The next shortcut pressed since the last tick, or null. */
    public static Shortcut poll() { return fired.poll(); }

    /** What else reacts to these keys. Combinations override vanilla, so only single keys can collide with it. */
    public static List<String> conflicts(Minecraft mc, Shortcut shortcut) {
        var keys = keys(shortcut);
        var result = new ArrayList<String>();
        if (keys.isEmpty()) return result;
        for (var other : Shortcut.values())
            if (other != shortcut && new HashSet<>(keys(other)).equals(new HashSet<>(keys))) result.add(Text.str("shortcut." + other.id));
        if (keys.size() == 1) for (var mapping : mc.options.keyMappings)
            if (!mapping.getName().startsWith("key.debug.") && mapping.saveString().equals(keys.getFirst()))
                result.add(Component.translatable(mapping.getName()).getString());
        return result;
    }

    /** Drops unknown key names from a hand-edited file. */
    public static Map<String, List<String>> normalize(Map<String, List<String>> stored) {
        var result = new LinkedHashMap<String, List<String>>();
        if (stored != null) stored.forEach((id, keys) -> {
            if (Shortcut.byId(id) == null || keys == null) return;
            var valid = keys.stream().filter(Objects::nonNull).distinct().filter(Shortcuts::known).limit(MAX_KEYS).toList();
            if (valid.size() == keys.size()) result.put(id, valid);
        });
        return result;
    }
    private static boolean known(String name) {
        try { return !InputConstants.getKey(name).equals(InputConstants.UNKNOWN); }
        catch (IllegalArgumentException e) { return false; }
    }

    /** Keeps keys the player had changed in Controls before shortcuts moved to the mod's own screen. */
    public static Map<String, List<String>> importFromControls() {
        try {
            var file = FabricLoader.getInstance().getGameDir().resolve("options.txt");
            return Files.exists(file) ? importFromControls(Files.readAllLines(file)) : new LinkedHashMap<>();
        } catch (IOException | RuntimeException e) {
            VillagerReroll.LOGGER.warn("[Reroller] Could not read the old key settings.", e);
            return new LinkedHashMap<>();
        }
    }
    static Map<String, List<String>> importFromControls(List<String> lines) {
        var old = Map.of("start_stop", Shortcut.START_STOP, "emergency_stop", Shortcut.EMERGENCY_STOP, "open_config", Shortcut.OPEN_CONFIG,
                "next_hud_page", Shortcut.NEXT_HUD_PAGE, "set_position", Shortcut.SELECT_VILLAGER);
        String prefix = "key_key.villager-reroll.";
        var result = new LinkedHashMap<String, List<String>>();
        for (String line : lines) {
            int colon = line.indexOf(':');
            if (!line.startsWith(prefix) || colon < 0) continue;
            var shortcut = old.get(line.substring(prefix.length(), colon));
            String key = line.substring(colon + 1).trim();
            // L was the old default that opened Advancements instead, and older versions left some keys unset.
            if (shortcut == null || key.equals("key.keyboard.unknown") || shortcut.defaults.equals(List.of(key))
                    || shortcut == Shortcut.SELECT_VILLAGER && key.equals("key.keyboard.l")) continue;
            result.put(shortcut.id, List.of(key));
        }
        return result;
    }
}
