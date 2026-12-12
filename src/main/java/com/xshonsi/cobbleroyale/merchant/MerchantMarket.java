package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.OfferDefinition;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** The current assortment is durable. Remaining stock is its initial stock minus ledger reservations. */
final class MerchantMarket {
    private static final Gson GSON = new Gson();
    private static final int FORMAT = 1;

    record Window(long startsAt, long renewsAt) {}
    record Lot(String id, String role, int initialStock) {}
    record Cycle(int format, long startsAt, long renewsAt, long turn, List<Lot> lots, Map<String, Long> lastShown) {
        Cycle {
            lots = List.copyOf(lots);
            lastShown = Map.copyOf(lastShown);
        }
    }
    private record Candidate(OfferDefinition offer, long lastShown, boolean overdue, double draw) {}

    private final Path path;
    private final RandomGenerator random;
    private Cycle current;
    private Map<String, Lot> lotsById = Map.of();
    private boolean writeFailed;

    MerchantMarket(Path directory, RandomGenerator random) throws IOException {
        this.path = directory.resolve("market-cycle.json");
        this.random = random;
        if (Files.exists(path)) {
            try {
                install(GSON.fromJson(Files.readString(path), Cycle.class));
            } catch (JsonParseException | IllegalArgumentException | NullPointerException invalid) {
                throw new IOException("Invalid persisted market cycle at " + path, invalid);
            }
        }
    }

    boolean needsRenewal(long now) {
        return writeFailed || current == null || now >= current.renewsAt();
    }

    Cycle current() {
        return current;
    }

    Lot lot(String id) {
        return lotsById.get(id);
    }

    Cycle renew(long now, MerchantConfig config, List<OfferDefinition> available) throws IOException {
        if (writeFailed) {
            throw new IOException("Market is unavailable after an unsuccessful durable write");
        }
        if (!needsRenewal(now)) {
            return current;
        }
        Window window = windowAt(now, config.rotationZone(), config.rotationIntervalSeconds());
        Cycle next;
        if (current != null && window.startsAt() <= current.startsAt()) {
            // A schedule change may put the current interval behind the persisted cycle.
            next = new Cycle(FORMAT, current.startsAt(), window.renewsAt(), current.turn(),
                    current.lots(), current.lastShown());
        } else {
            long turn = current == null ? 1L : Math.addExact(current.turn(), 1L);
            next = select(window, turn, current == null ? Map.of() : current.lastShown(), available, random);
        }
        try {
            persist(next);
        } catch (IOException failure) {
            // A failure after rename may have committed. Do not authorize purchases until a fresh read on restart.
            writeFailed = true;
            throw failure;
        }
        install(next);
        return current;
    }

    private void install(Cycle cycle) {
        if (cycle == null || cycle.format() != FORMAT || cycle.startsAt() >= cycle.renewsAt() || cycle.turn() < 1) {
            throw new IllegalArgumentException("Invalid market cycle header");
        }
        Map<String, Lot> index = new HashMap<>();
        for (Lot lot : cycle.lots()) {
            if (lot.id().isBlank() || MerchantRole.byKey(lot.role()).isEmpty() || lot.initialStock() < 1
                    || index.put(lot.id(), lot) != null) {
                throw new IllegalArgumentException("Invalid or duplicate market offer " + lot.id());
            }
        }
        current = cycle;
        lotsById = Map.copyOf(index);
    }

    private void persist(Cycle cycle) throws IOException {
        Path directory = path.getParent();
        Files.createDirectories(directory);
        Path pending = directory.resolve("market-cycle.json.tmp");
        try (FileChannel file = FileChannel.open(pending, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer bytes = StandardCharsets.UTF_8.encode(GSON.toJson(cycle) + "\n");
            while (bytes.hasRemaining()) {
                file.write(bytes);
            }
            file.force(true);
        }
        Files.move(pending, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        try (FileChannel handle = FileChannel.open(directory, StandardOpenOption.READ)) {
            handle.force(true);
        }
    }

    /** Calendar boundaries are anchored to local midnight. DST gaps omit impossible times. */
    static Window windowAt(long epochMillis, ZoneId zone, int seconds) {
        if (seconds < 1 || seconds > 86_400) {
            throw new IllegalArgumentException("Market interval seconds out of range");
        }
        LocalDate today = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate();
        long previous = Long.MIN_VALUE;
        long next = Long.MAX_VALUE;
        for (int dayOffset = -1; dayOffset <= 1; dayOffset++) {
            LocalDate date = today.plusDays(dayOffset);
            for (int clockSeconds = 0; clockSeconds < 86_400; clockSeconds += seconds) {
                LocalDateTime boundary = date.atStartOfDay().plusSeconds(clockSeconds);
                List<ZoneOffset> offsets = zone.getRules().getValidOffsets(boundary);
                if (offsets.isEmpty()) {
                    continue;
                }
                // Select the first occurrence if a local boundary is repeated at the autumn clock change.
                long candidate = boundary.toInstant(offsets.getFirst()).toEpochMilli();
                if (candidate <= epochMillis) {
                    previous = Math.max(previous, candidate);
                } else {
                    next = Math.min(next, candidate);
                }
            }
        }
        return new Window(previous, next);
    }

    static Cycle select(Window window, long turn, Map<String, Long> history, List<OfferDefinition> offers,
                        RandomGenerator random) {
        Map<MerchantRole, List<OfferDefinition>> groups = new EnumMap<>(MerchantRole.class);
        for (OfferDefinition offer : offers) {
            groups.computeIfAbsent(offer.role(), ignored -> new ArrayList<>()).add(offer);
        }
        List<Lot> lots = new ArrayList<>();
        Map<String, Long> lastShown = new LinkedHashMap<>(history);
        for (MerchantRole role : MerchantRole.values()) {
            List<OfferDefinition> group = groups.getOrDefault(role, List.of());
            int limit = slots(role);
            long overdueAge = 2L * Math.ceilDiv(group.size(), limit);
            List<Candidate> ranked = new ArrayList<>();
            for (OfferDefinition offer : group) {
                long last = history.getOrDefault(offer.offerId(), 0L);
                double draw = -Math.log1p(-random.nextDouble()) / offer.weight();
                ranked.add(new Candidate(offer, last, turn - last >= overdueAge, draw));
            }
            ranked.sort(Comparator.comparing(Candidate::overdue).reversed()
                    .thenComparingLong(candidate -> candidate.overdue() ? candidate.lastShown() : 0L)
                    .thenComparingDouble(Candidate::draw)
                    .thenComparing(candidate -> candidate.offer().offerId()));
            for (Candidate candidate : ranked.subList(0, Math.min(limit, ranked.size()))) {
                OfferDefinition offer = candidate.offer();
                lots.add(new Lot(offer.offerId(), role.key(), offer.maxStock()));
                lastShown.put(offer.offerId(), turn);
            }
        }
        return new Cycle(FORMAT, window.startsAt(), window.renewsAt(), turn, lots, lastShown);
    }

    static int slots(MerchantRole role) {
        return switch (role) {
            case CASHIER, PRIZE_DEALER, TM_INSTRUCTOR -> 20;
            case CHIP_DEALER, BANKER, BATTLE_GEAR, SNACKMASTER -> 15;
            case MR_LUCKY -> 6;
        };
    }
}
