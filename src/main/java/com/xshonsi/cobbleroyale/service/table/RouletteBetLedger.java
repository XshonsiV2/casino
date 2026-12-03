package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * Pure server-side roulette bet ledger encapsulating per-player zones, bounded undo history,
 * bounded repeat-bet memory, wheel result history, and payout calculation.
 */
final class RouletteBetLedger {
    static final int MAX_UNDO_ENTRIES_PER_PLAYER = 128;
    static final int MAX_REMEMBERED_PLAYERS = 64;

    record PlacedChip(Bet target, BigInteger amount) {}

    record ActionOutcome(boolean success, BigInteger newRoundTotal, String errorKey, String... errorArgs) {
        static ActionOutcome ok(BigInteger total) {
            return new ActionOutcome(true, total, null);
        }

        static ActionOutcome fail(String key, String... args) {
            return new ActionOutcome(false, null, key, args);
        }
    }

    private final Map<UUID, Map<Bet, BigInteger>> zones = new LinkedHashMap<>();
    private final Map<UUID, Deque<PlacedChip>> undoLogs = new LinkedHashMap<>();
    private final Map<UUID, Map<Bet, BigInteger>> lastBets = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Map<Bet, BigInteger>> eldest) {
            return size() > MAX_REMEMBERED_PLAYERS;
        }
    };
    private final ArrayDeque<Integer> history = new ArrayDeque<>(TableVisualSnapshot.MAX_ROULETTE_HISTORY);

    RouletteBetLedger(List<Integer> initialHistory) {
        for (int number : initialHistory) {
            if (history.size() < TableVisualSnapshot.MAX_ROULETTE_HISTORY) {
                history.addLast(number);
            }
        }
    }

    ActionOutcome place(UUID playerId, Bet target, BigInteger amount, BigInteger currentStake,
                        BigInteger minimum, BigInteger maxPerZone, BigInteger maxRoundTotal,
                        int maxZonesPerPlayer, BigInteger availableBalance) {
        if (amount == null || amount.compareTo(minimum) < 0) {
            return ActionOutcome.fail("wager.limit", minimum.toString(), maxPerZone.toString());
        }
        Map<Bet, BigInteger> playerZones = zones.getOrDefault(playerId, Map.of());
        if (!playerZones.containsKey(target) && playerZones.size() >= maxZonesPerPlayer) {
            return ActionOutcome.fail("wager.too_many", Integer.toString(maxZonesPerPlayer));
        }
        BigInteger newZoneTotal = playerZones.getOrDefault(target, BigInteger.ZERO).add(amount);
        if (newZoneTotal.compareTo(maxPerZone) > 0) {
            return ActionOutcome.fail("wager.limit", minimum.toString(), maxPerZone.toString());
        }
        BigInteger newRoundTotal = currentStake.add(amount);
        if (newRoundTotal.compareTo(maxRoundTotal) > 0) {
            return ActionOutcome.fail("wager.round_limit", maxRoundTotal.toString());
        }
        if (availableBalance != null && newRoundTotal.compareTo(availableBalance) > 0) {
            return ActionOutcome.fail("wager.insufficient");
        }
        zones.computeIfAbsent(playerId, ignored -> new LinkedHashMap<>()).put(target, newZoneTotal);
        appendUndo(playerId, new PlacedChip(target, amount));
        return ActionOutcome.ok(newRoundTotal);
    }

    /** Undoes the latest chip placed by the player. Returns null if no undo entry exists. */
    BigInteger undo(UUID playerId, BigInteger currentStake) {
        Deque<PlacedChip> log = undoLogs.get(playerId);
        if (log == null || log.isEmpty()) {
            return null;
        }
        PlacedChip last = log.removeLast();
        if (log.isEmpty()) {
            undoLogs.remove(playerId);
        }
        Map<Bet, BigInteger> playerZones = zones.get(playerId);
        if (playerZones != null) {
            BigInteger remainingZone = playerZones.getOrDefault(last.target(), BigInteger.ZERO).subtract(last.amount());
            if (remainingZone.signum() <= 0) {
                playerZones.remove(last.target());
            } else {
                playerZones.put(last.target(), remainingZone);
            }
            if (playerZones.isEmpty()) {
                zones.remove(playerId);
            }
        }
        return currentStake.subtract(last.amount()).max(BigInteger.ZERO);
    }

    boolean clear(UUID playerId) {
        boolean removed = zones.remove(playerId) != null;
        undoLogs.remove(playerId);
        return removed;
    }

    ActionOutcome repeat(UUID playerId, RouletteGame game, BigInteger currentStake,
                         BigInteger minimum, BigInteger maxPerZone, BigInteger maxRoundTotal,
                         int maxZonesPerPlayer, BigInteger availableBalance) {
        Map<Bet, BigInteger> previous = lastBets.get(playerId);
        if (previous == null || previous.isEmpty()) {
            return ActionOutcome.fail("roulette.no_previous");
        }
        Map<Bet, BigInteger> merged = new LinkedHashMap<>(zones.getOrDefault(playerId, Map.of()));
        BigInteger added = BigInteger.ZERO;
        for (Map.Entry<Bet, BigInteger> entry : previous.entrySet()) {
            game.validate(entry.getKey());
            BigInteger addAmt = entry.getValue();
            if (addAmt.compareTo(minimum) < 0) {
                return ActionOutcome.fail("wager.limit", minimum.toString(), maxPerZone.toString());
            }
            BigInteger zoneTotal = merged.getOrDefault(entry.getKey(), BigInteger.ZERO).add(addAmt);
            if (zoneTotal.compareTo(maxPerZone) > 0) {
                return ActionOutcome.fail("wager.limit", minimum.toString(), maxPerZone.toString());
            }
            merged.put(entry.getKey(), zoneTotal);
            added = added.add(addAmt);
        }
        if (merged.size() > maxZonesPerPlayer) {
            return ActionOutcome.fail("wager.too_many", Integer.toString(maxZonesPerPlayer));
        }
        BigInteger newRoundTotal = currentStake.add(added);
        if (newRoundTotal.compareTo(maxRoundTotal) > 0) {
            return ActionOutcome.fail("wager.round_limit", maxRoundTotal.toString());
        }
        if (availableBalance != null && newRoundTotal.compareTo(availableBalance) > 0) {
            return ActionOutcome.fail("wager.insufficient");
        }
        zones.put(playerId, merged);
        previous.forEach((bet, amt) -> appendUndo(playerId, new PlacedChip(bet, amt)));
        return ActionOutcome.ok(newRoundTotal);
    }

    ActionOutcome doubleBets(UUID playerId, BigInteger minimum, BigInteger maxPerZone,
                             BigInteger maxRoundTotal, BigInteger availableBalance) {
        Map<Bet, BigInteger> currentZones = zones.get(playerId);
        if (currentZones == null || currentZones.isEmpty()) {
            return ActionOutcome.fail("roulette.no_bets");
        }
        Map<Bet, BigInteger> doubled = new LinkedHashMap<>(currentZones.size());
        BigInteger newRoundTotal = BigInteger.ZERO;
        for (Map.Entry<Bet, BigInteger> entry : currentZones.entrySet()) {
            BigInteger zoneTotal = entry.getValue().multiply(BigInteger.TWO);
            if (zoneTotal.compareTo(maxPerZone) > 0) {
                return ActionOutcome.fail("wager.limit", minimum.toString(), maxPerZone.toString());
            }
            doubled.put(entry.getKey(), zoneTotal);
            newRoundTotal = newRoundTotal.add(zoneTotal);
        }
        if (newRoundTotal.compareTo(maxRoundTotal) > 0) {
            return ActionOutcome.fail("wager.round_limit", maxRoundTotal.toString());
        }
        if (availableBalance != null && newRoundTotal.compareTo(availableBalance) > 0) {
            return ActionOutcome.fail("wager.insufficient");
        }
        currentZones.forEach((bet, amt) -> appendUndo(playerId, new PlacedChip(bet, amt)));
        zones.put(playerId, doubled);
        return ActionOutcome.ok(newRoundTotal);
    }

    void retainPlayers(Set<UUID> validPlayers) {
        zones.keySet().retainAll(validPlayers);
        undoLogs.keySet().retainAll(validPlayers);
    }

    void clearRound() {
        zones.clear();
        undoLogs.clear();
    }

    Map<UUID, BigInteger> settle(RouletteGame game, Pocket pocket) {
        Map<UUID, BigInteger> gross = new LinkedHashMap<>();
        for (Map.Entry<UUID, Map<Bet, BigInteger>> playerEntry : zones.entrySet()) {
            UUID playerId = playerEntry.getKey();
            Map<Bet, BigInteger> playerZones = playerEntry.getValue();
            if (!playerZones.isEmpty()) {
                lastBets.put(playerId, Map.copyOf(playerZones));
            }
            for (Map.Entry<Bet, BigInteger> zone : playerZones.entrySet()) {
                gross.merge(playerId, game.payout(zone.getKey(), zone.getValue(), pocket), BigInteger::add);
            }
        }
        return gross;
    }

    void recordHistory(int pocketNumber) {
        while (history.size() >= TableVisualSnapshot.MAX_ROULETTE_HISTORY) {
            history.removeLast();
        }
        history.addFirst(pocketNumber);
    }

    List<Integer> history() {
        return List.copyOf(history);
    }

    boolean hasBets(UUID playerId) {
        Map<Bet, BigInteger> playerZones = zones.get(playerId);
        return playerZones != null && !playerZones.isEmpty();
    }

    boolean hasLastBets(UUID playerId) {
        Map<Bet, BigInteger> previous = lastBets.get(playerId);
        return previous != null && !previous.isEmpty();
    }

    int undoSize(UUID playerId) {
        Deque<PlacedChip> log = undoLogs.get(playerId);
        return log == null ? 0 : log.size();
    }

    int rememberedPlayerCount() {
        return lastBets.size();
    }

    List<CasinoBlockEntity.WorldChip> toWorldChips(ToIntFunction<UUID> colorResolver) {
        if (zones.isEmpty()) {
            return List.of();
        }
        List<CasinoBlockEntity.WorldChip> worldChips = new ArrayList<>();
        for (Map.Entry<UUID, Map<Bet, BigInteger>> playerEntry : zones.entrySet()) {
            int color = colorResolver.applyAsInt(playerEntry.getKey());
            for (Map.Entry<Bet, BigInteger> zone : playerEntry.getValue().entrySet()) {
                worldChips.add(new CasinoBlockEntity.WorldChip(zone.getKey().id(), color, zone.getValue()));
            }
        }
        return worldChips;
    }

    List<TableVisualSnapshot.RouletteChip> toVisualChips(UUID viewerId, ToIntFunction<UUID> colorResolver) {
        if (zones.isEmpty()) {
            return List.of();
        }
        List<TableVisualSnapshot.RouletteChip> chips = new ArrayList<>();
        for (Map.Entry<UUID, Map<Bet, BigInteger>> playerEntry : zones.entrySet()) {
            UUID owner = playerEntry.getKey();
            int color = colorResolver.applyAsInt(owner);
            boolean mine = owner.equals(viewerId);
            for (Map.Entry<Bet, BigInteger> zone : playerEntry.getValue().entrySet()) {
                chips.add(new TableVisualSnapshot.RouletteChip(zone.getKey().id(), color, zone.getValue(), mine));
            }
        }
        return chips;
    }

    private void appendUndo(UUID playerId, PlacedChip chip) {
        Deque<PlacedChip> log = undoLogs.computeIfAbsent(playerId, ignored -> new ArrayDeque<>());
        while (log.size() >= MAX_UNDO_ENTRIES_PER_PLAYER) {
            log.removeFirst();
        }
        log.addLast(chip);
    }
}
