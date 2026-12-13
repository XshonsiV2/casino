package com.xshonsi.cobbleroyale.game.v3.reddog;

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
 * Authoritative handler for Red Dog · Scarlet Hound.
 * Never reveals the 3rd card before player action.
 */
public final class RedDogHandler implements MinigameHandler {
    private static final int RESULT_DISPLAY_TICKS = 100;

    private String phase = MinigamePhase.LOBBY;
    private UUID activePlayer;
    private RedDogRound round;
    private long showingUntilTick;

    @Override
    public MinigameId id() {
        return MinigameId.RED_DOG;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "start_round", "new_round" -> startRound(ctx, actorId);
            case "draw_third" -> drawThird(ctx, actorId, false);
            case "red_dog_raise" -> drawThird(ctx, actorId, true);
            case "pass" -> passRound(ctx, actorId);
            default -> throw new IllegalArgumentException("Unsupported red_dog action: " + actionId);
        };
    }

    private boolean startRound(MinigameSessionContext ctx, UUID actorId) {
        if (MinigamePhase.PLAYING.equals(phase)) {
            throw new IllegalArgumentException("Red Dog round already active");
        }
        ctx.beginNewRound();
        ctx.afterFunding(List.of(actorId), () -> {
            activePlayer = actorId;
            round = new RedDogRound(ctx.rng());
            if (round.finished()) {
                // Immediate consecutive push
                conclude(ctx, false);
            } else {
                phase = MinigamePhase.PLAYING;
                showingUntilTick = 0L;
                ctx.updateVisual(GrandVisualState.builder(MinigameId.RED_DOG.id())
                        .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                                ctx.revision(), 0L)
                        .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL)
                        .legacy(1, round.spread(), round.isPair() ? 1 : 0, 0)
                        .publicCards(List.of(CardCode.encode(round.lowCard()), CardCode.encode(round.highCard())))
                        .putInt("spread", round.spread())
                        .putInt("is_pair", round.isPair() ? 1 : 0)
                        .putInt("has_third", 0)
                        .build());
            }
        });
        return true;
    }

    private boolean drawThird(MinigameSessionContext ctx, UUID actorId, boolean raise) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null || !actorId.equals(activePlayer)) {
            throw new IllegalArgumentException("Cannot draw third card now");
        }
        if (raise && (!ctx.isFunded() || round.isPair())) {
            throw new IllegalArgumentException("Red Dog raise is unavailable");
        }
        round.drawThird();
        conclude(ctx, raise);
        return true;
    }

    private boolean passRound(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null || !actorId.equals(activePlayer)) {
            throw new IllegalArgumentException("Cannot pass now");
        }
        if (ctx.isFunded()) {
            throw new IllegalArgumentException("Keep the stake or raise it");
        }
        round.pass();
        conclude(ctx, false);
        return true;
    }

    private void conclude(MinigameSessionContext ctx, boolean raised) {
        ctx.award(activePlayer, round.roundPoints(), round.grossPermille(raised));
        phase = MinigamePhase.SHOWING;
        showingUntilTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        int visualCard = round.thirdCard() == null ? -1 : round.thirdCard().rank().highValue();
        List<String> cards = new ArrayList<>(3);
        cards.add(CardCode.encode(round.lowCard()));
        cards.add(CardCode.encode(round.highCard()));
        if (round.thirdCard() != null) {
            cards.add(CardCode.encode(round.thirdCard()));
        }
        ctx.updateVisual(GrandVisualState.builder(MinigameId.RED_DOG.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SHOWDOWN)
                .legacy(3, visualCard, round.roundPoints(), RESULT_DISPLAY_TICKS)
                .publicCards(cards)
                .putInt("spread", round.spread())
                .putInt("is_pair", round.isPair() ? 1 : 0)
                .putInt("has_third", round.thirdCard() != null ? 1 : 0)
                .putString("outcome", round.outcome().id())
                .build());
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
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.RED_DOG.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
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
            String low = CardCode.encode(round.lowCard());
            String high = CardCode.encode(round.highCard());
            pub.put("low_card", low);
            pub.put("high_card", high);
            pub.put("spread", Integer.toString(round.spread()));
            pub.put("state", round.finished() ? "resolved" : (round.isPair() ? "pair_draw" : "decision"));
            publicCards.add(low);
            publicCards.add(high);
            lines.add(v3Text("red_dog.bounds", CardCode.pretty(round.lowCard()),
                    CardCode.pretty(round.highCard()), Integer.toString(round.spread())));
            if (!round.finished()) {
                int winningCards = round.isPair() ? 2 : 4 * round.spread();
                lines.add(new TableText("casino.cobbleroyale.rules.red_dog_live", Integer.toString(winningCards)));
            }
            if (round.finished()) {
                if (round.thirdCard() != null) {
                    String third = CardCode.encode(round.thirdCard());
                    pub.put("third_card", third);
                    publicCards.add(third);
                }
                pub.put("outcome", round.outcome().id());
                pub.put("round_points", Integer.toString(round.roundPoints()));
                lines.add(v3Text("red_dog.result",
                        round.thirdCard() == null ? "-" : CardCode.pretty(round.thirdCard()),
                        round.outcome().id()));
                if (round.roundPoints() > 0) {
                    lines.add(v3Text("points.round", Integer.toString(round.roundPoints())));
                }
            }
        }

        if (MinigamePhase.LOBBY.equals(phase)) {
            controls.add(MinigameControl.button("start_round", v3ActionLabel("start_round")));
        } else if (MinigamePhase.PLAYING.equals(phase) && viewerId != null && viewerId.equals(activePlayer)) {
            controls.add(MinigameControl.button("draw_third", v3ActionLabel("draw_third")));
            if (!round.isPair()) {
                String action = ctx.isFunded() ? "red_dog_raise" : "pass";
                controls.add(MinigameControl.button(action, v3ActionLabel(action)));
            }
            controls.add(MinigameControl.button("cancel", v3ActionLabel("cancel")));
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, publicCards, List.of(), lines, controls);
    }
}
