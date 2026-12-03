package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure recipient-specific snapshot projection produced by a {@link MinigameHandler}.
 */
public record MinigameProjection(
        String phase,
        Map<String, String> publicFields,
        Map<String, String> privateFields,
        List<String> publicCards,
        List<String> privateCards,
        List<TableText> lines,
        List<MinigameControl> controls
) {
    public MinigameProjection {
        publicFields = Collections.unmodifiableMap(new LinkedHashMap<>(publicFields));
        privateFields = Collections.unmodifiableMap(new LinkedHashMap<>(privateFields));
        publicCards = List.copyOf(publicCards);
        privateCards = List.copyOf(privateCards);
        lines = List.copyOf(lines);
        controls = List.copyOf(controls);
    }

    public static TableText v3Text(String suffix, String... args) {
        return new TableText("casino.cobbleroyale.v3." + suffix, args);
    }

    public static TableText v3ActionLabel(String actionId) {
        return new TableText("casino.cobbleroyale.v3.action." + actionId);
    }
}
