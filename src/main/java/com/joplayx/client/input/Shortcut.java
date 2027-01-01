package com.joplayx.client.input;

import java.util.List;

/** Everything that can be bound to a key or a combination of keys. */
public enum Shortcut {
    START_STOP("start_stop", "key.keyboard.j"),
    EMERGENCY_STOP("emergency_stop", "key.keyboard.k"),
    SELECT_VILLAGER("select_villager", "key.keyboard.left.alt", "key.keyboard.v"),
    OPEN_CONFIG("open_config", "key.keyboard.n"),
    NEXT_HUD_PAGE("next_hud_page", "key.keyboard.h");

    public final String id;
    public final List<String> defaults;
    Shortcut(String id, String... defaults) { this.id = id; this.defaults = List.of(defaults); }

    public static Shortcut byId(String id) {
        for (var value : values()) if (value.id.equals(id)) return value;
        return null;
    }
}
