package com.xshonsi.cobbleroyale.game.v3.hilo;

import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3ActionLabel;
import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3Text;

/**
 * Authoritative handler for Hi-Lo · Crown Duel.
 * Never reveals future cards in the server deck.
 */
public final class HiLoHandler implements MinigameHandler {
    private static final int RESULT_DISPLAY_TICKS = 100;

    private String phase = MinigamePhase.LOBBY;
    private UUID activePlayer;
    private HiLoRound round;
    private long showingUntilTick;
    private int dealStep;

    @Override
    public MinigameId id() {
        return MinigameId.HILO;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "start_round", "new_round" -> startRound(ctx, actorId);
            case "guess" -> handleGuess(ctx, actorId, option);
            case "finish_round" -> handleFinish(ctx, actorId);
            default -> throw new IllegalArgumentException("Unsupported hilo action: " + actionId);
        };
    }

    private boolean startRound(MinigameSessionContext ctx, UUID actorId) {
        if (MinigamePhase.PLAYING.equals(phase)) {
            throw new IllegalArgumentException("Hi-Lo round already in progress");
        }
        ctx.beginNewRound();
        ctx.afterFunding(List.of(actorId), () -> {
            activePlayer = actorId;
            round = new HiLoRound(ctx.rng());
            phase = MinigamePhase.PLAYING;
            showingUntilTick = 0L;
            dealStep = 1;
            emitVisual(ctx, GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL, 1, 0);
        });
        return true;
    }

    private boolean handleGuess(MinigameSessionContext ctx, UUID actorId, String option) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null || !actorId.equals(activePlayer)) {
            throw new IllegalArgumentException("Hi-Lo guess unavailable");
        }
        HiLoRound.DirectionGuess guess = HiLoRound.DirectionGuess.parse(option);
        round.guess(guess);
        dealStep++;
        if (round.finished()) {
            concludeRound(ctx);
        } else {
            emitVisual(ctx, GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL, 1, 0);
        }
        return true;
    }

    private boolean handleFinish(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null || !actorId.equals(activePlayer)) {
            throw new IllegalArgumentException("Hi-Lo finish unavailable");
        }
        round.finishVoluntarily();
        concludeRound(ctx);
        return true;
    }

    private void concludeRound(MinigameSessionContext ctx) {
        ctx.award(activePlayer, round.currentPoints(), round.grossPermille());
        phase = MinigamePhase.SHOWING;
        showingUntilTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        emitVisual(ctx, GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SHOWDOWN, 3, RESULT_DISPLAY_TICKS);
    }

    private void emitVisual(MinigameSessionContext ctx, String state, String event, int legacyPhase, int duration) {
        String curCode = CardCode.encode(round.currentCard());
        GrandVisualState.Builder b = GrandVisualState.builder(MinigameId.HILO.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(state, event)
                .legacy(legacyPhase, round.currentCard().rank().highValue(),
                        legacyPhase == 3 ? round.currentPoints() : round.remainingCards(), duration)
                .publicCards(List.of(curCode))
                .putInt("rank_value", round.currentCard().rank().highValue())
                .putInt("remaining_cards", round.remainingCards())
                .putInt("streak", round.streak())
                .putInt("deal_step", dealStep)
                .putString("current_card", curCode);
        if (round.previousCard() != null) {
            b.putString("previous_card", CardCode.encode(round.previousCard()));
        }
        if (round.lastOutcome() != null) {
            b.putString("last_outcome", round.lastOutcome().id());
        }
        ctx.updateVisual(b.build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= showingUntilTick) {
            reset(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (playerId != null && playerId.equals(activePlayer)) {
            reset(ctx);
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
        activePlayer = null;
        round = null;
        showingUntilTick = 0L;
        dealStep = 0;
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.HILO.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<String> publicCards = new ArrayList<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        lines.add(v3Text("phase." + phase));

        if (round != null) {
            String curCode = CardCode.encode(round.currentCard());
            pub.put("current_card", curCode);
            publicCards.add(curCode);
            if (round.previousCard() != null) {
                pub.put("previous_card", CardCode.encode(round.previousCard()));
            }
            pub.put("remaining_cards", Integer.toString(round.remainingCards()));
            pub.put("streak", Integer.toString(round.streak()));
            pub.put("round_points", Integer.toString(round.currentPoints()));
            if (round.lastOutcome() != null) {
                pub.put("last_outcome", round.lastOutcome().id());
            }
            lines.add(v3Text("hilo.status", CardCode.pretty(round.currentCard()),
                    Integer.toString(round.remainingCards()), Integer.toString(round.streak())));
            if (MinigamePhase.PLAYING.equals(phase)) {
                var odds = round.nextOdds();
                lines.add(new TableText("casino.cobbleroyale.rules.hilo_live",
                        Integer.toString(odds.higher()), Integer.toString(odds.lower()), Integer.toString(odds.tie()),
                        Integer.toString(round.nextGrossPermille(HiLoRound.DirectionGuess.HIGHER)),
                        Integer.toString(round.nextGrossPermille(HiLoRound.DirectionGuess.LOWER))));
            }
            if (MinigamePhase.SHOWING.equals(phase)) {
                lines.add(v3Text("hilo.result",
                        round.lastOutcome() == null ? "finished" : round.lastOutcome().id(),
                        Integer.toString(round.currentPoints())));
            }
        }

        if (MinigamePhase.LOBBY.equals(phase)) {
            controls.add(MinigameControl.button("start_round", v3ActionLabel("start_round")));
        } else if (MinigamePhase.PLAYING.equals(phase) && viewerId != null && viewerId.equals(activePlayer)) {
            controls.add(MinigameControl.optionButton("guess", v3ActionLabel("guess"), "higher"));
            controls.add(MinigameControl.optionButton("guess", v3ActionLabel("guess"), "lower"));
            controls.add(MinigameControl.button("finish_round", v3ActionLabel("finish_round")));
            controls.add(MinigameControl.button("cancel", v3ActionLabel("cancel")));
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, publicCards, List.of(), lines, controls);
    }
}
