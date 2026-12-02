package com.xshonsi.cobbleroyale.service.economy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import java.io.IOException;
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
