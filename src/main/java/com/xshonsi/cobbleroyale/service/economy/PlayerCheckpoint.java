package com.xshonsi.cobbleroyale.service.economy;

import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import java.io.FilterInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Checks the Minecraft-created checkpoint; this class never changes its contents. */
final class PlayerCheckpoint {
    private static final long NBT_HEAP_LIMIT = 64L * 1024 * 1024;

    private PlayerCheckpoint() {}

    static void requireSupportedDirectory(Path directory) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(directory, BasicFileAttributes.class);
        if (!attributes.isDirectory() || attributes.fileKey() == null) {
            throw new IOException("Player checkpoints require stable file identities");
        }
        forceDirectory(directory);
    }

    static boolean isDurable(Path directory, UUID player, Witness expected) throws IOException {
        Path path = directory.resolve(player + ".dat");
        try {
            BasicFileAttributes before = Files.readAttributes(path, BasicFileAttributes.class);
            if (!before.isRegularFile()) {
                throw new IOException("Player checkpoint is not a regular file");
            }
            try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
                // NbtIo closes its given stream. Retain the channel to force the checkpoint just read.
                FilterInputStream input = new FilterInputStream(Channels.newInputStream(channel)) {
                    @Override
                    public void close() {}
                };
                CompoundTag tag = NbtIo.readCompressed(input, NbtAccounter.create(NBT_HEAP_LIMIT));
                if (!expected.equals(Witness.read(tag))) {
                    return false;
                }
                if (!tag.contains("CobbleDollars", Tag.TAG_STRING)) {
                    throw new IOException("Checkpoint witness has no CobbleDollars balance");
                }
                try {
                    new BigInteger(tag.getString("CobbleDollars"));
                } catch (NumberFormatException error) {
                    throw new IOException("Checkpoint witness has an invalid CobbleDollars balance", error);
                }
                if (!sameFile(before, Files.readAttributes(path, BasicFileAttributes.class))) {
                    return false;
                }
                channel.force(true);
                forceDirectory(directory);
                return sameFile(before, Files.readAttributes(path, BasicFileAttributes.class));
            }
        } catch (NoSuchFileException error) {
            // Minecraft updates the path with a same-directory replacement.
            return false;
        }
    }

    private static void forceDirectory(Path directory) throws IOException {
        try (FileChannel parent = FileChannel.open(directory, StandardOpenOption.READ)) {
            parent.force(true);
        }
    }

    private static boolean sameFile(BasicFileAttributes first, BasicFileAttributes second) {
        return first.fileKey() != null
            && Objects.equals(first.fileKey(), second.fileKey())
            && first.size() == second.size()
            && first.lastModifiedTime().equals(second.lastModifiedTime());
    }
}
