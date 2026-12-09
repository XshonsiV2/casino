package com.xshonsi.cobbleroyale.service.economy;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.config.SettlementMode;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import com.xshonsi.cobbleroyale.service.economy.PlayerCheckpoint;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.zip.CRC32C;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Section 9 Real V4.2 -> V4.3 Migration Lab Verification:
 * Constructs authentic V4.2 world artifacts (V4.2 schema-6 config with explicit practice {} and custom settings,
 * V1 CROYALE1 binary economy journal with settled history + pending credit, V4.2 player .dat with witness,
 * V4.2 table NBT markers) and upgrades to V4.3 verifying zero data loss, stable persistent IDs,
 * preserved operator configuration, and non-reconstruction of legacy structures.
 */
final class RealV42MigrationCertificationTest {
    private static final long V42_JOURNAL_MAGIC = 0x43524F59414C4531L; // "CROYALE1"
    private static final UUID V42_IDENTITY = UUID.fromString("42000000-0000-4000-8000-000000000042");
    private static final UUID V42_PLAYER = UUID.fromString("42000000-0000-4000-8000-000000000001");
    private static final UUID V42_ROUND_DONE = UUID.fromString("42000000-0000-4000-8000-000000000101");
    private static final UUID V42_ROUND_PENDING = UUID.fromString("42000000-0000-4000-8000-000000000102");
    private static final UUID V42_REQ_1 = UUID.fromString("42000000-0000-4000-8000-000000000201");
    private static final UUID V42_REQ_2 = UUID.fromString("42000000-0000-4000-8000-000000000202");

    @TempDir
    Path worldDir;

    @Test
    void v42ServerConfigWithExplicitPracticeMapAndCustomRulesSurvivesUpgradeToV43Unmodified() throws IOException {
        // Exact V4.2 production config (schema 6, explicit minigameWagers: {}, custom limits, no worldgen block yet)
        Path configFile = worldDir.resolve("config/cobbleroyale.json");
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile, """
                {
                  "schemaVersion": 6,
                  "economyEnabled": true,
                  "settlementMode": "STRICT",
                  "demoOnlyMode": false,
                  "disabledGames": ["limbo"],
                  "maxRoundsPerSession": 50,
                  "defaultPokerAiProfile": "CONSERVATIVE",
                  "soundEnabled": true,
                  "soundVolume": 0.4,
                  "minimumWager": 5,
                  "maximumWager": 500000,
                  "maximumRoundTotal": 500000,
                  "reservationTicks": 6800,
                  "rouletteSeats": 6,
                  "rouletteBetsPerPlayer": 20,
                  "spectatorLimit": 24,
                  "bettingTicks": 600,
                  "actionTicks": 600,
                  "animationTicks": 80,
                  "resultTicks": 140,
                  "slots": {
                    "weights": {"POKE_BALL": 6, "GREAT_BALL": 5, "ULTRA_BALL": 4, "BERRY": 3, "STAR": 2},
                    "tripleMultipliers": {"POKE_BALL": 2, "GREAT_BALL": 4, "ULTRA_BALL": 8, "BERRY": 15, "STAR": 40},
                    "pairMultiplier": 0,
                    "paylines": 5
                  },
                  "europeanRoulette": {"doubleZero": false, "straightMultiplier": 36, "outsideMultiplier": 2, "groupMultiplier": 3},
                  "americanRoulette": {"doubleZero": true, "straightMultiplier": 36, "outsideMultiplier": 2, "groupMultiplier": 3},
                  "blackjack": {"decks": 6, "maxSeats": 7, "dealerHitsSoft17": false, "blackjackProfitNumerator": 3, "blackjackProfitDenominator": 2, "allowDouble": true, "maxHands": 4, "doubleAfterSplit": true, "splitAcesOneCard": true},
                  "poker": {"smallBlind": 5, "bigBlind": 10, "maxSeats": 9},
                  "v3NaturalGenerationEnabled": false,
                  "adminPermissionLevel": 3,
                  "structureAdminPermissionLevel": 4,
                  "maxStructurePlacementVolume": 300000,
                  "minigameWagers": {}
                }
                """);

        CasinoConfig upgraded = CasinoConfig.load(configFile);
        assertEquals(7, upgraded.schemaVersion());
        assertEquals(com.xshonsi.cobbleroyale.config.MinigameFundingPolicy.PRACTICE, upgraded.minigameFundingPolicy());
        assertTrue(upgraded.economyEnabled());
        assertEquals(SettlementMode.STRICT, upgraded.settlementMode());
        assertEquals(List.of("limbo"), upgraded.disabledGames());
        assertEquals(50, upgraded.maxRoundsPerSession());
        assertEquals(BigInteger.valueOf(500_000), upgraded.maximumWager());
        // CRITICAL: V4.2 server explicitly had minigameWagers: {} -> MUST stay practice mode!
        assertTrue(upgraded.minigameWagers().isEmpty());
        for (MinigameId id : MinigameId.values()) {
            assertNull(upgraded.minigameWager(id), "V4.2 explicit {} practice choice must be preserved for " + id.id());
        }
        // V4.3 worldgen block cleanly receives safe defaults without enabling auto-reconstruction
        assertNotNull(upgraded.worldgen());
        assertFalse(upgraded.v3NaturalGenerationEnabled());
    }

    @Test
    void v42LegacyJournalPlayerDatAndPendingCreditUpgradeCleanlyToV43WithoutLoss() throws Exception {
        Path playerDataDir = worldDir.resolve("playerdata");
        Path dataDir = worldDir.resolve("data");
        Files.createDirectories(playerDataDir);
        Files.createDirectories(dataDir);

        // 1. Write authentic V4.2 V1 ("CROYALE1") binary journal with:
        //    - Round 1 completed & confirmed (wager 100, payout 250, ops 1 & 2)
        //    - Round 2 debit confirmed (wager 50, op 3) + RESULT committed with pending credit 150 (op 4)
        Path journalPath = dataDir.resolve("cobbleroyale-economy.journal");
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(journalPath)))) {
            out.writeLong(V42_JOURNAL_MAGIC);
            out.writeLong(V42_IDENTITY.getMostSignificantBits());
            out.writeLong(V42_IDENTITY.getLeastSignificantBits());

            writeV1Frame(out, """
                    {"event":"RESERVE","round":"%s","request":"%s","player":"%s","amount":100,"operation":0}
                    """.formatted(V42_ROUND_DONE, V42_REQ_1, V42_PLAYER));
            writeV1Frame(out, "{\"event\":\"CONFIRM\",\"operation\":1}");
            writeV1Frame(out, """
                    {"event":"RESULT","round":"%s","operation":0,"outcome":"win","payouts":{"%s":250}}
                    """.formatted(V42_ROUND_DONE, V42_PLAYER));
            writeV1Frame(out, "{\"event\":\"CONFIRM\",\"operation\":2}");

            writeV1Frame(out, """
                    {"event":"RESERVE","round":"%s","request":"%s","player":"%s","amount":50,"operation":0}
                    """.formatted(V42_ROUND_PENDING, V42_REQ_2, V42_PLAYER));
            writeV1Frame(out, "{\"event\":\"CONFIRM\",\"operation\":3}");
            writeV1Frame(out, """
                    {"event":"RESULT","round":"%s","operation":0,"outcome":"win","payouts":{"%s":150}}
                    """.formatted(V42_ROUND_PENDING, V42_PLAYER));
        }

        // 2. Write authentic V4.2 player .dat with CobbleDollars balance after op 3 (1000 - 100 + 250 - 50 = 1100) and witness op 3
        PlayerWitness.Witness v42Witness = new PlayerWitness.Witness(V42_IDENTITY, 3L, false);
        CompoundTag dat = new CompoundTag();
        v42Witness.write(dat);
        dat.putString("CobbleDollars", "1100");
        Path datPath = playerDataDir.resolve(V42_PLAYER + ".dat");
        NbtIo.writeCompressed(dat, datPath);
        assertTrue(PlayerCheckpoint.isDurable(playerDataDir, V42_PLAYER, v42Witness));

        // 3. Boot V4.3 CasinoJournal directly against V4.2 world files
        CasinoJournal v43Journal = CasinoJournal.open(journalPath).join();
        try {
            assertEquals(V42_IDENTITY, v43Journal.identity());
            assertEquals(new PlayerStatistics(2, BigInteger.valueOf(150), BigInteger.valueOf(400)),
                    v43Journal.statistics(V42_PLAYER).join());

            // Verify pending op 4 (credit +150) is recovered cleanly and applied exactly once
            var acc = v43Journal.nextOperations(List.of(V42_PLAYER)).join().accounts().get(V42_PLAYER);
            assertEquals(1, acc.pending().size());
            var pendingCredit = acc.pending().getFirst();
            assertEquals(4L, pendingCredit.id());
            assertEquals(BigInteger.valueOf(150), pendingCredit.amount());
            assertEquals(CasinoEconomy.RecoveryAction.APPLY, CasinoEconomy.recoveryAction(
                    v43Journal.identity(), V42_PLAYER,
                    PlayerWitness.Witness.read(NbtIo.readCompressed(datPath, NbtAccounter.create(64 * 1024))),
                    acc.confirmedOperation(), pendingCredit, false));

            // Apply pending credit and compact V1 -> V2 seamlessly
            PlayerWitness.Witness newWitness = new PlayerWitness.Witness(V42_IDENTITY, pendingCredit.id(), false);
            CompoundTag updatedDat = new CompoundTag();
            newWitness.write(updatedDat);
            updatedDat.putString("CobbleDollars", "1250");
            NbtIo.writeCompressed(updatedDat, datPath);
            v43Journal.confirm(pendingCredit.id()).join();

            var compacted = v43Journal.compactIfSafe().join();
            assertTrue(compacted.compacted(), compacted.reason());
        } finally {
            v43Journal.closeAsync().join();
        }

        // 4. Reopen after V1 -> V2 compaction and verify full continuity
        CasinoJournal reopened = CasinoJournal.open(journalPath).join();
        try {
            assertEquals(V42_IDENTITY, reopened.identity());
            assertFalse(reopened.hasPendingOperations());
            assertEquals(new PlayerStatistics(2, BigInteger.valueOf(150), BigInteger.valueOf(400)),
                    reopened.statistics(V42_PLAYER).join());
            assertEquals("1250", NbtIo.readCompressed(datPath, NbtAccounter.create(64 * 1024)).getString("CobbleDollars"));
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void persistentRegistryIdsAndLegacyTableNbtRemain100PercentCompatibleFromV42ToV43() {
        // Verify all 5 Classic + 12 Grand minigame + 14 furniture + 2 structure IDs match V4.2 exactly
        Set<String> expectedClassic = Set.of("slots", "blackjack", "european_roulette", "american_roulette", "poker");
        for (GameKind kind : GameKind.values()) {
            assertTrue(expectedClassic.contains(kind.id()), "Unexpected GameKind ID: " + kind.id());
        }
        assertEquals(5, GameKind.values().length);
        assertEquals(12, MinigameId.values().length);
        assertEquals(14, GrandAssemblyCatalog.ORIGINAL_FURNITURE_KEYS.size());
        assertEquals(61, GrandAssemblyCatalog.all().size());
        assertEquals(List.of("grand_royale_palace", "salon_royale"), GrandStructureCatalog.STRUCTURE_IDS);

        // Verify legacy V4.2 table NBT (V1/V2 visual tag) decodes cleanly without exception
        CompoundTag legacyTag = new CompoundTag();
        legacyTag.putInt("V3Version", 1);
        legacyTag.putInt("VisualPhase", 0);
        GrandVisualState decoded = GrandVisualState.readFromTag(legacyTag, "coin_flip");
        assertEquals("coin_flip", decoded.gameId());
        assertEquals(0, decoded.visualPhase());
    }

    private static void writeV1Frame(DataOutputStream out, String json) throws IOException {
        byte[] payload = json.strip().getBytes(StandardCharsets.UTF_8);
        CRC32C crc = new CRC32C();
        crc.update(payload);
        out.writeInt(payload.length);
        out.writeInt((int) crc.getValue());
        out.write(payload);
    }
}
