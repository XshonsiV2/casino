package com.xshonsi.cobbleroyale.service.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PlayerCheckpointTest {
    @TempDir
    private Path directory;

    @Test
    void confirmationRequiresTheExactWitnessAndProviderBalanceInTheCurrentFile() throws IOException {
        UUID player = UUID.randomUUID();
        UUID journal = UUID.randomUUID();
        Witness first = new Witness(journal, 12, false);
        Witness latest = new Witness(journal, 17, false);
        PlayerCheckpoint.requireSupportedDirectory(directory);
        assertFalse(PlayerCheckpoint.isDurable(directory, player, first));
        replacePlayerData(player, first, "9223372036854775808");
        assertTrue(PlayerCheckpoint.isDurable(directory, player, first));
        assertFalse(PlayerCheckpoint.isDurable(directory, player, latest));

        replacePlayerData(player, latest, "9223372036854775810");
        assertFalse(PlayerCheckpoint.isDurable(directory, player, first));
        assertTrue(PlayerCheckpoint.isDurable(directory, player, latest));
        assertFalse(PlayerCheckpoint.isDurable(directory, player, new Witness(UUID.randomUUID(), 17, false)));

        replacePlayerData(player, latest, null);
        assertThrows(IOException.class, () -> PlayerCheckpoint.isDurable(directory, player, latest));
        replacePlayerData(player, latest, "invalid");
        assertThrows(IOException.class, () -> PlayerCheckpoint.isDurable(directory, player, latest));
        replacePlayerData(player, latest, "-1");
        assertThrows(IOException.class, () -> PlayerCheckpoint.isDurable(directory, player, latest));
        replacePlayerData(player, latest, BigInteger.ONE.shiftLeft(PlayerCheckpoint.MAX_BALANCE_BITS).toString());
        assertThrows(IOException.class, () -> PlayerCheckpoint.isDurable(directory, player, latest));
    }

    @Test
    void integratedOwnerMustReachTheSameOperationInLevelData() throws IOException {
        UUID player = UUID.randomUUID();
        UUID journal = UUID.randomUUID();
        Witness previous = new Witness(journal, 12, false);
        Witness current = new Witness(journal, 13, false);
        replacePlayerData(player, current, "100");
        replaceLevelData(previous, "125");
        assertTrue(PlayerCheckpoint.isDurable(directory, player, current));
        assertFalse(PlayerCheckpoint.isOwnerDurable(directory, current));
        replaceLevelData(current, "100");
        assertTrue(PlayerCheckpoint.isOwnerDurable(directory, current));
    }

    @Test
    void triStateOperationDurabilityDistinguishesMatchUnappliedRetryAndConflict() throws IOException {
        UUID player = UUID.randomUUID();
        UUID journal = UUID.randomUUID();
        UUID otherJournal = UUID.randomUUID();

        // Missing .dat when confirmedOp == 0 -> DEFINITELY_UNAPPLIED; when confirmedOp > 0 -> RETRY (never cancel!)
        assertEquals(PlayerCheckpoint.DurabilityCheck.DEFINITELY_UNAPPLIED,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 0L, 1L));
        assertEquals(PlayerCheckpoint.DurabilityCheck.RETRY,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 3L, 4L));

        // Stable disk witness == confirmedOp -> DEFINITELY_UNAPPLIED
        replacePlayerData(player, new Witness(journal, 3L, false), "500");
        assertEquals(PlayerCheckpoint.DurabilityCheck.DEFINITELY_UNAPPLIED,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 3L, 4L));

        // Stable disk witness == pendingOp -> DURABLE_MATCH
        replacePlayerData(player, new Witness(journal, 4L, false), "400");
        assertEquals(PlayerCheckpoint.DurabilityCheck.DURABLE_MATCH,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 3L, 4L));

        // Ambiguous witness, foreign journal, rolled-back witness, or unknown future op -> AMBIGUOUS_OR_CONFLICT
        replacePlayerData(player, new Witness(journal, 4L, true), "400");
        assertEquals(PlayerCheckpoint.DurabilityCheck.AMBIGUOUS_OR_CONFLICT,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 3L, 4L));

        replacePlayerData(player, new Witness(otherJournal, 4L, false), "400");
        assertEquals(PlayerCheckpoint.DurabilityCheck.AMBIGUOUS_OR_CONFLICT,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 3L, 4L));

        replacePlayerData(player, new Witness(journal, 2L, false), "500");
        assertEquals(PlayerCheckpoint.DurabilityCheck.AMBIGUOUS_OR_CONFLICT,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 3L, 4L));

        replacePlayerData(player, new Witness(journal, 9L, false), "400");
        assertEquals(PlayerCheckpoint.DurabilityCheck.AMBIGUOUS_OR_CONFLICT,
                PlayerCheckpoint.checkOperationDurability(directory, player, journal, 3L, 4L));
    }

    private void replaceLevelData(Witness witness, String balance) throws IOException {
        CompoundTag player = new CompoundTag();
        witness.write(player);
        player.putString("CobbleDollars", balance);
        CompoundTag data = new CompoundTag();
        data.put("Player", player);
        CompoundTag root = new CompoundTag();
        root.put("Data", data);
        NbtIo.writeCompressed(root, directory.resolve("level.dat"));
    }

    private void replacePlayerData(UUID player, Witness witness, String balance) throws IOException {
        CompoundTag tag = new CompoundTag();
        witness.write(tag);
        if (balance != null) {
            tag.putString("CobbleDollars", balance);
        }
        Path temporary = Files.createTempFile(directory, "player-", ".dat");
        NbtIo.writeCompressed(tag, temporary);
        Files.move(temporary, directory.resolve(player + ".dat"), StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING);
    }
}
