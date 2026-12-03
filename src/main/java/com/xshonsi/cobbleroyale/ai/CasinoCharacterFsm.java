package com.xshonsi.cobbleroyale.ai;

import java.util.Objects;

/**
 * Lightweight, pure-Java finite state machine for casino characters (dealers, hosts, operators, guides).
 * Zero pathfinding, zero allocations per tick, automatically sleeps in IDLE when no players are nearby.
 */
public final class CasinoCharacterFsm {
    public enum Role {
        RECEPTIONIST("receptionist"),
        BLACKJACK_DEALER("blackjack_dealer"),
        POKER_HOST("poker_host"),
        ROULETTE_OPERATOR("roulette_operator"),
        SLOT_TECHNICIAN("slot_technician"),
        CASINO_GUIDE("casino_guide");

        private final String id;

        Role(String id) {
            this.id = id;
        }

        public String id() { return id; }
    }

    public enum State {
        IDLE,
        LOOK_AT_PLAYER,
        INTERACT,
        EXPLAIN,
        DEAL_CARDS,
        REVEAL_CARD,
        COLLECT_CARDS,
        RETURN_TO_POSITION
    }

    private final Role role;
    private State state = State.IDLE;
    private int stateTicks;

    public CasinoCharacterFsm(Role role) {
        this.role = Objects.requireNonNull(role, "role");
    }

    public Role role() { return role; }
    public State state() { return state; }
    public int stateTicks() { return stateTicks; }

    /**
     * Advances character state from purely observational inputs (table phase + player proximity).
     * Never alters game outcomes or economy state.
     */
    public State step(boolean playerNearby, int tableVisualPhase, boolean explaining) {
        State target = resolveTarget(playerNearby, tableVisualPhase, explaining);
        if (target != state) {
            state = target;
            stateTicks = 0;
        } else {
            stateTicks = Math.min(stateTicks + 1, 20_000);
        }
        return state;
    }

    private State resolveTarget(boolean playerNearby, int tableVisualPhase, boolean explaining) {
        if (!playerNearby && tableVisualPhase == 0) {
            return state == State.IDLE ? State.IDLE
                    : state == State.RETURN_TO_POSITION && stateTicks >= 10 ? State.IDLE
                    : State.RETURN_TO_POSITION;
        }
        if (explaining) {
            return State.EXPLAIN;
        }
        if (tableVisualPhase == 1) {
            return State.DEAL_CARDS;
        }
        if (tableVisualPhase == 2) {
            return stateTicks < 18 && (state == State.REVEAL_CARD || state == State.DEAL_CARDS)
                    ? State.REVEAL_CARD
                    : State.COLLECT_CARDS;
        }
        return playerNearby ? State.LOOK_AT_PLAYER : State.IDLE;
    }

    /** Normalized arm animation offset for visual rendering (-1..+1). */
    public float armActivity() {
        return switch (state) {
            case IDLE, RETURN_TO_POSITION -> 0.0F;
            case LOOK_AT_PLAYER -> 0.15F;
            case INTERACT, EXPLAIN -> 0.45F;
            case DEAL_CARDS -> 1.0F;
            case REVEAL_CARD -> 0.85F;
            case COLLECT_CARDS -> 0.60F;
        };
    }

    public String greetingKey() {
        return "casino.cobbleroyale.npc." + role.id() + ".greeting";
    }
}
