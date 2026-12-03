package com.xshonsi.cobbleroyale.mc.net.v3;

import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * S2C V3 recipient-specific minigame snapshot payload.
 * Explicitly separates public table state from recipient-private state, carries monotonic revision,
 * sessionId, roundId, string phase, canonical card codes, and bounded key-value fields.
 */
public record MinigameSnapshotPayload(
        BlockPos pos,
        long revision,
        String gameId,
        String sessionId,
        String roundId,
        String phase,
        boolean open,
        int sessionPoints,
        int seatCount,
        int seatCapacity,
        boolean seated,
        Map<String, String> publicFields,
        Map<String, String> privateFields,
        List<String> publicCards,
        List<String> privateCards,
        List<TableText> lines,
        List<MinigameControl> controls
) implements CustomPacketPayload {

    public static final int MAX_FIELDS = 48;
    public static final int MAX_FIELD_VALUE_LENGTH = 192;
    public static final int MAX_CARDS = 24;
    public static final int MAX_LINES = 48;
    public static final int MAX_CONTROLS = 32;
    public static final int MAX_UUID_LENGTH = 40;
    private static final Pattern UUID_OR_EMPTY = Pattern.compile("[a-fA-F0-9-]*");

    public static final Type<MinigameSnapshotPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "minigame_snapshot_v3")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, MinigameSnapshotPayload> CODEC = StreamCodec.of(
            MinigameSnapshotPayload::write,
            MinigameSnapshotPayload::read
    );

    public MinigameSnapshotPayload {
        pos = Objects.requireNonNull(pos, "pos").immutable();
        if (revision < 0) {
            throw new IllegalArgumentException("Invalid V3 revision");
        }
        MinigameControl.validateId(gameId, "gameId");
        sessionId = validateOptionalUuid(sessionId, "sessionId");
        roundId = validateOptionalUuid(roundId, "roundId");
        MinigameControl.validateId(phase, "phase");
        if (sessionPoints < 0 || sessionPoints > 100_000) {
            throw new IllegalArgumentException("Invalid V3 sessionPoints");
        }
        if (seatCount < 0 || seatCapacity < 1 || seatCount > seatCapacity || seatCapacity > 16) {
            throw new IllegalArgumentException("Invalid V3 seat counts");
        }
        publicFields = validateFieldMap(publicFields, "publicFields");
        privateFields = validateFieldMap(privateFields, "privateFields");
        publicCards = validateCards(publicCards, "publicCards");
        privateCards = validateCards(privateCards, "privateCards");
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        controls = List.copyOf(Objects.requireNonNull(controls, "controls"));
        if (lines.size() > MAX_LINES || controls.size() > MAX_CONTROLS) {
            throw new IllegalArgumentException("Oversized V3 snapshot lines or controls");
        }
    }

    private static String validateOptionalUuid(String value, String name) {
        String resolved = value == null ? "" : value;
        if (resolved.length() > MAX_UUID_LENGTH || !UUID_OR_EMPTY.matcher(resolved).matches()) {
            throw new IllegalArgumentException("Invalid V3 " + name);
        }
        return resolved;
    }

    private static Map<String, String> validateFieldMap(Map<String, String> input, String name) {
        Objects.requireNonNull(input, name);
        if (input.size() > MAX_FIELDS) {
            throw new IllegalArgumentException("Too many entries in " + name);
        }
        Map<String, String> copy = new LinkedHashMap<>(input.size());
        for (Map.Entry<String, String> entry : input.entrySet()) {
            MinigameControl.validateId(entry.getKey(), name + ".key");
            String val = entry.getValue() == null ? "" : entry.getValue();
            if (val.length() > MAX_FIELD_VALUE_LENGTH) {
                throw new IllegalArgumentException("Oversized value in " + name + "." + entry.getKey());
            }
            copy.put(entry.getKey(), val);
        }
        return Collections.unmodifiableMap(copy);
    }

    private static List<String> validateCards(List<String> input, String name) {
        Objects.requireNonNull(input, name);
        if (input.size() > MAX_CARDS) {
            throw new IllegalArgumentException("Too many cards in " + name);
        }
        List<String> validated = new ArrayList<>(input.size());
        for (String code : input) {
            CardCode.decode(code);
            validated.add(code);
        }
        return List.copyOf(validated);
    }

    private static void write(RegistryFriendlyByteBuf buffer, MinigameSnapshotPayload snapshot) {
        buffer.writeVarInt(MinigameNetworking.PROTOCOL_VERSION_V3);
        buffer.writeBlockPos(snapshot.pos);
        buffer.writeVarLong(snapshot.revision);
        buffer.writeUtf(snapshot.gameId, MinigameControl.MAX_ID_LENGTH);
        buffer.writeUtf(snapshot.sessionId, MAX_UUID_LENGTH);
        buffer.writeUtf(snapshot.roundId, MAX_UUID_LENGTH);
        buffer.writeUtf(snapshot.phase, MinigameControl.MAX_ID_LENGTH);
        buffer.writeBoolean(snapshot.open);
        buffer.writeVarInt(snapshot.sessionPoints);
        buffer.writeVarInt(snapshot.seatCount);
        buffer.writeVarInt(snapshot.seatCapacity);
        buffer.writeBoolean(snapshot.seated);
        writeFieldMap(buffer, snapshot.publicFields);
        writeFieldMap(buffer, snapshot.privateFields);
        writeCardList(buffer, snapshot.publicCards);
        writeCardList(buffer, snapshot.privateCards);
        buffer.writeVarInt(snapshot.lines.size());
        for (TableText line : snapshot.lines) {
            MinigameControl.writeTableText(buffer, line);
        }
        buffer.writeVarInt(snapshot.controls.size());
        for (MinigameControl control : snapshot.controls) {
            control.write(buffer);
        }
    }

    private static MinigameSnapshotPayload read(RegistryFriendlyByteBuf buffer) {
        MinigameNetworking.requireV3Protocol(buffer.readVarInt());
        BlockPos pos = buffer.readBlockPos();
        long revision = buffer.readVarLong();
        String gameId = buffer.readUtf(MinigameControl.MAX_ID_LENGTH);
        String sessionId = buffer.readUtf(MAX_UUID_LENGTH);
        String roundId = buffer.readUtf(MAX_UUID_LENGTH);
        String phase = buffer.readUtf(MinigameControl.MAX_ID_LENGTH);
        boolean open = buffer.readBoolean();
        int sessionPoints = buffer.readVarInt();
        int seatCount = buffer.readVarInt();
        int seatCapacity = buffer.readVarInt();
        boolean seated = buffer.readBoolean();
        Map<String, String> publicFields = readFieldMap(buffer);
        Map<String, String> privateFields = readFieldMap(buffer);
        List<String> publicCards = readCardList(buffer);
        List<String> privateCards = readCardList(buffer);
        int lineCount = MinigameControl.readBoundedCount(buffer, MAX_LINES);
        List<TableText> lines = new ArrayList<>(lineCount);
        for (int i = 0; i < lineCount; i++) {
            lines.add(MinigameControl.readTableText(buffer));
        }
        int controlCount = MinigameControl.readBoundedCount(buffer, MAX_CONTROLS);
        List<MinigameControl> controls = new ArrayList<>(controlCount);
        for (int i = 0; i < controlCount; i++) {
            controls.add(MinigameControl.read(buffer));
        }
        return new MinigameSnapshotPayload(
                pos, revision, gameId, sessionId, roundId, phase, open,
                sessionPoints, seatCount, seatCapacity, seated,
                publicFields, privateFields, publicCards, privateCards, lines, controls
        );
    }

    private static void writeFieldMap(RegistryFriendlyByteBuf buffer, Map<String, String> fields) {
        buffer.writeVarInt(fields.size());
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            buffer.writeUtf(entry.getKey(), MinigameControl.MAX_ID_LENGTH);
            buffer.writeUtf(entry.getValue(), MAX_FIELD_VALUE_LENGTH);
        }
    }

    private static Map<String, String> readFieldMap(RegistryFriendlyByteBuf buffer) {
        int count = MinigameControl.readBoundedCount(buffer, MAX_FIELDS);
        Map<String, String> map = new LinkedHashMap<>(count);
        for (int i = 0; i < count; i++) {
            String key = buffer.readUtf(MinigameControl.MAX_ID_LENGTH);
            String value = buffer.readUtf(MAX_FIELD_VALUE_LENGTH);
            map.put(key, value);
        }
        return map;
    }

    private static void writeCardList(RegistryFriendlyByteBuf buffer, List<String> cards) {
        buffer.writeVarInt(cards.size());
        for (String code : cards) {
            buffer.writeUtf(code, 4);
        }
    }

    private static List<String> readCardList(RegistryFriendlyByteBuf buffer) {
        int count = MinigameControl.readBoundedCount(buffer, MAX_CARDS);
        List<String> cards = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            cards.add(buffer.readUtf(4));
        }
        return cards;
    }

    @Override
    public Type<MinigameSnapshotPayload> type() {
        return TYPE;
    }
}
