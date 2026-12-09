package com.xshonsi.cobbleroyale.config;

/** Controls how Casinomon Royale persists player checkpoints when settling economy operations. */
public enum SettlementMode {
    /**
     * Triggers an immediate per-player vanilla save (and singleplayer level.dat tag when hosting)
     * before verifying the durable checkpoint on disk and confirming the journal operation.
     */
    INSTANT,
    /**
     * Waits for Minecraft's natural player autosave without triggering per-player writes.
     */
    STRICT
}
