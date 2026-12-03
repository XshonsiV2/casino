package com.xshonsi.cobbleroyale.mc.net.v3;

import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Versioned v3 control descriptor using explicit string identifiers (no enum ordinals on wire).
 */
public record MinigameControl(String actionId, TableText label, String inputType, String optionHint) {
    public static final String INPUT_NONE = "none";
    public static final String INPUT_OPTION = "option";
    public static final String INPUT_INTEGER = "integer";

    static final int MAX_ID_LENGTH = 40;
    static final int MAX_OPTION_LENGTH = 64;
    static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]+");
    static final Pattern OPTION_PATTERN = Pattern.compile("[a-zA-Z0-9_.:,-]*");

    public MinigameControl {
        validateId(actionId, "actionId");
        Objects.requireNonNull(label, "label");
        validateId(inputType, "inputType");
        if (!INPUT_NONE.equals(inputType) && !INPUT_OPTION.equals(inputType) && !INPUT_INTEGER.equals(inputType)) {
            throw new IllegalArgumentException("Unsupported V3 control inputType: " + inputType);
        }
        optionHint = optionHint == null ? "" : optionHint;
        if (optionHint.length() > MAX_OPTION_LENGTH || !OPTION_PATTERN.matcher(optionHint).matches()) {
            throw new IllegalArgumentException("Invalid V3 control optionHint");
        }
    }

    public static MinigameControl button(String actionId, TableText label) {
        return new MinigameControl(actionId, label, INPUT_NONE, "");
    }

    public static MinigameControl optionButton(String actionId, TableText label, String optionHint) {
        return new MinigameControl(actionId, label, INPUT_OPTION, optionHint);
    }

    public static MinigameControl integerInput(String actionId, TableText label, String rangeHint) {
        return new MinigameControl(actionId, label, INPUT_INTEGER, rangeHint);
    }

    static void validateId(String value, String name) {
        if (value == null || value.isEmpty() || value.length() > MAX_ID_LENGTH || !ID_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid V3 identifier for " + name);
        }
    }

    static MinigameControl read(FriendlyByteBuf buffer) {
        String actionId = buffer.readUtf(MAX_ID_LENGTH);
        TableText label = readTableText(buffer);
        String inputType = buffer.readUtf(MAX_ID_LENGTH);
        String optionHint = buffer.readUtf(MAX_OPTION_LENGTH);
        return new MinigameControl(actionId, label, inputType, optionHint);
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(actionId, MAX_ID_LENGTH);
        writeTableText(buffer, label);
        buffer.writeUtf(inputType, MAX_ID_LENGTH);
        buffer.writeUtf(optionHint, MAX_OPTION_LENGTH);
    }

    static TableText readTableText(FriendlyByteBuf buffer) {
        String key = buffer.readUtf(96);
        boolean translateArgs = buffer.readBoolean();
        int count = readBoundedCount(buffer, 12);
        java.util.List<String> args = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            args.add(buffer.readUtf(192));
        }
        return new TableText(key, args, translateArgs);
    }

    static void writeTableText(FriendlyByteBuf buffer, TableText text) {
        buffer.writeUtf(text.key(), 96);
        buffer.writeBoolean(text.translateArguments());
        buffer.writeVarInt(text.args().size());
        for (String arg : text.args()) {
            buffer.writeUtf(arg, 192);
        }
    }

    static int readBoundedCount(FriendlyByteBuf buffer, int max) {
        int count = buffer.readVarInt();
        if (count < 0 || count > max) {
            throw new IllegalArgumentException("Invalid V3 collection size: " + count);
        }
        return count;
    }
}
