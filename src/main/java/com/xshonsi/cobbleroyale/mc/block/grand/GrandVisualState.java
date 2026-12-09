package com.xshonsi.cobbleroyale.mc.block.grand;

import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Explicit, typed, versioned visual synchronization contract (V3.1, contract version 2)
 * shared between authoritative server BlockEntities ({@code MinigameBlockEntity} and
 * {@code CasinoBlockEntity}) and Codex's 3D renderers ({@code GrandAssemblyRenderer}).
 *
 * <p>Security & privacy invariants enforced on construction and NBT load:
 * <ul>
 *   <li>Zero private keys (hole cards, RNG seeds, undealt decks, unrevealed mines, hidden crash points).</li>
 *   <li>Mines: {@code revealed_hazard_mask} MUST be {@code 0} and {@code triggered_hazard_index} MUST be {@code -1}
 *       whenever {@code state != "showing"}.</li>
 *   <li>Crash: {@code crash_altitude_basis} and {@code crash_tick} are strictly forbidden whenever
 *       {@code state != "showing"}.</li>
 *   <li>Stud: {@code publicCards.size() <= 1} during {@code "playing"} (upcard only).</li>
 *   <li>Red Dog: {@code publicCards.size() <= 2} during {@code "playing"} (bounds only).</li>
 *   <li>Hi-Lo: {@code publicCards.size() <= 1} (current card only).</li>
 *   <li>Poker / Omaha: {@code publicCards.size() <= 5} (community board only).</li>
 * </ul>
 */
public record GrandVisualState(
        int contractVersion,
        String gameId,
        String sessionId,
        String roundId,
        long revision,
        long sequence,
        String state,
        String event,
        int visualPhase,
        int visualTicks,
        int visualDuration,
        int visualResult,
        int visualAux,
        List<String> publicCards,
        Map<String, Integer> ints,
        Map<String, String> strings
) {
    public static final int CONTRACT_VERSION = 2;

    public static final String STATE_IDLE = "idle";
    public static final String STATE_STAGING = "staging";
    public static final String STATE_PLAYING = "playing";
    public static final String STATE_ANIMATING = "animating";
    public static final String STATE_SHOWING = "showing";
    public static final String STATE_CANCELLED = "cancelled";

    public static final Set<String> ALLOWED_STATES = Set.of(
            STATE_IDLE, STATE_STAGING, STATE_PLAYING, STATE_ANIMATING, STATE_SHOWING, STATE_CANCELLED
    );

    public static final String EVENT_IDLE = "idle";
    public static final String EVENT_STAGING_UPDATE = "staging_update";
    public static final String EVENT_ROUND_START = "round_start";
    public static final String EVENT_SPIN_START = "spin_start";
    public static final String EVENT_SPIN_RESULT = "spin_result";
    public static final String EVENT_FLIP_RESULT = "flip_result";
    public static final String EVENT_DICE_ROLL = "dice_roll";
    public static final String EVENT_CARD_DEAL = "card_deal";
    public static final String EVENT_WHEEL_SPIN = "wheel_spin";
    public static final String EVENT_BOWL_REVEAL = "bowl_reveal";
    public static final String EVENT_CELL_REVEAL = "cell_reveal";
    public static final String EVENT_FLIGHT_START = "flight_start";
    public static final String EVENT_FLIGHT_TICK = "flight_tick";
    public static final String EVENT_RIDER_STOP = "rider_stop";
    public static final String EVENT_FLIGHT_END = "flight_end";
    public static final String EVENT_LIMBO_RESULT = "limbo_result";
    public static final String EVENT_SHOWDOWN = "showdown";
    public static final String EVENT_ROUND_CANCEL = "round_cancel";

    public static final int MAX_PUBLIC_CARDS = 24;
    public static final int MAX_INT_ENTRIES = 24;
    public static final int MAX_STRING_ENTRIES = 16;
    public static final int MAX_KEY_LENGTH = 40;
    public static final int MAX_STRING_VALUE_LENGTH = 64;
    public static final int MAX_UUID_LENGTH = 40;
    public static final int MAX_VISUAL_TICKS = 20_000;
    public static final int MAX_VISUAL_DURATION = 12_000;
    public static final int MINES_ALL_CELLS_MASK = (1 << 25) - 1;
    public static final String SLOTS_WINNING_LINE_MASK = "winning_line_mask";

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]+");
    private static final Pattern UUID_OR_EMPTY = Pattern.compile("[a-fA-F0-9-]*");
    private static final List<String> FORBIDDEN_KEY_FRAGMENTS = List.of(
            "secret", "seed", "rng", "hole", "private", "own_", "deck", "future", "hidden_board", "mine_positions"
    );

    public GrandVisualState {
        if (contractVersion != CONTRACT_VERSION) {
            throw new IllegalArgumentException("Unsupported visual contract version: " + contractVersion);
        }
        validateId(gameId, "gameId");
        sessionId = validateOptionalUuid(sessionId, "sessionId");
        roundId = validateOptionalUuid(roundId, "roundId");
        if (revision < 0L) {
            throw new IllegalArgumentException("Visual revision must be >= 0");
        }
        if (sequence < 0L) {
            throw new IllegalArgumentException("Visual sequence must be >= 0");
        }
        if (state == null || !ALLOWED_STATES.contains(state)) {
            throw new IllegalArgumentException("Invalid visual state: " + state);
        }
        validateId(event, "event");
        visualPhase = Math.clamp(visualPhase, 0, 3);
        visualTicks = Math.clamp(visualTicks, 0, MAX_VISUAL_TICKS);
        visualDuration = Math.clamp(visualDuration, 0, MAX_VISUAL_DURATION);

        publicCards = validateCards(publicCards);
        ints = validateIntMap(ints);
        strings = validateStringMap(strings);

        enforcePrivacyInvariants(gameId, state, publicCards, ints, strings);
    }

    public static GrandVisualState idle(String gameId, String sessionId, long revision, long sequence) {
        return new GrandVisualState(
                CONTRACT_VERSION, gameId, sessionId == null ? "" : sessionId, "",
                Math.max(0L, revision), Math.max(0L, sequence),
                STATE_IDLE, EVENT_IDLE,
                0, 0, 0, -1, 0,
                List.of(), Map.of(), Map.of()
        );
    }

    public static GrandVisualState cancelled(String gameId, String sessionId, long revision, long sequence) {
        return new GrandVisualState(
                CONTRACT_VERSION, gameId, sessionId == null ? "" : sessionId, "",
                Math.max(0L, revision), Math.max(0L, sequence),
                STATE_CANCELLED, EVENT_ROUND_CANCEL,
                0, 0, 0, -1, 0,
                List.of(), Map.of(), Map.of("reason", "cancelled")
        );
    }

    public GrandVisualState withTicks(int ticks) {
        int clamped = Math.clamp(ticks, 0, MAX_VISUAL_TICKS);
        if (clamped == visualTicks) {
            return this;
        }
        return new GrandVisualState(
                contractVersion, gameId, sessionId, roundId, revision, sequence,
                state, event, visualPhase, clamped, visualDuration, visualResult, visualAux,
                publicCards, ints, strings
        );
    }

    public int intField(String key, int defaultValue) {
        return ints.getOrDefault(key, defaultValue);
    }

    public String stringField(String key, String defaultValue) {
        return strings.getOrDefault(key, defaultValue);
    }

    public boolean isShowing() {
        return STATE_SHOWING.equals(state);
    }

    public boolean isIdleOrCancelled() {
        return STATE_IDLE.equals(state) || STATE_CANCELLED.equals(state);
    }

    /** Writes V3.1 fields additively alongside legacy VisualPhase/VisualTicks/VisualDuration/VisualResult/VisualAux. */
    public void writeToTag(CompoundTag tag) {
        tag.putInt("VisualContractVersion", contractVersion);
        tag.putString("GameId", gameId);
        tag.putString("VisualSessionId", sessionId);
        tag.putString("VisualRoundId", roundId);
        tag.putLong("VisualRevision", revision);
        tag.putLong("VisualSequence", sequence);
        tag.putString("VisualState", state);
        tag.putString("VisualEvent", event);
        tag.putInt("VisualPhase", visualPhase);
        tag.putInt("VisualTicks", visualTicks);
        tag.putInt("VisualDuration", visualDuration);
        tag.putInt("VisualResult", visualResult);
        tag.putInt("VisualAux", visualAux);

        if (!publicCards.isEmpty()) {
            ListTag cardList = new ListTag();
            for (String code : publicCards) {
                cardList.add(StringTag.valueOf(code));
            }
            tag.put("VisualPublicCards", cardList);
        }
        if (!ints.isEmpty()) {
            CompoundTag intTag = new CompoundTag();
            ints.forEach(intTag::putInt);
            tag.put("VisualInts", intTag);
        }
        if (!strings.isEmpty()) {
            CompoundTag strTag = new CompoundTag();
            strings.forEach(strTag::putString);
            tag.put("VisualStrings", strTag);
        }
    }

    /**
     * Safely decodes a {@link GrandVisualState} from a BlockEntity update tag, supporting both
     * V3.1 ({@code VisualContractVersion == 2}) and legacy V2/V3 tags (graceful fallback).
     */
    public static GrandVisualState readFromTag(CompoundTag tag, String fallbackGameId) {
        String gameId = tag.contains("GameId", Tag.TAG_STRING) && isValidId(tag.getString("GameId"))
                ? tag.getString("GameId") : fallbackGameId;
        int phase = Math.clamp(tag.getInt("VisualPhase"), 0, 3);
        int ticks = Math.clamp(tag.getInt("VisualTicks"), 0, MAX_VISUAL_TICKS);
        int duration = Math.clamp(tag.getInt("VisualDuration"), 0, MAX_VISUAL_DURATION);
        int result = tag.contains("VisualResult") ? Math.max(-1, tag.getInt("VisualResult")) : -1;
        int aux = Math.clamp(tag.getInt("VisualAux"), -100_000, 100_000);

        if (!tag.contains("VisualContractVersion") || tag.getInt("VisualContractVersion") != CONTRACT_VERSION) {
            String inferredState = switch (phase) {
                case 0 -> STATE_IDLE;
                case 1 -> STATE_PLAYING;
                case 2 -> STATE_ANIMATING;
                default -> STATE_SHOWING;
            };
            return new GrandVisualState(
                    CONTRACT_VERSION, gameId, "", "", 0L, 0L,
                    inferredState, phase == 0 ? EVENT_IDLE : EVENT_ROUND_START,
                    phase, ticks, duration, result, aux,
                    List.of(), Map.of(), Map.of()
            );
        }

        String sessionId = sanitizeOptionalUuid(tag.getString("VisualSessionId"));
        String roundId = sanitizeOptionalUuid(tag.getString("VisualRoundId"));
        long revision = Math.max(0L, tag.getLong("VisualRevision"));
        long sequence = Math.max(0L, tag.getLong("VisualSequence"));
        String rawState = tag.getString("VisualState");
        String state = ALLOWED_STATES.contains(rawState) ? rawState : STATE_IDLE;
        String rawEvent = tag.getString("VisualEvent");
        String event = isValidId(rawEvent) ? rawEvent : EVENT_IDLE;

        List<String> cards = new ArrayList<>();
        if (tag.contains("VisualPublicCards", Tag.TAG_LIST)) {
            ListTag list = tag.getList("VisualPublicCards", Tag.TAG_STRING);
            int limit = Math.min(list.size(), MAX_PUBLIC_CARDS);
            for (int i = 0; i < limit; i++) {
                String code = list.getString(i);
                try {
                    CardCode.decode(code);
                    cards.add(code);
                } catch (IllegalArgumentException ignored) {
                    // Drop malformed untrusted card code
                }
            }
        }

        Map<String, Integer> ints = new LinkedHashMap<>();
        if (tag.contains("VisualInts", Tag.TAG_COMPOUND)) {
            CompoundTag intTag = tag.getCompound("VisualInts");
            for (String key : intTag.getAllKeys()) {
                if (ints.size() >= MAX_INT_ENTRIES) {
                    break;
                }
                if (isValidId(key) && !isForbiddenKey(key)) {
                    ints.put(key, intTag.getInt(key));
                }
            }
        }

        Map<String, String> strings = new LinkedHashMap<>();
        if (tag.contains("VisualStrings", Tag.TAG_COMPOUND)) {
            CompoundTag strTag = tag.getCompound("VisualStrings");
            for (String key : strTag.getAllKeys()) {
                if (strings.size() >= MAX_STRING_ENTRIES) {
                    break;
                }
                if (isValidId(key) && !isForbiddenKey(key)) {
                    String val = strTag.getString(key);
                    if (val.length() <= MAX_STRING_VALUE_LENGTH) {
                        strings.put(key, val);
                    }
                }
            }
        }

        try {
            return new GrandVisualState(
                    CONTRACT_VERSION, gameId, sessionId, roundId, revision, sequence,
                    state, event, phase, ticks, duration, result, aux,
                    cards, ints, strings
            );
        } catch (IllegalArgumentException sanitizedFallback) {
            return idle(gameId, sessionId, revision, sequence);
        }
    }

    private static void enforcePrivacyInvariants(
            String gameId,
            String state,
            List<String> publicCards,
            Map<String, Integer> ints,
            Map<String, String> strings
    ) {
        boolean showing = STATE_SHOWING.equals(state);
        if ("mines".equals(gameId)) {
            int safeMask = ints.getOrDefault("revealed_safe_mask", 0);
            int hazardMask = ints.getOrDefault("revealed_hazard_mask", 0);
            int triggered = ints.getOrDefault("triggered_hazard_index", -1);
            if ((safeMask & ~MINES_ALL_CELLS_MASK) != 0 || (hazardMask & ~MINES_ALL_CELLS_MASK) != 0) {
                throw new IllegalArgumentException("Mines cell bitmask out of 25-bit bounds");
            }
            if (!showing && (hazardMask != 0 || triggered >= 0)) {
                throw new IllegalArgumentException("Mines privacy violation: hazard data forbidden outside showing state");
            }
            if (triggered < -1 || triggered >= 25) {
                throw new IllegalArgumentException("Invalid Mines triggered_hazard_index: " + triggered);
            }
            if ((safeMask & hazardMask) != 0) {
                throw new IllegalArgumentException("Mines mask invariant violation: cell cannot be both safe and hazard");
            }
        } else if ("crash".equals(gameId)) {
            if (!showing && (ints.containsKey("crash_altitude_basis") || ints.containsKey("crash_tick"))) {
                throw new IllegalArgumentException("Crash privacy violation: crash point forbidden outside showing state");
            }
        } else if ("stud".equals(gameId)) {
            if (STATE_PLAYING.equals(state) && publicCards.size() > 1) {
                throw new IllegalArgumentException("Stud privacy violation: only 1 dealer upcard allowed while playing");
            }
        } else if ("red_dog".equals(gameId)) {
            if (STATE_PLAYING.equals(state) && publicCards.size() > 2) {
                throw new IllegalArgumentException("Red Dog privacy violation: 3rd card forbidden while playing");
            }
        } else if ("hilo".equals(gameId)) {
            if (publicCards.size() > 1) {
                throw new IllegalArgumentException("Hi-Lo privacy violation: at most 1 current card allowed");
            }
        } else if ("blackjack".equals(gameId)) {
            if (STATE_PLAYING.equals(state) && publicCards.size() > 1) {
                throw new IllegalArgumentException("Blackjack privacy violation: only 1 dealer upcard allowed while playing");
            }
        } else if ("omaha".equals(gameId) || "poker".equals(gameId)) {
            if (publicCards.size() > 5) {
                throw new IllegalArgumentException(gameId + " privacy violation: at most 5 community cards allowed");
            }
        }
    }

    private static List<String> validateCards(List<String> input) {
        Objects.requireNonNull(input, "publicCards");
        if (input.size() > MAX_PUBLIC_CARDS) {
            throw new IllegalArgumentException("Too many visual publicCards: " + input.size());
        }
        List<String> out = new ArrayList<>(input.size());
        for (String code : input) {
            CardCode.decode(code);
            out.add(code);
        }
        return List.copyOf(out);
    }

    private static Map<String, Integer> validateIntMap(Map<String, Integer> input) {
        Objects.requireNonNull(input, "ints");
        if (input.size() > MAX_INT_ENTRIES) {
            throw new IllegalArgumentException("Too many visual int fields: " + input.size());
        }
        Map<String, Integer> copy = new LinkedHashMap<>(input.size());
        for (Map.Entry<String, Integer> entry : input.entrySet()) {
            validateKey(entry.getKey(), "ints");
            copy.put(entry.getKey(), Objects.requireNonNull(entry.getValue(), "ints." + entry.getKey()));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static Map<String, String> validateStringMap(Map<String, String> input) {
        Objects.requireNonNull(input, "strings");
        if (input.size() > MAX_STRING_ENTRIES) {
            throw new IllegalArgumentException("Too many visual string fields: " + input.size());
        }
        Map<String, String> copy = new LinkedHashMap<>(input.size());
        for (Map.Entry<String, String> entry : input.entrySet()) {
            validateKey(entry.getKey(), "strings");
            String value = entry.getValue() == null ? "" : entry.getValue();
            if (value.length() > MAX_STRING_VALUE_LENGTH) {
                throw new IllegalArgumentException("Oversized visual string value for " + entry.getKey());
            }
            copy.put(entry.getKey(), value);
        }
        return Collections.unmodifiableMap(copy);
    }

    private static void validateKey(String key, String section) {
        validateId(key, section + ".key");
        if (isForbiddenKey(key)) {
            throw new IllegalArgumentException("Forbidden private/secret key in visual state: " + key);
        }
    }

    private static boolean isForbiddenKey(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        for (String fragment : FORBIDDEN_KEY_FRAGMENTS) {
            if (lower.contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isValidId(String value) {
        return value != null && !value.isEmpty() && value.length() <= MAX_KEY_LENGTH
                && ID_PATTERN.matcher(value).matches();
    }

    private static void validateId(String value, String name) {
        if (!isValidId(value)) {
            throw new IllegalArgumentException("Invalid visual " + name + ": " + value);
        }
    }

    private static String validateOptionalUuid(String value, String name) {
        String resolved = value == null ? "" : value;
        if (resolved.length() > MAX_UUID_LENGTH || !UUID_OR_EMPTY.matcher(resolved).matches()) {
            throw new IllegalArgumentException("Invalid visual " + name);
        }
        return resolved;
    }

    private static String sanitizeOptionalUuid(String value) {
        if (value == null || value.length() > MAX_UUID_LENGTH || !UUID_OR_EMPTY.matcher(value).matches()) {
            return "";
        }
        return value;
    }

    public static Builder builder(String gameId) {
        return new Builder(gameId);
    }

    public static final class Builder {
        private final String gameId;
        private String sessionId = "";
        private String roundId = "";
        private long revision;
        private long sequence;
        private String state = STATE_IDLE;
        private String event = EVENT_IDLE;
        private int visualPhase;
        private int visualTicks;
        private int visualDuration;
        private int visualResult = -1;
        private int visualAux;
        private final List<String> publicCards = new ArrayList<>();
        private final Map<String, Integer> ints = new LinkedHashMap<>();
        private final Map<String, String> strings = new LinkedHashMap<>();

        private Builder(String gameId) {
            this.gameId = gameId;
        }

        public Builder session(String sessionId, String roundId, long revision, long sequence) {
            this.sessionId = sessionId == null ? "" : sessionId;
            this.roundId = roundId == null ? "" : roundId;
            this.revision = Math.max(0L, revision);
            this.sequence = Math.max(0L, sequence);
            return this;
        }

        public Builder state(String state, String event) {
            this.state = state;
            this.event = event;
            return this;
        }

        public Builder legacy(int visualPhase, int visualResult, int visualAux, int visualDuration) {
            this.visualPhase = visualPhase;
            this.visualResult = visualResult;
            this.visualAux = visualAux;
            this.visualDuration = visualDuration;
            return this;
        }

        public Builder ticks(int visualTicks) {
            this.visualTicks = visualTicks;
            return this;
        }

        public Builder publicCards(List<String> cards) {
            this.publicCards.clear();
            if (cards != null) {
                this.publicCards.addAll(cards);
            }
            return this;
        }

        public Builder putInt(String key, int value) {
            this.ints.put(key, value);
            return this;
        }

        public Builder putString(String key, String value) {
            this.strings.put(key, value == null ? "" : value);
            return this;
        }

        public GrandVisualState build() {
            return new GrandVisualState(
                    CONTRACT_VERSION, gameId, sessionId, roundId, revision, sequence,
                    state, event, visualPhase, visualTicks, visualDuration, visualResult, visualAux,
                    publicCards, ints, strings
            );
        }
    }
}
