package com.xshonsi.cobbleroyale.game.v3.stud;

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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3ActionLabel;
import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3Text;

/**
 * Authoritative handler for Sovereign Court · Five-Card Stud (1–4 seats).
 * Enforces strict server-side privacy: never sends hidden dealer cards or other players' hands.
 */
public final class StudHandler implements MinigameHandler {
    private static final int DECISION_TICKS = 400;
    private static final int RESULT_DISPLAY_TICKS = 120;

    private String phase = MinigamePhase.LOBBY;
    private StudRound round;
    private long deadlineTick;

    @Override
    public MinigameId id() {
        return MinigameId.STUD;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "start_round", "new_round" -> startRound(ctx, actorId);
            case "play" -> decide(ctx, actorId, StudRound.Decision.PLAY);
            case "fold" -> decide(ctx, actorId, StudRound.Decision.FOLD);
            default -> throw new IllegalArgumentException("Unsupported stud action: " + actionId);
        };
    }

    private boolean startRound(MinigameSessionContext ctx, UUID actorId) {
        if (MinigamePhase.PLAYING.equals(phase)) {
            throw new IllegalArgumentException("Stud round already active");
        }
        List<UUID> seated = ctx.seatedPlayers();
        if (seated.isEmpty()) {
            throw new IllegalArgumentException("At least one seated player is required");
        }
        if (!ctx.confirmGroupWager(actorId, seated, "stud")) {
            return true;
        }
        ctx.beginNewRound();
        ctx.afterFunding(seated, () -> {
            round = new StudRound(seated, ctx.rng());
            phase = MinigamePhase.PLAYING;
            deadlineTick = ctx.currentTick() + DECISION_TICKS;
            Card upcard = round.visibleDealerCards().getFirst();
            ctx.updateVisual(GrandVisualState.builder(MinigameId.STUD.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL)
                    .legacy(1, upcard.rank().highValue(), seated.size(), DECISION_TICKS)
                    .publicCards(List.of(CardCode.encode(upcard)))
                    .putInt("dealer_hidden_count", 4)
                    .build());
        });
        return true;
    }

    private boolean decide(MinigameSessionContext ctx, UUID actorId, StudRound.Decision decision) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null) {
            throw new IllegalArgumentException("Stud decision unavailable");
        }
        round.decide(actorId, decision);
        if (round.finished()) {
            conclude(ctx);
        }
        return true;
    }

    private void conclude(MinigameSessionContext ctx) {
        round.settlements().forEach((pid, settlement) -> {
            int gross = switch (settlement.outcome()) {
                case PUSH, DEALER_NO_QUALIFY -> 1_000;
                case WIN -> 2_000;
                case FOLDED, LOSS -> 0;
            };
            ctx.award(pid, settlement.roundPoints(), gross);
        });
        phase = MinigamePhase.SHOWING;
        deadlineTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        List<String> dealerCards = round.visibleDealerCards().stream().map(CardCode::encode).toList();
        ctx.updateVisual(GrandVisualState.builder(MinigameId.STUD.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SHOWDOWN)
                .legacy(3, round.dealerQualified() ? 1 : 0, 0, RESULT_DISPLAY_TICKS)
                .publicCards(dealerCards)
                .putInt("dealer_hidden_count", 0)
                .putInt("dealer_qualified", round.dealerQualified() ? 1 : 0)
                .putString("dealer_rank", round.dealerRank().category().name().toLowerCase(Locale.ROOT))
                .build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.PLAYING.equals(phase) && round != null && ctx.currentTick() >= deadlineTick) {
            round.foldPending();
            conclude(ctx);
            return true;
        }
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= deadlineTick) {
            reset(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (MinigamePhase.PLAYING.equals(phase) && round != null
                && round.decisionOf(playerId) == StudRound.Decision.PENDING) {
            round.decide(playerId, StudRound.Decision.FOLD);
            if (round.finished()) {
                conclude(ctx);
            }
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
        deadlineTick = 0L;
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.STUD.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<String> publicCards = new ArrayList<>();
        List<String> privateCards = new ArrayList<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        lines.add(v3Text("phase." + phase));

        if (round != null) {
            List<Card> dealerVisible = round.visibleDealerCards();
            for (Card c : dealerVisible) {
                publicCards.add(CardCode.encode(c));
            }
            pub.put("dealer_upcard", CardCode.encode(dealerVisible.getFirst()));
            pub.put("dealer_hidden_count", Integer.toString(5 - dealerVisible.size()));
            lines.add(v3Text("stud.status", CardCode.pretty(dealerVisible.getFirst())));

            List<Card> ownHand = round.visibleHandFor(viewerId);
            for (Card c : ownHand) {
                privateCards.add(CardCode.encode(c));
            }
            StudRound.Decision ownDec = round.decisionOf(viewerId);
            if (ownDec != null) {
                priv.put("own_decision", ownDec.id());
            }
            if (ownHand.size() == 5) {
                PokerHandRank ownRank = PokerHandRank.bestOf(ownHand);
                priv.put("own_rank", ownRank.category().name().toLowerCase(Locale.ROOT));
            }

            if (round.finished()) {
                pub.put("dealer_qualified", Boolean.toString(round.dealerQualified()));
                pub.put("dealer_rank", round.dealerRank().category().name().toLowerCase(Locale.ROOT));
                StudRound.Settlement ownSettlement = viewerId == null ? null : round.settlements().get(viewerId);
                String ownOutcome = ownSettlement == null ? "spectator" : ownSettlement.outcome().id();
                if (ownSettlement != null) {
                    priv.put("own_outcome", ownOutcome);
                    pub.put("round_points", Integer.toString(ownSettlement.roundPoints()));
                    if (ownSettlement.roundPoints() > 0) {
                        lines.add(v3Text("points.round", Integer.toString(ownSettlement.roundPoints())));
                    }
                }
                lines.add(v3Text("stud.result",
                        round.dealerRank().category().name().toLowerCase(Locale.ROOT), ownOutcome));
            }
        }

        if (MinigamePhase.LOBBY.equals(phase)) {
            controls.add(MinigameControl.button("start_round", v3ActionLabel("start_round")));
        } else if (MinigamePhase.PLAYING.equals(phase) && round != null
                && round.decisionOf(viewerId) == StudRound.Decision.PENDING) {
            controls.add(MinigameControl.button("play", v3ActionLabel("play")));
            controls.add(MinigameControl.button("fold", v3ActionLabel("fold")));
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, publicCards, privateCards, lines, controls);
    }
}
