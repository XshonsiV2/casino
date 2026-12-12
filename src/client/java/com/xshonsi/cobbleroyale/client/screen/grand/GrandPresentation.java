package com.xshonsi.cobbleroyale.client.screen.grand;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Objects;

/** Presentation data provided by the caller for the current recipient. */
public record GrandPresentation(Connection connection, boolean practice, boolean waiting,
                                Component status, Component points, Component headerBadge,
                                EconomyTone economyTone,
                                List<Tile> tiles, List<Action> authorizedControls, Meter meter) {
    public enum EconomyTone { NORMAL, PRACTICE, PENDING, CONFIRMED, WARNING, ERROR }

    public GrandPresentation(Connection connection, boolean practice, boolean waiting,
                             Component status, Component points, Component headerBadge,
                             List<Tile> tiles, List<Action> authorizedControls, Meter meter) {
        this(connection, practice, waiting, status, points, headerBadge,
                practice ? EconomyTone.PRACTICE : EconomyTone.NORMAL, tiles, authorizedControls, meter);
    }

    public GrandPresentation(Connection connection, boolean practice, boolean waiting,
                             Component status, Component points,
                             List<Tile> tiles, List<Action> authorizedControls, Meter meter) {
        this(connection, practice, waiting, status, points, Component.empty(),
                practice ? EconomyTone.PRACTICE : EconomyTone.NORMAL, tiles, authorizedControls, meter);
    }
    public enum Connection { CONNECTED, WAITING, DISCONNECTED, ERROR }

    /** Atlas order matches tools/generate_grand_v3_ui.py. */
    public enum Icon {
        LOCK, CHECK, DANGER, CROWN, SUN, UP, DOWN, DIE_ONE, DIE_TWO, DIE_THREE,
        DIE_FOUR, DIE_FIVE, DIE_SIX, DIAMOND, COVER, STAR, ROCKET, CARD_BACK, TARGET, BALL
    }

    public enum ActionTone { NEUTRAL, PRIMARY, POSITIVE, CAUTION, DANGER, SECONDARY }

    public enum TileState { EMPTY, HIDDEN, DISPLAY, SELECTED, REVEALED, ERROR }

    public record Action(Component title, boolean enabled, Runnable submit, boolean confirm, ActionTone tone) {
        public Action {
            Objects.requireNonNull(title);
            Objects.requireNonNull(submit);
            Objects.requireNonNull(tone);
        }

        public Action(Component title, boolean enabled, Runnable submit, boolean confirm) {
            this(title, enabled, submit, confirm, ActionTone.NEUTRAL);
        }

        public Action(Component title, boolean enabled, Runnable submit) {
            this(title, enabled, submit, false, ActionTone.NEUTRAL);
        }
    }

    public record Tile(Component label, Icon icon, TileState state, Action action) {
        public Tile {
            Objects.requireNonNull(label);
            Objects.requireNonNull(state);
            if (state == TileState.EMPTY) {
                label = Component.empty();
                icon = null;
                action = null;
            } else if (state == TileState.HIDDEN) {
                label = Component.translatable("screen.cobbleroyale.grand.covered");
                icon = Icon.LOCK;
            }
        }
    }

    /** An authorized normalized scale or ordered samples for telemetry. */
    public record Meter(List<Double> samples, Double target) {
        public Meter {
            samples = List.copyOf(samples);
            if (samples.size() > 64 || samples.stream().anyMatch(p -> !normalized(p))
                    || (target != null && !normalized(target))) {
                throw new IllegalArgumentException("Grand meter values must be normalized");
            }
        }

        private static boolean normalized(double value) {
            return Double.isFinite(value) && value >= 0 && value <= 1;
        }
    }

    public GrandPresentation {
        Objects.requireNonNull(connection);
        Objects.requireNonNull(status);
        Objects.requireNonNull(points);
        headerBadge = headerBadge == null ? Component.empty() : headerBadge;
        economyTone = economyTone == null ? (practice ? EconomyTone.PRACTICE : EconomyTone.NORMAL) : economyTone;
        if (connection == Connection.DISCONNECTED) {
            tiles = List.of();
            authorizedControls = List.of();
            points = Component.empty();
            headerBadge = Component.empty();
            economyTone = EconomyTone.ERROR;
            meter = null;
        } else {
            tiles = List.copyOf(tiles);
            authorizedControls = List.copyOf(authorizedControls);
        }
    }

    public static GrandPresentation awaiting() {
        return new GrandPresentation(Connection.WAITING, false, true, Component.empty(), Component.empty(),
                Component.empty(), List.of(), List.of(), null);
    }

    public boolean acceptsInput() {
        return connection == Connection.CONNECTED && !waiting;
    }

    public List<Action> controls() {
        return controls(0);
    }

    public int lastControlPage() {
        return Math.max(0, (authorizedControls.size()-1) / GrandLayout.CONTROLS);
    }

    public List<Action> controls(int page) {
        int start = Math.clamp(page, 0, lastControlPage()) * GrandLayout.CONTROLS;
        return authorizedControls.subList(start, Math.min(authorizedControls.size(), start+GrandLayout.CONTROLS));
    }
}
