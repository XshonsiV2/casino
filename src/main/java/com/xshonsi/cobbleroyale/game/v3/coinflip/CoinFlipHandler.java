package com.xshonsi.cobbleroyale.game.v3.coinflip;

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
 * Authoritative handler for Coin Flip · Royal Mint.
 */
public final class CoinFlipHandler implements MinigameHandler {
    private static final int RESULT_DISPLAY_TICKS = 100;

    private String phase = MinigamePhase.LOBBY;
    private UUID activePlayer;
    private CoinFlipRound.Result lastResult;
    private long showingUntilTick;

    @Override
    public MinigameId id() {
        return MinigameId.COIN_FLIP;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        if ("new_round".equals(actionId)) {
            if (!MinigamePhase.SHOWING.equals(phase)) {
                return false;
            }
            resetToLobby(ctx);
            return true;
        }
        if (!"flip".equals(actionId)) {
            throw new IllegalArgumentException("Unsupported coin_flip action: " + actionId);
        }
        if (!MinigamePhase.LOBBY.equals(phase) && !MinigamePhase.SHOWING.equals(phase)) {
            throw new IllegalArgumentException("Cannot flip in phase: " + phase);
        }
        CoinFlipRound.Side selected = CoinFlipRound.Side.parse(option);
        ctx.beginNewRound();
        ctx.afterFunding(List.of(actorId), () -> {
            CoinFlipRound round = new CoinFlipRound();
            CoinFlipRound.Result outcome = round.flip(selected, ctx.rng());
            activePlayer = actorId;
            lastResult = outcome;
            ctx.award(actorId, outcome.roundPoints(), outcome.matched() ? CoinFlipRound.WIN_GROSS_PERMILLE : 0);
            phase = MinigamePhase.SHOWING;
            showingUntilTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
            ctx.updateVisual(GrandVisualState.builder(MinigameId.COIN_FLIP.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_FLIP_RESULT)
                    .legacy(3, outcome.landed().visualCode(), outcome.matched() ? 1 : 0, RESULT_DISPLAY_TICKS)
                    .putInt("side_code", outcome.landed().visualCode())
                    .putInt("matched", outcome.matched() ? 1 : 0)
                    .putString("selected_side", outcome.selected().id())
                    .putString("result_side", outcome.landed().id())
                    .putString("outcome", outcome.matched() ? "win" : "miss")
                    .build());
        });
        return true;
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= showingUntilTick) {
            resetToLobby(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (playerId != null && playerId.equals(activePlayer)) {
            resetToLobby(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean cancel(MinigameSessionContext ctx) {
        if (MinigamePhase.LOBBY.equals(phase) && lastResult == null) {
            return false;
        }
        resetToLobby(ctx);
        return true;
    }

    private void resetToLobby(MinigameSessionContext ctx) {
        phase = MinigamePhase.LOBBY;
        activePlayer = null;
        lastResult = null;
        showingUntilTick = 0L;
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.COIN_FLIP.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        lines.add(v3Text("phase." + phase));

        if (lastResult != null && MinigamePhase.SHOWING.equals(phase)) {
            pub.put("selected_side", lastResult.selected().id());
            pub.put("result_side", lastResult.landed().id());
            pub.put("outcome", lastResult.matched() ? "win" : "miss");
            pub.put("round_points", Integer.toString(lastResult.roundPoints()));
            lines.add(v3Text("coin_flip.result", lastResult.landed().id(), lastResult.matched() ? "win" : "miss"));
            if (lastResult.roundPoints() > 0) {
                lines.add(v3Text("points.round", Integer.toString(lastResult.roundPoints())));
            }
        }

        if (MinigamePhase.LOBBY.equals(phase) || MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.optionButton("flip", v3ActionLabel("flip"), "crown"));
            controls.add(MinigameControl.optionButton("flip", v3ActionLabel("flip"), "crest"));
            if (MinigamePhase.SHOWING.equals(phase)) {
                controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
            }
        }

        return new MinigameProjection(phase, pub, priv, List.of(), List.of(), lines, controls);
    }
}
