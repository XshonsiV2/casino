package com.xshonsi.cobbleroyale.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.ai.AiProfile;
import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.math.BigInteger;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public record CasinoConfig(
        int schemaVersion,
        boolean economyEnabled,
        SettlementMode settlementMode,
        boolean demoOnlyMode,
        List<String> disabledGames,
        int maxRoundsPerSession,
        AiProfile defaultPokerAiProfile,
        boolean soundEnabled,
        float soundVolume,
        BigInteger minimumWager,
        BigInteger maximumWager,
        BigInteger maximumRoundTotal,
        int reservationTicks,
        int rouletteSeats,
        int rouletteBetsPerPlayer,
        int spectatorLimit,
        int bettingTicks,
        int actionTicks,
        int animationTicks,
        int resultTicks,
        SlotRules slots,
        RouletteRules europeanRoulette,
        RouletteRules americanRoulette,
        BlackjackRound.Rules blackjack,
        HoldemRound.Rules poker,
        boolean v3NaturalGenerationEnabled,
        int adminPermissionLevel,
        int structureAdminPermissionLevel,
        long maxStructurePlacementVolume,
        MinigameFundingPolicy minigameFundingPolicy,
        Map<String, BigInteger> minigameWagers,
        WorldgenSettings worldgen
) {
    public enum MinigameFundingState {
        FUNDED,
        EXPLICIT_PRACTICE,
        UNCONFIGURED_WAGER
    }

    public record MinigameFundingResolution(
            MinigameFundingState state,
            BigInteger wager,
            String diagnosticReason
    ) {
        public MinigameFundingResolution {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(diagnosticReason, "diagnosticReason");
            if (state == MinigameFundingState.FUNDED && (wager == null || wager.signum() <= 0)) {
                throw new IllegalArgumentException("FUNDED resolution requires a positive wager");
            }
            if (state != MinigameFundingState.FUNDED && wager != null) {
                throw new IllegalArgumentException("Non-funded resolution must not carry a wager");
            }
        }

        public boolean isFunded() {
            return state == MinigameFundingState.FUNDED;
        }

        public boolean isExplicitPractice() {
            return state == MinigameFundingState.EXPLICIT_PRACTICE;
        }

        public boolean isUnconfiguredWager() {
            return state == MinigameFundingState.UNCONFIGURED_WAGER;
        }
    }

    /**
     * Validated natural world generation settings applied directly by the Minecraft 1.21.1
     * structure placement and terrain-suitability pipeline when {@code v3NaturalGenerationEnabled} is true.
     */
    public record WorldgenSettings(
            boolean palaceEnabled,
            boolean salonEnabled,
            int palaceSpacingChunks,
            int palaceSeparationChunks,
            int salonSpacingChunks,
            int salonSeparationChunks,
            int minInterCasinoChunks,
            int minSpawnDistanceBlocks,
            int minY,
            int maxY,
            int maxTerrainSlope,
            List<String> allowedBiomes,
            List<String> allowedDimensions
    ) {
        public static final int DEFAULT_PALACE_SPACING = 96;
        public static final int DEFAULT_PALACE_SEPARATION = 64;
        public static final int DEFAULT_SALON_SPACING = 72;
        public static final int DEFAULT_SALON_SEPARATION = 48;
        public static final int DEFAULT_MIN_INTER_CASINO_CHUNKS = 24;
        public static final int DEFAULT_MIN_SPAWN_DISTANCE_BLOCKS = 512;
        public static final int DEFAULT_MIN_Y = 62;
        public static final int DEFAULT_MAX_Y = 128;
        public static final int DEFAULT_MAX_TERRAIN_SLOPE = 6;
        public static final List<String> DEFAULT_ALLOWED_BIOMES = List.of(
                "minecraft:plains",
                "minecraft:sunflower_plains",
                "minecraft:meadow",
                "minecraft:savanna",
                "minecraft:cherry_grove"
        );
        public static final List<String> DEFAULT_ALLOWED_DIMENSIONS = List.of("minecraft:overworld");

        public WorldgenSettings {
            if (palaceSpacingChunks < 16 || palaceSpacingChunks > 512
                    || palaceSeparationChunks < 8 || palaceSeparationChunks >= palaceSpacingChunks) {
                throw new IllegalArgumentException("Invalid worldgen palace spacing/separation");
            }
            if (salonSpacingChunks < 16 || salonSpacingChunks > 512
                    || salonSeparationChunks < 8 || salonSeparationChunks >= salonSpacingChunks) {
                throw new IllegalArgumentException("Invalid worldgen salon spacing/separation");
            }
            if (minInterCasinoChunks < 10 || minInterCasinoChunks > 128) {
                throw new IllegalArgumentException("minInterCasinoChunks must be between 10 and 128");
            }
            if (minSpawnDistanceBlocks < 0 || minSpawnDistanceBlocks > 100_000) {
                throw new IllegalArgumentException("minSpawnDistanceBlocks must be between 0 and 100000");
            }
            if (minY < -64 || maxY > 300 || maxY <= minY + 8) {
                throw new IllegalArgumentException("Invalid worldgen altitude band [" + minY + ", " + maxY + "]");
            }
            if (maxTerrainSlope < 0 || maxTerrainSlope > 10) {
                throw new IllegalArgumentException("maxTerrainSlope must be between 0 and 10");
            }
            allowedBiomes = normalizeResourceIds(allowedBiomes, DEFAULT_ALLOWED_BIOMES, "allowedBiomes");
            allowedDimensions = normalizeResourceIds(allowedDimensions, DEFAULT_ALLOWED_DIMENSIONS, "allowedDimensions");
        }

        private static List<String> normalizeResourceIds(List<String> input, List<String> fallback, String field) {
            List<String> source = input == null ? fallback : input;
            List<String> cleaned = source.stream()
                    .filter(Objects::nonNull)
                    .map(s -> s.toLowerCase(Locale.ROOT).trim())
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .toList();
            if (cleaned.isEmpty()) {
                throw new IllegalArgumentException(field + " must not be empty");
            }
            for (String id : cleaned) {
                if (!id.contains(":") || id.startsWith(":") || id.endsWith(":")) {
                    throw new IllegalArgumentException("Invalid resource ID in " + field + ": " + id);
                }
            }
            return cleaned;
        }

        public static WorldgenSettings defaults() {
            return new WorldgenSettings(
                    true, true,
                    DEFAULT_PALACE_SPACING, DEFAULT_PALACE_SEPARATION,
                    DEFAULT_SALON_SPACING, DEFAULT_SALON_SEPARATION,
                    DEFAULT_MIN_INTER_CASINO_CHUNKS,
                    DEFAULT_MIN_SPAWN_DISTANCE_BLOCKS,
                    DEFAULT_MIN_Y, DEFAULT_MAX_Y, DEFAULT_MAX_TERRAIN_SLOPE,
                    DEFAULT_ALLOWED_BIOMES, DEFAULT_ALLOWED_DIMENSIONS
            );
        }
    }

    public static final int SCHEMA = 7;
    private static final boolean DEFAULT_NATURAL_GENERATION = true;
    public static final int DEFAULT_ADMIN_PERMISSION_LEVEL = 2;
    public static final int DEFAULT_STRUCTURE_ADMIN_PERMISSION_LEVEL = 3;
    public static final long DEFAULT_MAX_STRUCTURE_PLACEMENT_VOLUME = 300_000L;
    public static final long MIN_STRUCTURE_PLACEMENT_VOLUME = 10_000L;
    public static final long MAX_STRUCTURE_PLACEMENT_VOLUME = 1_000_000L;
    public static final BigInteger LEGACY_DEFAULT_MAXIMUM_WAGER = BigInteger.valueOf(100_000L);
    public static final BigInteger DEFAULT_MAXIMUM_WAGER = MoneyFormat.DEFAULT_MAXIMUM_WAGER;
    public static final BigInteger DEFAULT_MINIGAME_WAGER = BigInteger.valueOf(100L);
    public static final BigInteger DEFAULT_OMAHA_BUY_IN = BigInteger.valueOf(OmahaRound.STARTING_ROUND_TOKENS);
    public static final Map<String, BigInteger> DEFAULT_MINIGAME_WAGERS = buildDefaultMinigameWagers();
    public static final int DEFAULT_BETTING_TICKS = 600;
    public static final SettlementMode DEFAULT_SETTLEMENT_MODE = SettlementMode.INSTANT;

    private static Map<String, BigInteger> buildDefaultMinigameWagers() {
        var map = new LinkedHashMap<String, BigInteger>();
        for (MinigameId id : MinigameId.values()) {
            map.put(id.id(), id == MinigameId.OMAHA ? DEFAULT_OMAHA_BUY_IN : DEFAULT_MINIGAME_WAGER);
        }
        return Map.copyOf(map);
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("cobbleroyale");
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public CasinoConfig {
        if (schemaVersion != SCHEMA) {
            throw new IllegalArgumentException("Unsupported schemaVersion " + schemaVersion);
        }
        if (settlementMode == null) {
            settlementMode = DEFAULT_SETTLEMENT_MODE;
        }
        disabledGames = disabledGames == null ? List.of() : disabledGames.stream()
                .filter(Objects::nonNull)
                .map(s -> s.toLowerCase(Locale.ROOT).trim())
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        for (String gameId : disabledGames) {
            if (!isKnownGameId(gameId)) {
                LOGGER.warn("Unknown game id '{}' in disabledGames configuration", gameId);
            }
        }
        if (maxRoundsPerSession < 0 || maxRoundsPerSession > 100_000) {
            throw new IllegalArgumentException("maxRoundsPerSession must be between 0 and 100000");
        }
        if (defaultPokerAiProfile == null) {
            defaultPokerAiProfile = AiProfile.BALANCED;
        }
        if (Float.isNaN(soundVolume) || soundVolume < 0.0F || soundVolume > 1.0F) {
            throw new IllegalArgumentException("soundVolume must be between 0.0 and 1.0");
        }
        Objects.requireNonNull(minimumWager, "minimumWager");
        Objects.requireNonNull(maximumWager, "maximumWager");
        if (maximumRoundTotal == null) {
            maximumRoundTotal = maximumWager;
        }
        if (minimumWager.signum() <= 0 || maximumWager.compareTo(minimumWager) < 0
                || maximumWager.toString().length() > 30) {
            throw new IllegalArgumentException("Invalid minimumWager or maximumWager");
        }
        if (maximumRoundTotal.compareTo(minimumWager) < 0 || maximumRoundTotal.toString().length() > 30) {
            throw new IllegalArgumentException("Invalid maximumRoundTotal");
        }
        if (Objects.requireNonNull(poker, "poker").bigBlind().compareTo(maximumWager) > 0) {
            throw new IllegalArgumentException("poker.bigBlind exceeds maximumWager");
        }
        Objects.requireNonNull(minigameFundingPolicy, "minigameFundingPolicy");
        if (minigameWagers == null) {
            minigameWagers = Map.of();
        } else {
            for (var entry : minigameWagers.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    throw new IllegalArgumentException("minigameWagers cannot contain null keys or values");
                }
            }
            minigameWagers = Map.copyOf(minigameWagers);
        }
        for (var entry : minigameWagers.entrySet()) {
            String id = entry.getKey();
            BigInteger wager = entry.getValue();
            if (!MinigameId.isKnown(id) || !MinigameId.byId(id).id().equals(id)
                    || wager.compareTo(minimumWager) < 0 || wager.compareTo(maximumWager) > 0
                    || wager.compareTo(maximumRoundTotal) > 0) {
                throw new IllegalArgumentException("Invalid minigameWagers entry for " + id);
            }
            if (id.equals(MinigameId.OMAHA.id())
                    && wager.remainder(BigInteger.valueOf(OmahaRound.STARTING_ROUND_TOKENS)).signum() != 0) {
                throw new IllegalArgumentException("Omaha's buy-in must be divisible by its 1000 starting chips");
            }
        }
        validateTicks("reservationTicks", reservationTicks);
        if (rouletteSeats < 2 || rouletteSeats > 9 || rouletteBetsPerPlayer < 1 || rouletteBetsPerPlayer > 32
                || spectatorLimit < 9 || spectatorLimit > 64) {
            throw new IllegalArgumentException("Invalid rouletteSeats, rouletteBetsPerPlayer or spectatorLimit");
        }
        validateTicks("bettingTicks", bettingTicks);
        validateTicks("actionTicks", actionTicks);
        validateTicks("animationTicks", animationTicks);
        validateTicks("resultTicks", resultTicks);
        Objects.requireNonNull(slots, "slots");
        if (Objects.requireNonNull(europeanRoulette, "europeanRoulette").doubleZero()
                || !Objects.requireNonNull(americanRoulette, "americanRoulette").doubleZero()) {
            throw new IllegalArgumentException("Roulette wheel rules do not match their table types");
        }
        Objects.requireNonNull(blackjack, "blackjack");
        if (adminPermissionLevel == 0) {
            adminPermissionLevel = DEFAULT_ADMIN_PERMISSION_LEVEL;
        }
        if (adminPermissionLevel < 2 || adminPermissionLevel > 4) {
            throw new IllegalArgumentException("adminPermissionLevel must be between 2 and 4");
        }
        if (structureAdminPermissionLevel == 0) {
            structureAdminPermissionLevel = DEFAULT_STRUCTURE_ADMIN_PERMISSION_LEVEL;
        }
        if (structureAdminPermissionLevel < 2 || structureAdminPermissionLevel > 4) {
            throw new IllegalArgumentException("structureAdminPermissionLevel must be between 2 and 4");
        }
        if (maxStructurePlacementVolume == 0L) {
            maxStructurePlacementVolume = DEFAULT_MAX_STRUCTURE_PLACEMENT_VOLUME;
        }
        if (maxStructurePlacementVolume < MIN_STRUCTURE_PLACEMENT_VOLUME
                || maxStructurePlacementVolume > MAX_STRUCTURE_PLACEMENT_VOLUME) {
            throw new IllegalArgumentException("maxStructurePlacementVolume must be between "
                    + MIN_STRUCTURE_PLACEMENT_VOLUME + " and " + MAX_STRUCTURE_PLACEMENT_VOLUME);
        }
        if (worldgen == null) {
            worldgen = WorldgenSettings.defaults();
        }
    }

    /** Backward-compatible 31-arg constructor inferring minigameFundingPolicy from minigameWagers. */
    public CasinoConfig(
            int schemaVersion, boolean economyEnabled, SettlementMode settlementMode, boolean demoOnlyMode,
            List<String> disabledGames, int maxRoundsPerSession, AiProfile defaultPokerAiProfile,
            boolean soundEnabled, float soundVolume, BigInteger minimumWager, BigInteger maximumWager,
            BigInteger maximumRoundTotal, int reservationTicks, int rouletteSeats, int rouletteBetsPerPlayer,
            int spectatorLimit, int bettingTicks, int actionTicks, int animationTicks, int resultTicks,
            SlotRules slots, RouletteRules europeanRoulette, RouletteRules americanRoulette,
            BlackjackRound.Rules blackjack, HoldemRound.Rules poker, boolean v3NaturalGenerationEnabled,
            int adminPermissionLevel, int structureAdminPermissionLevel, long maxStructurePlacementVolume,
            Map<String, BigInteger> minigameWagers, WorldgenSettings worldgen
    ) {
        this(schemaVersion, economyEnabled, settlementMode, demoOnlyMode, disabledGames, maxRoundsPerSession,
                defaultPokerAiProfile, soundEnabled, soundVolume, minimumWager, maximumWager, maximumRoundTotal,
                reservationTicks, rouletteSeats, rouletteBetsPerPlayer, spectatorLimit, bettingTicks, actionTicks,
                animationTicks, resultTicks, slots, europeanRoulette, americanRoulette, blackjack, poker,
                v3NaturalGenerationEnabled, adminPermissionLevel, structureAdminPermissionLevel,
                maxStructurePlacementVolume,
                inferPolicyFromWagers(minigameWagers, minimumWager, maximumWager, maximumRoundTotal),
                minigameWagers, worldgen);
    }

    /** Backward-compatible 30-arg constructor delegating policy inference and worldgen defaults. */
    public CasinoConfig(
            int schemaVersion, boolean economyEnabled, SettlementMode settlementMode, boolean demoOnlyMode,
            List<String> disabledGames, int maxRoundsPerSession, AiProfile defaultPokerAiProfile,
            boolean soundEnabled, float soundVolume, BigInteger minimumWager, BigInteger maximumWager,
            BigInteger maximumRoundTotal, int reservationTicks, int rouletteSeats, int rouletteBetsPerPlayer,
            int spectatorLimit, int bettingTicks, int actionTicks, int animationTicks, int resultTicks,
            SlotRules slots, RouletteRules europeanRoulette, RouletteRules americanRoulette,
            BlackjackRound.Rules blackjack, HoldemRound.Rules poker, boolean v3NaturalGenerationEnabled,
            int adminPermissionLevel, int structureAdminPermissionLevel, long maxStructurePlacementVolume,
            Map<String, BigInteger> minigameWagers
    ) {
        this(schemaVersion, economyEnabled, settlementMode, demoOnlyMode, disabledGames, maxRoundsPerSession,
                defaultPokerAiProfile, soundEnabled, soundVolume, minimumWager, maximumWager, maximumRoundTotal,
                reservationTicks, rouletteSeats, rouletteBetsPerPlayer, spectatorLimit, bettingTicks, actionTicks,
                animationTicks, resultTicks, slots, europeanRoulette, americanRoulette, blackjack, poker,
                v3NaturalGenerationEnabled, adminPermissionLevel, structureAdminPermissionLevel,
                maxStructurePlacementVolume,
                inferPolicyFromWagers(minigameWagers, minimumWager, maximumWager, maximumRoundTotal),
                minigameWagers, WorldgenSettings.defaults());
    }

    /** Backward-compatible V3.0 constructor delegating V3.1 admin, structure placement & worldgen defaults. */
    public CasinoConfig(
            int schemaVersion, boolean economyEnabled, SettlementMode settlementMode, boolean demoOnlyMode,
            List<String> disabledGames, int maxRoundsPerSession, AiProfile defaultPokerAiProfile,
            boolean soundEnabled, float soundVolume, BigInteger minimumWager, BigInteger maximumWager,
            BigInteger maximumRoundTotal, int reservationTicks, int rouletteSeats, int rouletteBetsPerPlayer,
            int spectatorLimit, int bettingTicks, int actionTicks, int animationTicks, int resultTicks,
            SlotRules slots, RouletteRules europeanRoulette, RouletteRules americanRoulette,
            BlackjackRound.Rules blackjack, HoldemRound.Rules poker, boolean v3NaturalGenerationEnabled
    ) {
        this(schemaVersion, economyEnabled, settlementMode, demoOnlyMode, disabledGames, maxRoundsPerSession,
                defaultPokerAiProfile, soundEnabled, soundVolume, minimumWager, maximumWager, maximumRoundTotal,
                reservationTicks, rouletteSeats, rouletteBetsPerPlayer, spectatorLimit, bettingTicks, actionTicks,
                animationTicks, resultTicks, slots, europeanRoulette, americanRoulette, blackjack, poker,
                v3NaturalGenerationEnabled, DEFAULT_ADMIN_PERMISSION_LEVEL,
                DEFAULT_STRUCTURE_ADMIN_PERMISSION_LEVEL, DEFAULT_MAX_STRUCTURE_PLACEMENT_VOLUME,
                MinigameFundingPolicy.PRACTICE, Map.of(), WorldgenSettings.defaults());
    }

    private static MinigameFundingPolicy inferPolicyFromWagers(
            Map<String, BigInteger> wagers, BigInteger min, BigInteger max, BigInteger roundMax) {
        if (wagers == null || wagers.isEmpty()) {
            return MinigameFundingPolicy.PRACTICE;
        }
        if (min != null && max != null) {
            BigInteger effectiveRoundMax = roundMax == null ? max : roundMax;
            if (matchesDefaultMinigameWagers(wagers, defaultMinigameWagersForBounds(min, max, effectiveRoundMax))) {
                return MinigameFundingPolicy.DEFAULT_FUNDED;
            }
        }
        return MinigameFundingPolicy.CUSTOM;
    }

    public boolean isGameEnabled(GameKind kind) {
        return !disabledGames.contains(kind.id());
    }

    public boolean isMinigameEnabled(MinigameId id) {
        return !disabledGames.contains(id.id());
    }

    /**
     * Authoritative funding resolution for a Grand V3 minigame.
     * In {@link MinigameFundingPolicy#DEFAULT_FUNDED}, a missing key NEVER silently degrades to practice:
     * it either resolves to the valid adapted default wager or yields {@link MinigameFundingState#UNCONFIGURED_WAGER}.
     */
    public MinigameFundingResolution resolveMinigameFunding(MinigameId id) {
        Objects.requireNonNull(id, "id");
        if (demoOnlyMode) {
            return new MinigameFundingResolution(MinigameFundingState.EXPLICIT_PRACTICE, null, "demo_only_mode");
        }
        return switch (minigameFundingPolicy) {
            case PRACTICE -> new MinigameFundingResolution(
                    MinigameFundingState.EXPLICIT_PRACTICE, null, "policy_practice");
            case CUSTOM -> {
                BigInteger configured = minigameWagers.get(id.id());
                if (configured != null) {
                    yield new MinigameFundingResolution(MinigameFundingState.FUNDED, configured, "configured_custom");
                }
                yield new MinigameFundingResolution(
                        MinigameFundingState.EXPLICIT_PRACTICE, null, "custom_unlisted_game");
            }
            case DEFAULT_FUNDED -> {
                BigInteger configured = minigameWagers.get(id.id());
                if (configured != null) {
                    yield new MinigameFundingResolution(MinigameFundingState.FUNDED, configured, "configured_default");
                }
                BigInteger computed = defaultWagerForBounds(id, minimumWager, maximumWager, maximumRoundTotal);
                if (computed != null) {
                    yield new MinigameFundingResolution(MinigameFundingState.FUNDED, computed, "resolved_default");
                }
                yield new MinigameFundingResolution(
                        MinigameFundingState.UNCONFIGURED_WAGER, null, "omaha_cap_below_minimum_buyin");
            }
        };
    }

    public BigInteger minigameWager(MinigameId id) {
        return resolveMinigameFunding(id).wager();
    }

    /** Returns canonical MinigameIds that lack a funded wager entry under CUSTOM policy. */
    public List<MinigameId> unfundedCustomMinigames() {
        if (minigameFundingPolicy != MinigameFundingPolicy.CUSTOM) {
            return List.of();
        }
        List<MinigameId> missing = new ArrayList<>();
        for (MinigameId id : MinigameId.values()) {
            if (!minigameWagers.containsKey(id.id())) {
                missing.add(id);
            }
        }
        return List.copyOf(missing);
    }

    /** Returns a copy of this config migrated to DEFAULT_FUNDED with adapted default wagers for current bounds. */
    public CasinoConfig withDefaultFundedWagers() {
        Map<String, BigInteger> targetWagers = defaultMinigameWagersForBounds(minimumWager, maximumWager, maximumRoundTotal);
        return new CasinoConfig(
                SCHEMA, economyEnabled, settlementMode, demoOnlyMode, disabledGames, maxRoundsPerSession,
                defaultPokerAiProfile, soundEnabled, soundVolume, minimumWager, maximumWager, maximumRoundTotal,
                reservationTicks, rouletteSeats, rouletteBetsPerPlayer, spectatorLimit, bettingTicks, actionTicks,
                animationTicks, resultTicks, slots, europeanRoulette, americanRoulette, blackjack, poker,
                v3NaturalGenerationEnabled, adminPermissionLevel, structureAdminPermissionLevel,
                maxStructurePlacementVolume, MinigameFundingPolicy.DEFAULT_FUNDED, targetWagers, worldgen
        );
    }

    public static CasinoConfig defaults() {
        return new CasinoConfig(SCHEMA, true, DEFAULT_SETTLEMENT_MODE, false, List.of(), 0,
                AiProfile.BALANCED, true, 0.55F, BigInteger.ONE, DEFAULT_MAXIMUM_WAGER,
                DEFAULT_MAXIMUM_WAGER, 6_800, 6, 32, 32, DEFAULT_BETTING_TICKS, 600, 80, 140, SlotRules.defaults(),
                RouletteRules.european(), RouletteRules.american(), BlackjackRound.Rules.defaults(),
                HoldemRound.Rules.defaults(), DEFAULT_NATURAL_GENERATION, DEFAULT_ADMIN_PERMISSION_LEVEL,
                DEFAULT_STRUCTURE_ADMIN_PERMISSION_LEVEL, DEFAULT_MAX_STRUCTURE_PLACEMENT_VOLUME,
                MinigameFundingPolicy.DEFAULT_FUNDED, DEFAULT_MINIGAME_WAGERS, WorldgenSettings.defaults());
    }

    public static CasinoConfig disabledDefaults() {
        CasinoConfig base = defaults();
        return new CasinoConfig(base.schemaVersion(), false, base.settlementMode(), base.demoOnlyMode(),
                base.disabledGames(), base.maxRoundsPerSession(), base.defaultPokerAiProfile(),
                base.soundEnabled(), base.soundVolume(), base.minimumWager(),
                base.maximumWager(), base.maximumRoundTotal(), base.reservationTicks(), base.rouletteSeats(),
                base.rouletteBetsPerPlayer(), base.spectatorLimit(), base.bettingTicks(), base.actionTicks(),
                base.animationTicks(), base.resultTicks(), base.slots(), base.europeanRoulette(),
                base.americanRoulette(), base.blackjack(), base.poker(), false,
                base.adminPermissionLevel(), base.structureAdminPermissionLevel(), base.maxStructurePlacementVolume(),
                MinigameFundingPolicy.DEFAULT_FUNDED, DEFAULT_MINIGAME_WAGERS, base.worldgen());
    }

    public static CasinoConfig load(Path path) throws IOException {
        if (!Files.exists(path)) {
            CasinoConfig initial = defaults();
            write(path, initial);
            return initial;
        }

        JsonObject object;
        try (Reader reader = Files.newBufferedReader(path)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed == null || !parsed.isJsonObject()) {
                throw new IllegalArgumentException("Config root must be a JSON object");
            }
            object = parsed.getAsJsonObject();
        }
        Map<String, BigInteger> rawWagers = validateAndParseMinigameWagersJson(object);
        MinigameFundingPolicy explicitPolicy = parseFundingPolicyJson(object);
        JsonElement schema = object.get("schemaVersion");
        int version = schema == null ? 0 : schema.getAsInt();
        if (version >= 0 && version < SCHEMA) {
            JsonObject migrated = GSON.toJsonTree(defaults()).getAsJsonObject();
            object.entrySet().forEach(entry -> migrated.add(entry.getKey(), entry.getValue()));

            if (version <= 1) {
                BigInteger effectiveMax = DEFAULT_MAXIMUM_WAGER;
                JsonElement savedMax = object.get("maximumWager");
                if (savedMax != null && !savedMax.isJsonNull()) {
                    BigInteger parsedMax = savedMax.getAsBigInteger();
                    if (parsedMax.equals(LEGACY_DEFAULT_MAXIMUM_WAGER)) {
                        migrated.addProperty("maximumWager", DEFAULT_MAXIMUM_WAGER);
                    } else {
                        effectiveMax = parsedMax;
                        LOGGER.info("Casinomon Royale config migration (v{} -> v{}): preserving customized maximumWager={}",
                                version, SCHEMA, parsedMax);
                    }
                } else {
                    migrated.addProperty("maximumWager", DEFAULT_MAXIMUM_WAGER);
                }

                JsonElement savedRoundTotal = object.get("maximumRoundTotal");
                if (savedRoundTotal == null || savedRoundTotal.isJsonNull()) {
                    migrated.addProperty("maximumRoundTotal", effectiveMax);
                }
            }

            JsonElement savedMode = object.get("settlementMode");
            if (savedMode == null || savedMode.isJsonNull()) {
                migrated.addProperty("settlementMode", DEFAULT_SETTLEMENT_MODE.name());
            }

            if (version <= 3) {
                JsonElement savedSlots = object.get("slots");
                if (savedSlots != null && savedSlots.isJsonObject()) {
                    JsonObject slotsObj = savedSlots.getAsJsonObject();
                    if (!slotsObj.has("paylines")) {
                        SlotRules parsedLegacy = GSON.fromJson(slotsObj, SlotRules.class);
                        SlotRules oldDefault = SlotRules.legacySingleLineDefaults();
                        if (parsedLegacy.weights().equals(oldDefault.weights())
                                && parsedLegacy.tripleMultipliers().equals(oldDefault.tripleMultipliers())
                                && parsedLegacy.pairMultiplier() == oldDefault.pairMultiplier()) {
                            migrated.add("slots", GSON.toJsonTree(SlotRules.defaults()));
                        } else {
                            slotsObj.addProperty("paylines", 1);
                            migrated.add("slots", slotsObj);
                        }
                    }
                }
            }

            mergeWorldgenObject(migrated);

            MinigameFundingPolicy resolvedPolicy;
            Map<String, BigInteger> expectedDefaults = defaultMinigameWagersForJson(migrated);
            if (explicitPolicy != null) {
                resolvedPolicy = explicitPolicy;
                if (resolvedPolicy == MinigameFundingPolicy.DEFAULT_FUNDED && rawWagers == null) {
                    migrated.add("minigameWagers", GSON.toJsonTree(expectedDefaults));
                }
            } else if (rawWagers == null) {
                resolvedPolicy = MinigameFundingPolicy.DEFAULT_FUNDED;
                migrated.add("minigameWagers", GSON.toJsonTree(expectedDefaults));
                LOGGER.info("Casinomon Royale config migration (v{} -> v{}): absent minigameWagers migrated to DEFAULT_FUNDED",
                        version, SCHEMA);
            } else if (rawWagers.isEmpty()) {
                resolvedPolicy = MinigameFundingPolicy.PRACTICE;
                migrated.add("minigameWagers", GSON.toJsonTree(Map.of()));
                LOGGER.warn("Casinomon Royale config migration (v{} -> v{}): preserved legacy empty minigameWagers {{}} as PRACTICE. "
                        + "Real wagers were NOT auto-enabled. If upgrading from an older default config and you want CobbleDollars "
                        + "enabled on all 12 Grand tables, run '/casino admin economy migrate-default-wagers inspect'.",
                        version, SCHEMA);
            } else if (matchesDefaultMinigameWagers(rawWagers, expectedDefaults)) {
                resolvedPolicy = MinigameFundingPolicy.DEFAULT_FUNDED;
                LOGGER.info("Casinomon Royale config migration (v{} -> v{}): complete default minigameWagers migrated to DEFAULT_FUNDED",
                        version, SCHEMA);
            } else {
                resolvedPolicy = MinigameFundingPolicy.CUSTOM;
                logCustomPartialWarning(rawWagers, version, true);
            }

            migrated.addProperty("minigameFundingPolicy", resolvedPolicy.name());
            migrated.addProperty("schemaVersion", SCHEMA);
            CasinoConfig config = GSON.fromJson(migrated, CasinoConfig.class);
            write(path, config);
            return config;
        }

        JsonElement savedMode = object.get("settlementMode");
        if (savedMode != null && !savedMode.isJsonNull()) {
            SettlementMode.valueOf(savedMode.getAsString());
        }
        JsonElement savedAi = object.get("defaultPokerAiProfile");
        if (savedAi != null && !savedAi.isJsonNull()) {
            AiProfile.valueOf(savedAi.getAsString());
        }

        Map<String, BigInteger> expectedDefaults = defaultMinigameWagersForJson(object);
        MinigameFundingPolicy effectivePolicy = explicitPolicy;
        if (effectivePolicy == null) {
            if (rawWagers == null) {
                effectivePolicy = MinigameFundingPolicy.DEFAULT_FUNDED;
                object.add("minigameWagers", GSON.toJsonTree(expectedDefaults));
                LOGGER.info("Casinomon Royale config (schema {}): absent minigameFundingPolicy and minigameWagers defaulted to DEFAULT_FUNDED", SCHEMA);
            } else if (rawWagers.isEmpty()) {
                effectivePolicy = MinigameFundingPolicy.PRACTICE;
                LOGGER.warn("Casinomon Royale config (schema {}): absent minigameFundingPolicy with empty minigameWagers {{}} inferred as PRACTICE.", SCHEMA);
            } else if (matchesDefaultMinigameWagers(rawWagers, expectedDefaults)) {
                effectivePolicy = MinigameFundingPolicy.DEFAULT_FUNDED;
            } else {
                effectivePolicy = MinigameFundingPolicy.CUSTOM;
            }
            object.addProperty("minigameFundingPolicy", effectivePolicy.name());
        } else if (effectivePolicy == MinigameFundingPolicy.DEFAULT_FUNDED && rawWagers == null) {
            object.add("minigameWagers", GSON.toJsonTree(expectedDefaults));
            LOGGER.info("Casinomon Royale config (schema {}): DEFAULT_FUNDED with absent minigameWagers populated default CobbleDollars wagers", SCHEMA);
        }

        if (!object.has("v3NaturalGenerationEnabled")) {
            object.addProperty("v3NaturalGenerationEnabled", DEFAULT_NATURAL_GENERATION);
        }
        mergeWorldgenObject(object);
        CasinoConfig config = GSON.fromJson(object, CasinoConfig.class);
        if (config.minigameFundingPolicy() == MinigameFundingPolicy.CUSTOM) {
            logCustomPartialWarning(config.minigameWagers(), SCHEMA, false);
        } else if (config.minigameFundingPolicy() == MinigameFundingPolicy.DEFAULT_FUNDED) {
            List<String> missingInMap = new ArrayList<>();
            for (MinigameId id : MinigameId.values()) {
                if (!config.minigameWagers().containsKey(id.id())) {
                    missingInMap.add(id.id());
                }
            }
            if (!missingInMap.isEmpty()) {
                LOGGER.warn("Casinomon Royale config (DEFAULT_FUNDED): minigameWagers omitted {}; missing games resolve to "
                        + "valid defaults or explicit config_error (never silent practice).", missingInMap);
            }
        }
        return config;
    }

    private static void logCustomPartialWarning(Map<String, BigInteger> configured, int sourceSchema, boolean migrating) {
        List<String> unfunded = new ArrayList<>();
        for (MinigameId id : MinigameId.values()) {
            if (!configured.containsKey(id.id())) {
                unfunded.add(id.id());
            }
        }
        if (!unfunded.isEmpty()) {
            String prefix = migrating
                    ? "Casinomon Royale config migration (v" + sourceSchema + " -> v" + SCHEMA + ")"
                    : "Casinomon Royale config (schema " + sourceSchema + ")";
            LOGGER.warn("{}: CUSTOM minigameFundingPolicy has unfunded Grand games {} (total {}/{} unfunded). "
                    + "Missing entries were NOT auto-filled and remain in practice mode. "
                    + "Run '/casino admin economy migrate-default-wagers inspect' to review migrating to DEFAULT_FUNDED.",
                    prefix, unfunded, unfunded.size(), MinigameId.values().length);
        }
    }

    private static void mergeWorldgenObject(JsonObject object) {
        JsonElement savedWorldgen = object.get("worldgen");
        if (savedWorldgen != null && savedWorldgen.isJsonObject()) {
            JsonObject mergedWorldgen = GSON.toJsonTree(WorldgenSettings.defaults()).getAsJsonObject();
            savedWorldgen.getAsJsonObject().entrySet()
                    .forEach(entry -> mergedWorldgen.add(entry.getKey(), entry.getValue()));
            object.add("worldgen", mergedWorldgen);
        }
    }

    public static Map<String, BigInteger> defaultMinigameWagersForBounds(
            BigInteger min, BigInteger max, BigInteger roundMax) {
        Objects.requireNonNull(min, "min");
        Objects.requireNonNull(max, "max");
        BigInteger effectiveRoundMax = roundMax == null ? max : roundMax;
        BigInteger upper = max.min(effectiveRoundMax);
        if (min.compareTo(upper) > 0) {
            return DEFAULT_MINIGAME_WAGERS; // Let compact constructor fail on the real wager-bounds error.
        }
        Map<String, BigInteger> adapted = new LinkedHashMap<>();
        BigInteger omahaUnit = BigInteger.valueOf(OmahaRound.STARTING_ROUND_TOKENS);
        for (MinigameId id : MinigameId.values()) {
            BigInteger stake = defaultWagerForBounds(id, min, max, effectiveRoundMax);
            if (stake != null) {
                adapted.put(id.id(), stake);
            } else {
                LOGGER.warn("Casinomon Royale config: omitting default {} wager because configured wager cap {} is below {}",
                        id.id(), upper, omahaUnit);
            }
        }
        return Map.copyOf(adapted);
    }

    public static BigInteger defaultWagerForBounds(
            MinigameId id, BigInteger min, BigInteger max, BigInteger roundMax) {
        BigInteger upper = max.min(roundMax == null ? max : roundMax);
        if (min.compareTo(upper) > 0) {
            return null;
        }
        if (id == MinigameId.OMAHA) {
            BigInteger omahaUnit = BigInteger.valueOf(OmahaRound.STARTING_ROUND_TOKENS);
            BigInteger units = min.add(omahaUnit.subtract(BigInteger.ONE)).divide(omahaUnit);
            BigInteger buyIn = units.max(BigInteger.ONE).multiply(omahaUnit);
            return buyIn.compareTo(upper) <= 0 ? buyIn : null;
        }
        return DEFAULT_MINIGAME_WAGER.max(min).min(upper);
    }

    private static boolean matchesDefaultMinigameWagers(
            Map<String, BigInteger> actual, Map<String, BigInteger> expectedDefaults) {
        if (actual == null || actual.size() != MinigameId.values().length) {
            return false;
        }
        return actual.equals(expectedDefaults);
    }

    private static Map<String, BigInteger> defaultMinigameWagersForJson(JsonObject object) {
        BigInteger min = readPositiveBigIntOrDefault(object, "minimumWager", BigInteger.ONE);
        BigInteger max = readPositiveBigIntOrDefault(object, "maximumWager", DEFAULT_MAXIMUM_WAGER);
        BigInteger roundMax = readPositiveBigIntOrDefault(object, "maximumRoundTotal", max);
        return defaultMinigameWagersForBounds(min, max, roundMax);
    }

    private static BigInteger readPositiveBigIntOrDefault(JsonObject object, String key, BigInteger fallback) {
        JsonElement el = object.get(key);
        if (el == null || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        try {
            BigInteger val = new BigInteger(el.getAsString());
            return val.signum() > 0 ? val : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static MinigameFundingPolicy parseFundingPolicyJson(JsonObject object) {
        if (!object.has("minigameFundingPolicy")) {
            return null;
        }
        JsonElement element = object.get("minigameFundingPolicy");
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("minigameFundingPolicy must be a valid policy string when present");
        }
        return MinigameFundingPolicy.valueOf(element.getAsString());
    }

    private static Map<String, BigInteger> validateAndParseMinigameWagersJson(JsonObject object) {
        if (!object.has("minigameWagers")) {
            return null;
        }
        JsonElement element = object.get("minigameWagers");
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException("minigameWagers must be a JSON object when present");
        }
        Map<String, BigInteger> parsed = new LinkedHashMap<>();
        for (var entry : element.getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("Invalid minigameWagers entry for " + entry.getKey());
            }
            try {
                parsed.put(entry.getKey(), new BigInteger(value.getAsString()));
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("Invalid minigameWagers entry for " + entry.getKey(), error);
            }
        }
        return Map.copyOf(parsed);
    }

    static void write(Path path, CasinoConfig config) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), "cobbleroyale-", ".json");
        try {
            Files.writeString(temp, GSON.toJson(config) + "\n");
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static boolean isKnownGameId(String id) {
        for (GameKind kind : GameKind.values()) {
            if (kind.id().equals(id)) {
                return true;
            }
        }
        return MinigameId.isKnown(id);
    }

    private static void validateTicks(String field, int ticks) {
        if (ticks < 20 || ticks > 12_000) {
            throw new IllegalArgumentException(field + " must be between 20 and 12000");
        }
    }
}
