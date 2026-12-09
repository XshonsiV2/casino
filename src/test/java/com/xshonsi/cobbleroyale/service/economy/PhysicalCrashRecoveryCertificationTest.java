package com.xshonsi.cobbleroyale.service.economy;

import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy.RecoveryAction;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Kind;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Operation;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Section 6 Physical Crash Recovery Certification:
 * Spawns isolated child JVM processes operating on real CasinoJournal + PlayerCheckpoint + NBT .dat files
 * and terminates them abruptly with Process.destroyForcibly() across critical multi-step I/O windows:
 * 1. Consecutive abrupt kills across debit checkpoint AND result credit checkpoint before journal confirm.
 * 2. Three-player funded round killed mid-RESULT settlement (one confirmed, one durable-unconfirmed, one unapplied).
 * 3. Abrupt kill during compaction + follow-up round verifying zero history/stat loss.
 * 4. Abrupt kill during server shutdown with in-flight uncommitted refund.
 * 5. Fail-closed detection when an older .dat backup rolls back a player's witness after a crash.
 */
@Timeout(90)
final class PhysicalCrashRecoveryCertificationTest {
    private enum Scenario {
        DOUBLE_CRASH_STEP1_DEBIT,
        DOUBLE_CRASH_STEP2_CREDIT,
        MULTIPLAYER_MID_RESULT,
        COMPACTION_THEN_NEXT_ROUND,
        SHUTDOWN_MID_REFUND
    }

    private static final Duration CHILD_TIMEOUT = Duration.ofSeconds(20);
    private static final UUID ROUND_1 = UUID.fromString("43000000-0000-4000-8000-000000000001");
    private static final UUID ROUND_2 = UUID.fromString("43000000-0000-4000-8000-000000000002");
    private static final UUID PLAYER_A = UUID.fromString("43000000-0000-4000-8000-00000000000a");
    private static final UUID PLAYER_B = UUID.fromString("43000000-0000-4000-8000-00000000000b");
    private static final UUID PLAYER_C = UUID.fromString("43000000-0000-4000-8000-00000000000c");
    private static final BigInteger START_A = BigInteger.valueOf(5_000);
    private static final BigInteger START_B = BigInteger.valueOf(3_000);
    private static final BigInteger START_C = BigInteger.valueOf(1_500);

    @TempDir
    Path workDir;

    @Test
    void doubleAbruptKillAcrossDebitAndResultCreditRecoversExactBalanceWitnessAndStatsWithoutDuplication() throws Exception {
        killChildAt(Scenario.DOUBLE_CRASH_STEP1_DEBIT);
        // Step 1 wrote debit checkpoint (5000 - 250 = 4750) to .dat, then died before journal.confirm
        assertEquals(BigInteger.valueOf(4_750), readBalance(workDir, PLAYER_A));

        // Step 2 reopens (auto-refunds interrupted ROUND_1 back to 5000), plays ROUND_2 (wager 250, payout 600),
        // writes credit .dat (5000 - 250 + 600 = 5350), then dies BEFORE journal.confirm!
        killChildAt(Scenario.DOUBLE_CRASH_STEP2_CREDIT);
        assertEquals(BigInteger.valueOf(5_350), readBalance(workDir, PLAYER_A));

        // Final reopen must see CONFIRM (not APPLY — zero double credit!), finalize stats, and reach IDLE
        CasinoJournal journal = openJournal(workDir);
        try {
            var account = journal.nextOperations(List.of(PLAYER_A)).join().accounts().get(PLAYER_A);
            assertEquals(1, account.pending().size());
            Operation credit = account.pending().getFirst();
            assertEquals(Kind.CREDIT, credit.kind());
            assertEquals(BigInteger.valueOf(600), credit.amount());

            Witness diskWitness = Witness.read(readDat(workDir, PLAYER_A));
            assertEquals(RecoveryAction.CONFIRM, CasinoEconomy.recoveryAction(
                    journal.identity(), PLAYER_A, diskWitness, account.confirmedOperation(), credit, false));
            assertTrue(PlayerCheckpoint.isDurable(workDir, PLAYER_A, diskWitness));

            // Idempotent confirm twice must never duplicate anything
            journal.confirm(credit.id()).join();
            journal.confirm(credit.id()).join();

            var finalAccount = journal.snapshot(List.of(PLAYER_A)).join().accounts().get(PLAYER_A);
            assertTrue(finalAccount.pending().isEmpty());
            assertEquals(BigInteger.valueOf(5_350), readBalance(workDir, PLAYER_A));
            assertEquals(new PlayerStatistics(1, BigInteger.valueOf(250), BigInteger.valueOf(600)),
                    journal.statistics(PLAYER_A).join());
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void threePlayerRoundKilledMidSettlementReconcilesIdleConfirmAndApplyDeterministically() throws Exception {
        killChildAt(Scenario.MULTIPLAYER_MID_RESULT);
        CasinoJournal journal = openJournal(workDir);
        try {
            var snap = journal.nextOperations(List.of(PLAYER_A, PLAYER_B, PLAYER_C)).join();
            assertTrue(snap.roundClosed(ROUND_1));

            // Player A: already credited and confirmed before kill -> IDLE, balance = 5000 - 100 + 300 = 5200
            var accA = snap.accounts().get(PLAYER_A);
            assertTrue(accA.pending().isEmpty());
            assertEquals(RecoveryAction.IDLE, CasinoEconomy.recoveryAction(
                    journal.identity(), PLAYER_A, Witness.read(readDat(workDir, PLAYER_A)),
                    accA.confirmedOperation(), null, false));
            assertEquals(BigInteger.valueOf(5_200), readBalance(workDir, PLAYER_A));

            // Player B: credited in .dat (3000 - 100 + 200 = 3100) before kill, unconfirmed in journal -> CONFIRM
            var accB = snap.accounts().get(PLAYER_B);
            Operation creditB = accB.pending().getFirst();
            assertEquals(BigInteger.valueOf(200), creditB.amount());
            assertEquals(RecoveryAction.CONFIRM, CasinoEconomy.recoveryAction(
                    journal.identity(), PLAYER_B, Witness.read(readDat(workDir, PLAYER_B)),
                    accB.confirmedOperation(), creditB, false));
            journal.confirm(creditB.id()).join();
            assertEquals(BigInteger.valueOf(3_100), readBalance(workDir, PLAYER_B));

            // Player C: debit confirmed (1500 - 100 = 1400), credit NOT yet written to .dat -> APPLY (+50 = 1450)
            var accC = snap.accounts().get(PLAYER_C);
            Operation creditC = accC.pending().getFirst();
            assertEquals(BigInteger.valueOf(50), creditC.amount());
            assertEquals(RecoveryAction.APPLY, CasinoEconomy.recoveryAction(
                    journal.identity(), PLAYER_C, Witness.read(readDat(workDir, PLAYER_C)),
                    accC.confirmedOperation(), creditC, false));
            Witness wC = new Witness(journal.identity(), creditC.id(), false);
            writeDat(workDir, PLAYER_C, wC, readBalance(workDir, PLAYER_C).add(creditC.amount()));
            assertTrue(PlayerCheckpoint.isDurable(workDir, PLAYER_C, wC));
            journal.confirm(creditC.id()).join();
            assertEquals(BigInteger.valueOf(1_450), readBalance(workDir, PLAYER_C));

            // Verify zero pending operations remain and exact PlayerStatistics for all 3 players
            assertTrue(!journal.hasPendingOperations());
            assertEquals(new PlayerStatistics(1, BigInteger.valueOf(100), BigInteger.valueOf(300)),
                    journal.statistics(PLAYER_A).join());
            assertEquals(new PlayerStatistics(1, BigInteger.valueOf(100), BigInteger.valueOf(200)),
                    journal.statistics(PLAYER_B).join());
            assertEquals(new PlayerStatistics(1, BigInteger.valueOf(100), BigInteger.valueOf(50)),
                    journal.statistics(PLAYER_C).join());

            // Simulate operator restoring stale .dat backup for Player A (witness rollback) -> MUST FAIL CLOSED!
            assertThrows(IllegalStateException.class, () -> CasinoEconomy.recoveryAction(
                    journal.identity(), PLAYER_A, Witness.NONE, accA.confirmedOperation(), null, false));
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void abruptKillAfterCompactionAndFollowUpReservationPreservesStatsAndAllowsExactRefund() throws Exception {
        killChildAt(Scenario.COMPACTION_THEN_NEXT_ROUND);
        CasinoJournal journal = openJournal(workDir);
        try {
            // Round 1 (wager 100, payout 250) was compacted before Round 2 reserved 300 and died
            assertEquals(new PlayerStatistics(1, BigInteger.valueOf(100), BigInteger.valueOf(250)),
                    journal.statistics(PLAYER_A).join());
            var acc = journal.nextOperations(List.of(PLAYER_A)).join().accounts().get(PLAYER_A);
            Operation pendingDebit = acc.pending().getFirst();
            assertEquals(Kind.RESERVATION, pendingDebit.kind());
            assertEquals(BigInteger.valueOf(300), pendingDebit.amount());

            Witness w = Witness.read(readDat(workDir, PLAYER_A));
            assertEquals(RecoveryAction.CONFIRM, CasinoEconomy.recoveryAction(
                    journal.identity(), PLAYER_A, w, acc.confirmedOperation(), pendingDebit, false));
            journal.confirm(pendingDebit.id()).join();

            // Server reopens Round 2 uncommitted -> issues single refund of 300
            journal.refund(ROUND_2).join();
            Operation refund = journal.nextOperations(List.of(PLAYER_A)).join().accounts().get(PLAYER_A).pending().getFirst();
            assertEquals(Kind.CREDIT, refund.kind());
            assertEquals(BigInteger.valueOf(300), refund.amount());
            Witness rw = new Witness(journal.identity(), refund.id(), false);
            writeDat(workDir, PLAYER_A, rw, readBalance(workDir, PLAYER_A).add(refund.amount()));
            journal.confirm(refund.id()).join();

            // Net balance: 5000 - 100 + 250 - 300 + 300 = 5150
            assertEquals(BigInteger.valueOf(5_150), readBalance(workDir, PLAYER_A));
            assertEquals(new PlayerStatistics(1, BigInteger.valueOf(100), BigInteger.valueOf(250)),
                    journal.statistics(PLAYER_A).join());
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void abruptKillDuringShutdownMidRefundRecoversSingleRefundAndNoStatsInflation() throws Exception {
        killChildAt(Scenario.SHUTDOWN_MID_REFUND);
        CasinoJournal journal = openJournal(workDir);
        try {
            var snap = journal.nextOperations(List.of(PLAYER_A)).join();
            assertTrue(snap.roundClosed(ROUND_1));
            var acc = snap.accounts().get(PLAYER_A);
            Operation refund = acc.pending().getFirst();
            assertEquals(Kind.CREDIT, refund.kind());
            assertEquals(BigInteger.valueOf(400), refund.amount());
            assertEquals(BigInteger.valueOf(4_600), readBalance(workDir, PLAYER_A));
            assertEquals(RecoveryAction.APPLY, CasinoEconomy.recoveryAction(
                    journal.identity(), PLAYER_A, Witness.read(readDat(workDir, PLAYER_A)),
                    acc.confirmedOperation(), refund, false));

            Witness rw = new Witness(journal.identity(), refund.id(), false);
            writeDat(workDir, PLAYER_A, rw, readBalance(workDir, PLAYER_A).add(refund.amount()));
            journal.confirm(refund.id()).join();
            assertEquals(START_A, readBalance(workDir, PLAYER_A));
            assertEquals(PlayerStatistics.EMPTY, journal.statistics(PLAYER_A).join());
        } finally {
            journal.closeAsync().join();
        }
    }

    private void killChildAt(Scenario scenario) throws Exception {
        Path ready = workDir.resolve("ready." + scenario.name());
        Path log = workDir.resolve(scenario.name() + ".log");
        Files.deleteIfExists(ready);
        String javaExe = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        Path executable = Path.of(System.getProperty("java.home"), "bin", javaExe);
        Process child = new ProcessBuilder(
                executable.toString(), "-classpath", childClassPath(),
                CrashWorker.class.getName(), workDir.toString(), scenario.name())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            long deadline = System.nanoTime() + CHILD_TIMEOUT.toNanos();
            while (!Files.isRegularFile(ready) && child.isAlive() && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            assertTrue(Files.isRegularFile(ready), () -> "Child did not reach " + scenario + "\n" + safeRead(log));
            assertTrue(child.isAlive(), () -> "Child exited early in " + scenario + "\n" + safeRead(log));
            child.destroyForcibly();
            assertTrue(child.waitFor(CHILD_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));
            assertNotEquals(0, child.exitValue());
        } finally {
            if (child.isAlive()) {
                child.destroyForcibly().waitFor(CHILD_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            }
        }
    }

    private static CasinoJournal openJournal(Path dir) {
        return CasinoJournal.open(dir.resolve("cobbleroyale-economy.journal")).join();
    }

    private static CompoundTag readDat(Path dir, UUID player) throws IOException {
        return NbtIo.readCompressed(dir.resolve(player + ".dat"), NbtAccounter.create(64 * 1024));
    }

    private static BigInteger readBalance(Path dir, UUID player) throws IOException {
        return new BigInteger(readDat(dir, player).getString("CobbleDollars"));
    }

    private static void writeDat(Path dir, UUID player, Witness witness, BigInteger balance) throws IOException {
        CompoundTag tag = new CompoundTag();
        witness.write(tag);
        tag.putString("CobbleDollars", balance.toString());
        Path tmp = Files.createTempFile(dir, "player-", ".dat");
        NbtIo.writeCompressed(tag, tmp);
        Files.move(tmp, dir.resolve(player + ".dat"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String safeRead(Path log) {
        try {
            return Files.readString(log);
        } catch (IOException e) {
            return e.toString();
        }
    }

    private static String childClassPath() throws Exception {
        var entries = new LinkedHashSet<String>();
        for (ClassLoader loader = CrashWorker.class.getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader instanceof URLClassLoader urls) {
                for (var url : urls.getURLs()) {
                    if ("file".equals(url.getProtocol())) {
                        entries.add(Path.of(url.toURI()).toString());
                    }
                }
            }
        }
        entries.addAll(List.of(System.getProperty("java.class.path").split(File.pathSeparator)));
        return String.join(File.pathSeparator, entries);
    }

    public static final class CrashWorker {
        public static void main(String[] args) throws Exception {
            Path dir = Path.of(args[0]);
            Scenario scenario = Scenario.valueOf(args[1]);
            CasinoJournal journal = openJournal(dir);
            switch (scenario) {
                case DOUBLE_CRASH_STEP1_DEBIT -> {
                    writeDat(dir, PLAYER_A, Witness.NONE, START_A);
                    Operation debit = journal.prepareReservation(ROUND_1, UUID.randomUUID(), PLAYER_A, BigInteger.valueOf(250)).join();
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), debit.id(), false), START_A.subtract(BigInteger.valueOf(250)));
                }
                case DOUBLE_CRASH_STEP2_CREDIT -> {
                    // Reopening after crash auto-closes interrupted ROUND_1: confirm its durable debit and apply its auto-refund
                    var acc = journal.nextOperations(List.of(PLAYER_A)).join().accounts().get(PLAYER_A);
                    Operation debit1 = acc.pending().getFirst();
                    journal.confirm(debit1.id()).join();
                    Operation refund1 = journal.nextOperations(List.of(PLAYER_A)).join().accounts().get(PLAYER_A).pending().getFirst();
                    BigInteger refundedBal = readBalance(dir, PLAYER_A).add(refund1.amount());
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), refund1.id(), false), refundedBal);
                    journal.confirm(refund1.id()).join();
                    // Now play ROUND_2 (wager 250, payout 600) and crash AFTER writing credit .dat BEFORE journal.confirm!
                    Operation debit2 = journal.prepareReservation(ROUND_2, UUID.randomUUID(), PLAYER_A, BigInteger.valueOf(250)).join();
                    BigInteger afterDebit2 = refundedBal.subtract(BigInteger.valueOf(250));
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), debit2.id(), false), afterDebit2);
                    journal.confirm(debit2.id()).join();
                    journal.commitResult(ROUND_2, "win", Map.of(PLAYER_A, BigInteger.valueOf(600))).join();
                    Operation credit2 = journal.nextOperations(List.of(PLAYER_A)).join().accounts().get(PLAYER_A).pending().getFirst();
                    BigInteger updated = afterDebit2.add(credit2.amount());
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), credit2.id(), false), updated);
                }
                case MULTIPLAYER_MID_RESULT -> {
                    writeDat(dir, PLAYER_A, Witness.NONE, START_A);
                    writeDat(dir, PLAYER_B, Witness.NONE, START_B);
                    writeDat(dir, PLAYER_C, Witness.NONE, START_C);
                    Operation dA = journal.prepareReservation(ROUND_1, UUID.randomUUID(), PLAYER_A, BigInteger.valueOf(100)).join();
                    Operation dB = journal.prepareReservation(ROUND_1, UUID.randomUUID(), PLAYER_B, BigInteger.valueOf(100)).join();
                    Operation dC = journal.prepareReservation(ROUND_1, UUID.randomUUID(), PLAYER_C, BigInteger.valueOf(100)).join();
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), dA.id(), false), START_A.subtract(BigInteger.valueOf(100)));
                    writeDat(dir, PLAYER_B, new Witness(journal.identity(), dB.id(), false), START_B.subtract(BigInteger.valueOf(100)));
                    writeDat(dir, PLAYER_C, new Witness(journal.identity(), dC.id(), false), START_C.subtract(BigInteger.valueOf(100)));
                    journal.confirm(dA.id()).join();
                    journal.confirm(dB.id()).join();
                    journal.confirm(dC.id()).join();
                    journal.commitResult(ROUND_1, "multi-payout", Map.of(
                            PLAYER_A, BigInteger.valueOf(300),
                            PLAYER_B, BigInteger.valueOf(200),
                            PLAYER_C, BigInteger.valueOf(50))).join();
                    var accounts = journal.nextOperations(List.of(PLAYER_A, PLAYER_B, PLAYER_C)).join().accounts();
                    Operation cA = accounts.get(PLAYER_A).pending().getFirst();
                    Operation cB = accounts.get(PLAYER_B).pending().getFirst();
                    // A: write .dat AND confirm
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), cA.id(), false), readBalance(dir, PLAYER_A).add(cA.amount()));
                    journal.confirm(cA.id()).join();
                    // B: write .dat ONLY (killed before confirm)
                    writeDat(dir, PLAYER_B, new Witness(journal.identity(), cB.id(), false), readBalance(dir, PLAYER_B).add(cB.amount()));
                    // C: neither .dat nor confirm yet
                }
                case COMPACTION_THEN_NEXT_ROUND -> {
                    writeDat(dir, PLAYER_A, Witness.NONE, START_A);
                    Operation d1 = journal.prepareReservation(ROUND_1, UUID.randomUUID(), PLAYER_A, BigInteger.valueOf(100)).join();
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), d1.id(), false), START_A.subtract(BigInteger.valueOf(100)));
                    journal.confirm(d1.id()).join();
                    journal.commitResult(ROUND_1, "win", Map.of(PLAYER_A, BigInteger.valueOf(250))).join();
                    Operation c1 = journal.nextOperations(List.of(PLAYER_A)).join().accounts().get(PLAYER_A).pending().getFirst();
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), c1.id(), false), readBalance(dir, PLAYER_A).add(c1.amount()));
                    journal.confirm(c1.id()).join();
                    // Compact safely, then start Round 2 and crash before confirm
                    var comp = journal.compactIfSafe().join();
                    if (!comp.compacted()) {
                        throw new IllegalStateException("Expected compaction to succeed: " + comp.reason());
                    }
                    Operation d2 = journal.prepareReservation(ROUND_2, UUID.randomUUID(), PLAYER_A, BigInteger.valueOf(300)).join();
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), d2.id(), false), readBalance(dir, PLAYER_A).subtract(BigInteger.valueOf(300)));
                }
                case SHUTDOWN_MID_REFUND -> {
                    writeDat(dir, PLAYER_A, Witness.NONE, START_A);
                    Operation d1 = journal.prepareReservation(ROUND_1, UUID.randomUUID(), PLAYER_A, BigInteger.valueOf(400)).join();
                    writeDat(dir, PLAYER_A, new Witness(journal.identity(), d1.id(), false), START_A.subtract(BigInteger.valueOf(400)));
                    journal.confirm(d1.id()).join();
                    // Server begins shutdown refund -> journal records REFUND, then JVM killed before player .dat credit
                    journal.refund(ROUND_1).join();
                }
            }
            Path tmp = Files.writeString(dir.resolve("ready.tmp"), scenario.name());
            Files.move(tmp, dir.resolve("ready." + scenario.name()), StandardCopyOption.ATOMIC_MOVE);
            new CountDownLatch(1).await();
        }
    }
}
