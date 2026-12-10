package com.xshonsi.cobbleroyale.merchant;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** A world-wide pre-delivery receipt for each stamped capsule or contract. */
final class PokemonClaimReceipts {
    private PokemonClaimReceipts() {}

    static Path pathFor(ServerPlayer player, UUID operation) {
        return player.server.getWorldPath(LevelResource.ROOT)
                .resolve("data/cobbleroyale_merchants/pokemon_claims").resolve(operation.toString());
    }

    static boolean reserve(Path receipt, UUID claimant) throws IOException {
        Path directory = receipt.getParent();
        Files.createDirectories(directory);
        try (var file = FileChannel.open(receipt, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            var data = ByteBuffer.wrap((claimant + "\n").getBytes(StandardCharsets.UTF_8));
            while (data.hasRemaining()) {
                file.write(data);
            }
            file.force(true);
        } catch (FileAlreadyExistsException existing) {
            return false;
        }
        // Persist the new entry and its directory chain before touching either Cobblemon store.
        Path world = directory.getParent().getParent().getParent();
        for (Path path = directory; !path.equals(world); path = path.getParent()) {
            forceDirectory(path);
        }
        forceDirectory(world);
        return true;
    }

    static void releaseUndelivered(Path receipt) throws IOException {
        Files.delete(receipt);
        forceDirectory(receipt.getParent());
    }

    private static void forceDirectory(Path path) throws IOException {
        try (var directory = FileChannel.open(path, StandardOpenOption.READ)) {
            directory.force(true);
        }
    }
}
