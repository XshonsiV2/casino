package com.xshonsi.cobbleroyale.game.v3.core;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Central registry mapping each {@link MinigameId} to its handler factory.
 */
public final class MinigameRegistry {
    private static final Map<MinigameId, Supplier<MinigameHandler>> FACTORIES = new EnumMap<>(MinigameId.class);

    private MinigameRegistry() {}

    public static synchronized void register(MinigameId id, Supplier<MinigameHandler> factory) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(factory, "factory");
        FACTORIES.put(id, factory);
    }

    public static synchronized MinigameHandler create(MinigameId id) {
        Objects.requireNonNull(id, "id");
        Supplier<MinigameHandler> factory = FACTORIES.get(id);
        if (factory == null) {
            throw new IllegalStateException("No V3 handler registered for minigame: " + id.id());
        }
        return factory.get();
    }

    public static synchronized boolean isRegistered(MinigameId id) {
        return FACTORIES.containsKey(id);
    }

    public static synchronized Set<MinigameId> registeredIds() {
        return Collections.unmodifiableSet(FACTORIES.keySet());
    }
}
