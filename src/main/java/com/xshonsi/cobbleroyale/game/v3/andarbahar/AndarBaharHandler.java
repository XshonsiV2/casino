package com.xshonsi.cobbleroyale.game.v3.andarbahar;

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
 * Authoritative handler for Andar Bahar · Twin Palaces (1–4 seats).
 * Reveals cards progressively on server ticks; snapshots emit ONLY already-revealed cards.
 */
public final class AndarBaharHandler implements MinigameHandler {
    private static final int STAGING_TICKS = 200;
    private static final int REVEAL_INTERVAL_TICKS = 4;
    private static final int RESULT_DISPLAY_TICKS = 100;
    private static final int MAX_VISIBLE_DEALT = 23; // + 1 joker = 24 wire limit

    private String phase = MinigamePhase.LOBBY;
    private final Map<UUID, AndarBaharRound.Side> selections = new LinkedHashMap<>();
    private AndarBaharRound round;
    private long nextEventTick;

    @Override
    public MinigameId id() {
        return MinigameId.ANDAR_BAHAR;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "select_side" -> selectSide(ctx, actorId, option);
            case "deal_now" -> dealNow(ctx, actorId);
            case "new_round" -> {
                if (!MinigamePhase.SHOWING.equals(phase)) {
                    yield false;
                }
                reset(ctx);
                yield true;
            }
            default -> throw new IllegalArgumentException("Unsupported andar_bahar action: " + actionId);
        };
    }

    private boolean selectSide(MinigameSessionContext ctx, UUID actorId, String option) {
        if (!MinigamePhase.LOBBY.equals(phase) && !MinigamePhase.STAGING.equals(phase)) {
            throw new IllegalArgumentException("Andar Bahar selections are closed");
        }
        AndarBaharRound.Side side = AndarBaharRound.Side.parse(option);
        if (MinigamePhase.LOBBY.equals(phase)) {
            ctx.beginNewRound();
            round = new AndarBaharRound(ctx.rng());
        }
        selections.put(actorId, side);
        if (ctx.seatedPlayers().size() <= 1 || selections.size() >= ctx.seatedPlayers().size()) {
            beginDealing(ctx);
        } else {
            phase = MinigamePhase.STAGING;
            if (nextEventTick == 0L) {
                nextEventTick = ctx.currentTick() + STAGING_TICKS;
            }
            ctx.updateVisual(GrandVisualState.builder(MinigameId.ANDAR_BAHAR.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_STAGING, GrandVisualState.EVENT_STAGING_UPDATE)
                    .legacy(1, round.jokerCard().rank().highValue(), selections.size(), STAGING_TICKS)
                    .publicCards(List.of(CardCode.encode(round.jokerCard())))
                    .putInt("selection_count", selections.size())
                    .putString("joker_card", CardCode.encode(round.jokerCard()))
                    .putString("starting_side", round.startingSide().id())
                    .build());
        }
        return true;
    }

    private boolean dealNow(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.STAGING.equals(phase) || !selections.containsKey(actorId)) {
            throw new IllegalArgumentException("Cannot deal now");
        }
        beginDealing(ctx);
        return true;
    }

    private void beginDealing(MinigameSessionContext ctx) {
        selections.keySet().retainAll(ctx.seatedPlayers());
        if (selections.isEmpty() || round == null) {
            reset(ctx);
            return;
        }
        ctx.afterFunding(List.copyOf(selections.keySet()), () -> dealFunded(ctx));
    }

    private void dealFunded(MinigameSessionContext ctx) {
        phase = MinigamePhase.PLAYING;
        // Reveal first card immediately so player gets instant authorized feedback
        stepReveal(ctx);
    }

    private void stepReveal(MinigameSessionContext ctx) {
        if (round == null) {
            reset(ctx);
            return;
        }
        round.revealNext();
        if (round.finished()) {
            concludeRound(ctx);
        } else {
            nextEventTick = ctx.currentTick() + REVEAL_INTERVAL_TICKS;
            List<AndarBaharRound.DealtStep> steps = round.revealedSteps();
            AndarBaharRound.DealtStep last = steps.getLast();
            String jokerCode = CardCode.encode(round.jokerCard());
            String lastCode = CardCode.encode(last.card());
            ctx.updateVisual(GrandVisualState.builder(MinigameId.ANDAR_BAHAR.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL)
                    .legacy(2, round.jokerCard().rank().highValue(), steps.size(), REVEAL_INTERVAL_TICKS)
                    .publicCards(List.of(jokerCode, lastCode))
                    .putInt("dealt_count", steps.size())
                    .putInt("andar_count", round.andarCount())
                    .putInt("bahar_count", round.baharCount())
                    .putInt("deal_step", steps.size())
                    .putString("joker_card", jokerCode)
                    .putString("starting_side", round.startingSide().id())
                    .putString("last_dealt_side", last.side().id())
                    .putString("last_dealt_card", lastCode)
                    .build());
        }
    }

    private void concludeRound(MinigameSessionContext ctx) {
        for (Map.Entry<UUID, AndarBaharRound.Side> entry : selections.entrySet()) {
            int pts = round.pointsFor(entry.getValue());
            int gross = pts == 0 ? (round.deckExhausted() ? 1_000 : 0) : AndarBaharRound.winningGrossPermille(entry.getValue() == round.startingSide());
            ctx.award(entry.getKey(), pts, gross);
        }
        phase = MinigamePhase.SHOWING;
        nextEventTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        int sideCode = round.matchedSide() == null ? -1 : round.matchedSide().visualCode();
        List<AndarBaharRound.DealtStep> steps = round.revealedSteps();
        String jokerCode = CardCode.encode(round.jokerCard());
        List<String> cards = new ArrayList<>(2);
        cards.add(jokerCode);
        String lastSide = "";
        String lastCard = "";
        if (!steps.isEmpty()) {
            AndarBaharRound.DealtStep last = steps.getLast();
            lastSide = last.side().id();
            lastCard = CardCode.encode(last.card());
            cards.add(lastCard);
        }
        String matched = round.deckExhausted() ? "deck_exhausted"
                : (round.matchedSide() != null ? round.matchedSide().id() : "none");
        ctx.updateVisual(GrandVisualState.builder(MinigameId.ANDAR_BAHAR.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SHOWDOWN)
                .legacy(3, sideCode, steps.size(), RESULT_DISPLAY_TICKS)
                .publicCards(cards)
                .putInt("dealt_count", steps.size())
                .putInt("andar_count", round.andarCount())
                .putInt("bahar_count", round.baharCount())
                .putInt("deal_step", steps.size())
                .putString("joker_card", jokerCode)
                .putString("starting_side", round.startingSide().id())
                .putString("last_dealt_side", lastSide)
                .putString("last_dealt_card", lastCard)
                .putString("matched_side", matched)
                .build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.STAGING.equals(phase) && ctx.currentTick() >= nextEventTick) {
            beginDealing(ctx);
            return true;
        }
        if (MinigamePhase.PLAYING.equals(phase) && ctx.currentTick() >= nextEventTick) {
            stepReveal(ctx);
            return true;
        }
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= nextEventTick) {
            reset(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (MinigamePhase.STAGING.equals(phase)) {
            boolean removed = selections.remove(playerId) != null;
            if (selections.isEmpty()) {
                reset(ctx);
                return true;
            }
            if (!ctx.seatedPlayers().isEmpty() && selections.size() >= ctx.seatedPlayers().size()) {
                beginDealing(ctx);
                return true;
            }
            return removed;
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
        selections.clear();
        round = null;
        nextEventTick = 0L;
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.ANDAR_BAHAR.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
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

        AndarBaharRound.Side ownSide = selections.get(viewerId);
        if (ownSide != null) {
            priv.put("own_side", ownSide.id());
        }

        if (round != null) {
            String joker = CardCode.encode(round.jokerCard());
            pub.put("joker_card", joker);
            pub.put("starting_side", round.startingSide().id());
            List<AndarBaharRound.DealtStep> steps = round.revealedSteps();
            pub.put("dealt_count", Integer.toString(steps.size()));
            pub.put("andar_count", Integer.toString(round.andarCount()));
            pub.put("bahar_count", Integer.toString(round.baharCount()));

            publicCards.add(joker);
            int start = Math.max(0, steps.size() - MAX_VISIBLE_DEALT);
            if (start < steps.size()) {
                pub.put("first_visible_side", steps.get(start).side().id());
            }
            for (int i = start; i < steps.size(); i++) {
                publicCards.add(CardCode.encode(steps.get(i).card()));
            }
            lines.add(v3Text("andar_bahar.status", CardCode.pretty(round.jokerCard()),
                    round.startingSide().id(), Integer.toString(steps.size())));

            if (round.finished()) {
                String outcome = round.deckExhausted() ? "deck_exhausted"
                        : (round.matchedSide() != null ? round.matchedSide().id() : "none");
                pub.put("matched_side", outcome);
                pub.put("outcome", outcome);
                lines.add(v3Text("andar_bahar.result", outcome, Integer.toString(steps.size())));
                if (ownSide != null) {
                    int pts = round.pointsFor(ownSide);
                    pub.put("round_points", Integer.toString(pts));
                    if (pts > 0) {
                        lines.add(v3Text("points.round", Integer.toString(pts)));
                    }
                }
            }
        }

        if (MinigamePhase.LOBBY.equals(phase) || MinigamePhase.STAGING.equals(phase)) {
            controls.add(MinigameControl.optionButton("select_side", v3ActionLabel("select_side"), "andar"));
            controls.add(MinigameControl.optionButton("select_side", v3ActionLabel("select_side"), "bahar"));
            if (MinigamePhase.STAGING.equals(phase) && selections.containsKey(viewerId)) {
                controls.add(MinigameControl.button("deal_now", v3ActionLabel("deal_now")));
            }
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, publicCards, List.of(), lines, controls);
    }
}
