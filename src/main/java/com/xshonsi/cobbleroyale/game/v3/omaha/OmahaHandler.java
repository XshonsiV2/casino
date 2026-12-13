package com.xshonsi.cobbleroyale.game.v3.omaha;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;
import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;

import java.util.ArrayDeque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3ActionLabel;
import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3Text;

/**
 * Authoritative handler for Omaha · Imperial Table (2–6 seats, vs AI or open multiplayer).
 * Free session tokens ONLY (never connected to CobbleDollars), strict 4-card privacy, bounded Omaha AI.
 */
public final class OmahaHandler implements MinigameHandler {
    public static final UUID OMAHA_AI_ID = UUID.fromString("00000000-0000-4000-8000-00000000a202");
    private static final Logger LOGGER = LoggerFactory.getLogger(OmahaHandler.class);
    private static final String AI_NAME = "OmahaBot";
    private static final int AI_THINK_TICKS = 10;
    private static final int TURN_TICKS = 400;
    private static final int RESULT_DISPLAY_TICKS = 120;

    private final BoundedOmahaAgent agent = new BoundedOmahaAgent();
    private final ArrayDeque<String> history = new ArrayDeque<>(6);

    private String phase = MinigamePhase.LOBBY;
    private String mode = "vs_ai"; // "vs_ai" | "open_table"
    private OmahaRound round;
    private int dealerIndex;
    private int dealStep;
    private long deadlineTick;
    private long aiActAt;

    @Override
    public MinigameId id() {
        return MinigameId.OMAHA;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean practiceOnly() {
        return "vs_ai".equals(mode);
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "omaha_mode_ai" -> switchMode("vs_ai");
            case "omaha_mode_open" -> switchMode("open_table");
            case "start_round", "new_round" -> startRound(ctx, actorId);
            case "fold" -> playAction(ctx, actorId, OmahaRound.Action.FOLD, null);
            case "check" -> playAction(ctx, actorId, OmahaRound.Action.CHECK, null);
            case "call" -> playAction(ctx, actorId, OmahaRound.Action.CALL, null);
            case "raise" -> playAction(ctx, actorId, OmahaRound.Action.RAISE, parsePositiveInt(option));
            case "all_in" -> playAction(ctx, actorId, OmahaRound.Action.ALL_IN, null);
            default -> throw new IllegalArgumentException("Unsupported omaha action: " + actionId);
        };
    }

    private boolean switchMode(String target) {
        if (!MinigamePhase.LOBBY.equals(phase)) {
            throw new IllegalArgumentException("Cannot change Omaha mode during a hand");
        }
        if (mode.equals(target)) {
            return false;
        }
        mode = target;
        return true;
    }

    private boolean startRound(MinigameSessionContext ctx, UUID actorId) {
        if (MinigamePhase.PLAYING.equals(phase)) {
            throw new IllegalArgumentException("Omaha hand already active");
        }
        List<UUID> humans = ctx.seatedPlayers();
        List<UUID> participants = new ArrayList<>(humans);
        if (participants.isEmpty()) {
            throw new IllegalArgumentException("At least one seated player is required");
        }
        if ("vs_ai".equals(mode) && participants.size() == 1) {
            participants.add(OMAHA_AI_ID);
        } else if (participants.size() < 2) {
            throw new IllegalArgumentException("Open Omaha table requires at least 2 seated players");
        }
        if (!ctx.confirmGroupWager(actorId, humans, mode)) {
            return true;
        }
        ctx.beginNewRound();
        ctx.afterFunding(humans, () -> {
            history.clear();
            aiActAt = 0L;
            round = new OmahaRound(participants, Math.floorMod(dealerIndex++, participants.size()), ctx.rng(), ctx.isFunded());
            if (round.finished()) {
                conclude(ctx);
            } else {
                phase = MinigamePhase.PLAYING;
                deadlineTick = ctx.currentTick() + TURN_TICKS;
                dealStep = 1;
                emitOmahaVisual(ctx, GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL, 1, TURN_TICKS);
            }
        });
        return true;
    }

    private boolean playAction(MinigameSessionContext ctx, UUID actorId, OmahaRound.Action action, Integer raiseTo) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null) {
            throw new IllegalArgumentException("No active Omaha hand");
        }
        round.act(actorId, action, raiseTo);
        appendHistory(ctx.displayName(actorId) + ":" + action.id() + (raiseTo != null ? ":" + raiseTo : ""));
        afterTurn(ctx);
        return true;
    }

    private void afterTurn(MinigameSessionContext ctx) {
        aiActAt = 0L;
        if (round.finished()) {
            conclude(ctx);
        } else {
            deadlineTick = ctx.currentTick() + TURN_TICKS;
            dealStep++;
            emitOmahaVisual(ctx, GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL, 1, TURN_TICKS);
        }
    }

    private void conclude(MinigameSessionContext ctx) {
        round.finalStacks().forEach((pid, stack) -> {
            if (!OMAHA_AI_ID.equals(pid)) {
                ctx.award(pid, round.roundPoints().getOrDefault(pid, 0), stack);
            }
        });
        phase = MinigamePhase.SHOWING;
        deadlineTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        dealStep++;
        emitOmahaVisual(ctx, GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SHOWDOWN, 3, RESULT_DISPLAY_TICKS);
    }

    private void emitOmahaVisual(MinigameSessionContext ctx, String state, String event, int legacyPhase, int duration) {
        OmahaRound.View pubView = round.view(null);
        List<String> boardCodes = pubView.board().stream().map(CardCode::encode).toList();
        ctx.updateVisual(GrandVisualState.builder(MinigameId.OMAHA.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(state, event)
                .legacy(legacyPhase, round.pot(), round.street().ordinal(), duration)
                .publicCards(boardCodes)
                .putInt("pot", round.pot())
                .putInt("board_count", boardCodes.size())
                .putInt("deal_step", dealStep)
                .putString("street", round.street().id())
                .putString("mode", mode)
                .build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.PLAYING.equals(phase) && round != null) {
            UUID turn = round.currentPlayer();
            if (OMAHA_AI_ID.equals(turn)) {
                if (aiActAt == 0L) {
                    aiActAt = ctx.currentTick() + AI_THINK_TICKS;
                    return false;
                }
                if (ctx.currentTick() >= aiActAt) {
                    runAiTurn(ctx);
                    return true;
                }
                return false;
            }
            if (turn != null && (!ctx.isSeated(turn) || ctx.currentTick() >= deadlineTick)) {
                round.timeout();
                appendHistory(displayName(ctx, turn) + ":timeout");
                afterTurn(ctx);
                return true;
            }
            return false;
        }
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= deadlineTick) {
            reset(ctx);
            return true;
        }
        return false;
    }

    private void runAiTurn(MinigameSessionContext ctx) {
        try {
            OmahaRound.View aiView = round.view(OMAHA_AI_ID);
            BoundedOmahaAgent.PublicContext pubCtx = BoundedOmahaAgent.PublicContext.fromView(aiView, OMAHA_AI_ID);
            BoundedOmahaAgent.Decision decision = agent.decide(pubCtx, ctx.rng());
            round.act(OMAHA_AI_ID, decision.action(), decision.raiseTo());
            appendHistory(AI_NAME + ":" + decision.action().id()
                    + (decision.raiseTo() != null ? ":" + decision.raiseTo() : ""));
        } catch (RuntimeException error) {
            LOGGER.warn("Omaha AI turn failed for round {}; applying the timeout action", ctx.roundId(), error);
            if (!round.finished()) {
                round.timeout();
            }
        }
        afterTurn(ctx);
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (MinigamePhase.PLAYING.equals(phase) && round != null && playerId != null
                && playerId.equals(round.currentPlayer())) {
            round.timeout();
            appendHistory(displayName(ctx, playerId) + ":left");
            afterTurn(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean cancel(MinigameSessionContext ctx) {
        if (MinigamePhase.LOBBY.equals(phase) && round == null) {
            return false;
        }
        reset(ctx);
        return true;
    }

    private void reset(MinigameSessionContext ctx) {
        phase = MinigamePhase.LOBBY;
        round = null;
        aiActAt = 0L;
        deadlineTick = 0L;
        dealStep = 0;
        history.clear();
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.OMAHA.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
    }

    private void appendHistory(String entry) {
        while (history.size() >= 6) {
            history.removeFirst();
        }
        history.addLast(entry);
    }

    private static int parsePositiveInt(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Raise target is required");
        }
        try {
            int val = Integer.parseInt(raw.trim());
            if (val <= 0) {
                throw new IllegalArgumentException("Raise target must be positive");
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid raise target: " + raw);
        }
    }

    private static String displayName(MinigameSessionContext ctx, UUID pid) {
        return OMAHA_AI_ID.equals(pid) ? AI_NAME : ctx.displayName(pid);
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<String> publicCards = new ArrayList<>();
        List<String> privateCards = new ArrayList<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        pub.put("mode", mode);
        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        lines.add(v3Text("phase." + phase));

        if (round != null) {
            OmahaRound.View view = round.view(viewerId);
            pub.put("street", view.street().id());
            pub.put("pot", Integer.toString(view.pot()));
            pub.put("dealer_seat", Integer.toString(view.dealerIndex()));
            if (view.currentPlayer() != null) {
                pub.put("current_turn", displayName(ctx, view.currentPlayer()));
                lines.add(v3Text("omaha.turn", displayName(ctx, view.currentPlayer())));
            }
            if (!history.isEmpty()) {
                pub.put("history", String.join(",", history));
            }
            for (Card c : view.board()) {
                publicCards.add(CardCode.encode(c));
            }
            String boardLabel = view.board().isEmpty() ? "-"
                    : view.board().stream().map(CardCode::pretty).collect(Collectors.joining(" "));
            lines.add(v3Text("omaha.status", view.street().id(), Integer.toString(view.pot()), boardLabel));

            for (OmahaRound.SeatView seat : view.seats()) {
                if (seat.player().equals(viewerId)) {
                    priv.put("own_stack", Integer.toString(seat.stack()));
                    priv.put("own_committed", Integer.toString(seat.committed()));
                    for (Card c : seat.visibleCards()) {
                        privateCards.add(CardCode.encode(c));
                    }
                    if (seat.visibleCards().size() == 4 && view.board().size() >= 3) {
                        PokerHandRank best = OmahaHandEvaluator.bestRank(seat.visibleCards(), view.board());
                        priv.put("own_best_rank", best.category().name().toLowerCase(Locale.ROOT));
                    }
                }
            }

            if (MinigamePhase.PLAYING.equals(phase) && viewerId != null && viewerId.equals(view.currentPlayer())) {
                pub.put("amount_to_call", Integer.toString(view.amountToCall()));
                pub.put("min_raise_to", Integer.toString(view.minRaiseTo()));
                pub.put("max_raise_to", Integer.toString(view.maxRaiseTo()));
                for (OmahaRound.Action action : view.legalActions()) {
                    if (action == OmahaRound.Action.RAISE) {
                        controls.add(MinigameControl.integerInput(
                                action.id(), v3ActionLabel(action.id()),
                                view.minRaiseTo() + "-" + view.maxRaiseTo()));
                    } else {
                        controls.add(MinigameControl.button(action.id(), v3ActionLabel(action.id())));
                    }
                }
            }

            if (round.finished()) {
                int ownPts = viewerId == null ? 0 : round.roundPoints().getOrDefault(viewerId, 0);
                pub.put("round_points", Integer.toString(ownPts));
                if (ownPts > 0) {
                    lines.add(v3Text("points.round", Integer.toString(ownPts)));
                }
            }
        }

        if (MinigamePhase.LOBBY.equals(phase)) {
            controls.add(MinigameControl.button("omaha_mode_ai", v3ActionLabel("omaha_mode_ai")));
            controls.add(MinigameControl.button("omaha_mode_open", v3ActionLabel("omaha_mode_open")));
            controls.add(MinigameControl.button("start_round", v3ActionLabel("start_round")));
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, publicCards, privateCards, lines, controls);
    }
}
