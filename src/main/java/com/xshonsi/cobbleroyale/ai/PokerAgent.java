package com.xshonsi.cobbleroyale.ai;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Pure Java contract for interchangeable Texas Hold'em agents.
 * Receives ONLY the agent's own private cards and public table state (zero access to deck or hidden opponent cards).
 */
public interface PokerAgent {
    enum AgentState {
        EVALUATING,
        VALUE_BETTING,
        CALLING_ODDS,
        BLUFFING,
        DEFENDING,
        FOLDING,
        FALLBACK
    }

    record PublicContext(
            UUID agentId,
            HoldemRound.Street street,
            List<Card> privateCards,
            List<Card> communityCards,
            BigInteger stack,
            BigInteger streetCommitted,
            BigInteger potTotal,
            BigInteger amountToCall,
            BigInteger minimumRaiseTo,
            int activeOpponents,
            Set<HoldemRound.Action> legalActions
    ) {
        public PublicContext {
            Objects.requireNonNull(agentId, "agentId");
            Objects.requireNonNull(street, "street");
            privateCards = List.copyOf(privateCards);
            communityCards = List.copyOf(communityCards);
            legalActions = Set.copyOf(legalActions);
        }

        public static PublicContext fromView(HoldemRound.View view, UUID agentId) {
            HoldemRound.SeatView self = view.seats().stream()
                    .filter(s -> s.player().equals(agentId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Agent seat missing from poker view"));
            BigInteger pot = BigInteger.ZERO;
            int opponents = 0;
            for (HoldemRound.SeatView seat : view.seats()) {
                pot = pot.add(seat.committed());
                if (!seat.player().equals(agentId) && !seat.folded()) {
                    opponents++;
                }
            }
            return new PublicContext(
                    agentId,
                    view.street(),
                    self.cards(),
                    view.board(),
                    self.stack(),
                    self.streetCommitted(),
                    pot,
                    view.amountToCall(),
                    view.minimumRaiseTo(),
                    Math.max(1, opponents),
                    view.actions()
            );
        }
    }

    record Decision(
            HoldemRound.Action action,
            BigInteger raiseTo,
            AgentState state,
            double estimatedStrength,
            String reasonKey
    ) {
        public Decision {
            Objects.requireNonNull(action, "action");
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(reasonKey, "reasonKey");
        }
    }

    AiProfile profile();

    Decision decide(PublicContext context, RngService rng);
}
