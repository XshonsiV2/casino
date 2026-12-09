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
    static final int MAX_BALANCE_BITS = 8192;

    enum DurabilityCheck {
        DURABLE_MATCH,
        DEFINITELY_UNAPPLIED,
        AMBIGUOUS_OR_CONFLICT,
        RETRY
    }

    private PlayerCheckpoint() {}

    static void requireSupportedDirectory(Path directory) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(directory, BasicFileAttributes.class);
        if (!attributes.isDirectory() || attributes.fileKey() == null) {
            throw new IOException("Player checkpoints require stable file identities");
        }
        forceDirectory(directory);
    }

    static boolean isDurable(Path directory, UUID player, Witness expected) throws IOException {
        return isDurable(directory.resolve(player + ".dat"), expected, false);
    }

    static boolean isOwnerDurable(Path worldDirectory, Witness expected) throws IOException {
        return isDurable(worldDirectory.resolve("level.dat"), expected, true);
    }

    static DurabilityCheck checkOperationDurability(Path directory, UUID player, UUID journalId,
                                                    long confirmedOperation, long pendingOperation) throws IOException {
        Path path = directory.resolve(player + ".dat");
        try {
            BasicFileAttributes before = Files.readAttributes(path, BasicFileAttributes.class);
            if (!before.isRegularFile()) {
                throw new IOException("Player checkpoint is not a regular file");
            }
            try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
                FilterInputStream input = new FilterInputStream(Channels.newInputStream(channel)) {
                    @Override
                    public void close() {}
                };
                CompoundTag tag = NbtIo.readCompressed(input, NbtAccounter.create(NBT_HEAP_LIMIT));
                Witness disk = Witness.read(tag);
                if (disk.ambiguous() || (disk.operation() != 0 && !journalId.equals(disk.journal()))
                        || disk.operation() < confirmedOperation || disk.operation() > pendingOperation) {
                    return sameFile(before, Files.readAttributes(path, BasicFileAttributes.class))
                            ? DurabilityCheck.AMBIGUOUS_OR_CONFLICT : DurabilityCheck.RETRY;
                }
                if (disk.operation() == pendingOperation) {
                    validateBalance(tag);
                    if (!sameFile(before, Files.readAttributes(path, BasicFileAttributes.class))) {
                        return DurabilityCheck.RETRY;
                    }
                    channel.force(true);
                    forceDirectory(path.getParent());
                    return sameFile(before, Files.readAttributes(path, BasicFileAttributes.class))
                            ? DurabilityCheck.DURABLE_MATCH : DurabilityCheck.RETRY;
                }
                return sameFile(before, Files.readAttributes(path, BasicFileAttributes.class))
                        ? DurabilityCheck.DEFINITELY_UNAPPLIED : DurabilityCheck.RETRY;
            }
        } catch (NoSuchFileException error) {
            return confirmedOperation == 0 ? DurabilityCheck.DEFINITELY_UNAPPLIED : DurabilityCheck.RETRY;
        }
    }

    private static void validateBalance(CompoundTag tag) throws IOException {
        if (!tag.contains("CobbleDollars", Tag.TAG_STRING)) {
            throw new IOException("Checkpoint witness has no CobbleDollars balance");
        }
        try {
            BigInteger amount = new BigInteger(tag.getString("CobbleDollars"));
            if (amount.signum() < 0 || amount.bitLength() > MAX_BALANCE_BITS) {
                throw new IOException("Checkpoint has a CobbleDollars balance outside supported bounds");
            }
        } catch (NumberFormatException error) {
            throw new IOException("Checkpoint witness has an invalid CobbleDollars balance", error);
        }
    }

    private static boolean isDurable(Path path, Witness expected, boolean owner) throws IOException {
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
                if (owner) {
                    tag = tag.getCompound("Data").getCompound("Player");
                }
                if (!expected.equals(Witness.read(tag))) {
                    return false;
                }
                if (!tag.contains("CobbleDollars", Tag.TAG_STRING)) {
                    throw new IOException("Checkpoint witness has no CobbleDollars balance");
                }
                try {
                    BigInteger amount = new BigInteger(tag.getString("CobbleDollars"));
                    if (amount.signum() < 0 || amount.bitLength() > MAX_BALANCE_BITS) {
                        throw new IOException("Checkpoint has a CobbleDollars balance outside supported bounds");
                    }
                } catch (NumberFormatException error) {
                    throw new IOException("Checkpoint witness has an invalid CobbleDollars balance", error);
                }
                if (!sameFile(before, Files.readAttributes(path, BasicFileAttributes.class))) {
                    return false;
                }
                channel.force(true);
                forceDirectory(path.getParent());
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
