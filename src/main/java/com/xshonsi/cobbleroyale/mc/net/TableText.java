package com.xshonsi.cobbleroyale.mc.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public record TableText(String key, List<String> args, boolean translateArguments) {
    private static final int MAX_KEY_LENGTH = 96;
    private static final int MAX_ARGUMENT_COUNT = 12;
    private static final int MAX_ARGUMENT_LENGTH = 192;
    private static final Pattern KEY_PATTERN = Pattern.compile("[a-z0-9_.]+");

    public TableText {
        validateKey(key);
        args = List.copyOf(args);
        if (args.size() > MAX_ARGUMENT_COUNT || args.stream().anyMatch(arg -> arg.length() > MAX_ARGUMENT_LENGTH)) {
            throw new IllegalArgumentException("Too many or oversized table translation arguments");
        }
        if (translateArguments) {
            args.forEach(TableText::validateKey);
        }
    }

    public TableText(String key, List<String> args) {
        this(key, args, false);
    }

    public TableText(String key, String... args) {
        this(key, List.of(args));
    }

    public static TableText withTranslatedArgs(String key, String... argumentKeys) {
        return new TableText(key, List.of(argumentKeys), true);
    }

    public Component component() {
        Object[] arguments = translateArguments
            ? args.stream().map(Component::translatable).toArray()
            : args.toArray();
        return Component.translatable(key, arguments);
    }

    private static void validateKey(String key) {
        if (key.length() > MAX_KEY_LENGTH || !KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid table translation key");
        }
    }

    static TableText read(FriendlyByteBuf buffer) {
        String key = buffer.readUtf(MAX_KEY_LENGTH);
        boolean translateArguments = buffer.readBoolean();
        int size = readCount(buffer, MAX_ARGUMENT_COUNT);
        List<String> arguments = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            arguments.add(buffer.readUtf(MAX_ARGUMENT_LENGTH));
        }
        return new TableText(key, arguments, translateArguments);
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(key, MAX_KEY_LENGTH);
        buffer.writeBoolean(translateArguments);
        buffer.writeVarInt(args.size());
        for (String argument : args) {
            buffer.writeUtf(argument, MAX_ARGUMENT_LENGTH);
        }
    }

    static int readCount(FriendlyByteBuf buffer, int max) {
        int size = buffer.readVarInt();
        if (size < 0 || size > max) {
            throw new IllegalArgumentException("Invalid table list size");
        }
        return size;
    }
}
