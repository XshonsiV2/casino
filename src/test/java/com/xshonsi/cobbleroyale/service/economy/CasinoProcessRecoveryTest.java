package com.xshonsi.cobbleroyale.service.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy.RecoveryAction;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Kind;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Operation;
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
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Timeout(60)
final class CasinoProcessRecoveryTest {
    private enum StopAt { BEFORE_RESERVE, PREPARED, TEMPORARY_DEBIT, DEBIT_CHECKPOINT, REFUND_CHECKPOINT, RESULT_COMMITTED }

    private static final Duration CHILD_TIMEOUT = Duration.ofSeconds(15);
    private static final UUID ROUND = UUID.fromString("c3fcb90e-06e9-4172-840b-b15f7ccf13c6");
    private static final UUID PLAYER = UUID.fromString("b12209ef-7d2a-4694-962e-b0dc57bb77ce");
    private static final UUID REQUEST = UUID.fromString("c963fe81-36df-48f4-bd08-e9682a468722");
    private static final BigInteger STARTING_BALANCE = new BigInteger("9223372036854775908");
    private static final BigInteger STAKE = BigInteger.valueOf(50);
    private static final BigInteger PAYOUT = BigInteger.valueOf(100);

    @TempDir
    private Path directory;

    @ParameterizedTest
    @EnumSource(value = StopAt.class, names = {"PREPARED", "TEMPORARY_DEBIT"})
    void aKilledProcessBeforePublishingThePlayerFileLeavesTheSavedBalanceIntact(StopAt phase) throws Exception {
        killChildAt(phase);
        CasinoJournal journal = reopen();
        try {
            var account = journal.nextOperations(List.of(PLAYER)).join().accounts().get(PLAYER);
            Operation debit = account.pending().getFirst();
            Witness saved = Witness.read(readPlayer());
            assertEquals(Witness.NONE, saved);
            assertEquals(RecoveryAction.CANCEL,
                CasinoEconomy.recoveryAction(journal.identity(), PLAYER, saved, account.confirmedOperation(), debit, false));
            assertFalse(PlayerCheckpoint.isDurable(directory, PLAYER, witness(journal, debit)));
            journal.cancelReservation(debit.id()).join();
            assertEquals(STARTING_BALANCE, balance(readPlayer()));
            assertTrue(journal.snapshot(List.of(PLAYER)).join().accounts().get(PLAYER).pending().isEmpty());
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void interruptionBeforeReservationLeavesNoFinancialWork() throws Exception {
        killChildAt(StopAt.BEFORE_RESERVE);
        CasinoJournal journal = reopen();
        try {
            assertEquals(0, journal.diagnostics().join().totalRounds());
            assertEquals(Witness.NONE, Witness.read(readPlayer()));
            assertEquals(STARTING_BALANCE, balance(readPlayer()));
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void aDebitAndItsRefundBothSurviveBeingKilledBeforeTheirJournalConfirmations() throws Exception {
        killChildAt(StopAt.DEBIT_CHECKPOINT);
        assertEquals(STARTING_BALANCE.subtract(STAKE), balance(readPlayer()));
        killChildAt(StopAt.REFUND_CHECKPOINT);
        CasinoJournal journal = reopen();
        try {
            var snapshot = journal.nextOperations(List.of(PLAYER)).join();
            var account = snapshot.accounts().get(PLAYER);
            Operation refund = account.pending().getFirst();
            assertTrue(snapshot.roundClosed(ROUND));
            assertEquals(Kind.CREDIT, refund.kind());
            assertEquals(STAKE, refund.amount());
            assertEquals(STARTING_BALANCE, balance(readPlayer()));
            assertEquals(RecoveryAction.CONFIRM, CasinoEconomy.recoveryAction(journal.identity(), PLAYER,
                Witness.read(readPlayer()), account.confirmedOperation(), refund, false));
            assertTrue(PlayerCheckpoint.isDurable(directory, PLAYER, witness(journal, refund)));
            journal.confirm(refund.id()).join();
            journal.confirm(refund.id()).join();
            assertTrue(journal.snapshot(List.of(PLAYER)).join().accounts().get(PLAYER).pending().isEmpty());
        } finally {
            journal.closeAsync().join();
        }

        CasinoJournal finalReplay = reopen();
        try {
            var account = finalReplay.nextOperations(List.of(PLAYER)).join().accounts().get(PLAYER);
            assertTrue(account.pending().isEmpty());
            assertEquals(STARTING_BALANCE, balance(readPlayer()));
            assertEquals(RecoveryAction.IDLE, CasinoEconomy.recoveryAction(finalReplay.identity(), PLAYER,
                Witness.read(readPlayer()), account.confirmedOperation(), null, false));
            assertThrows(IllegalStateException.class, () -> CasinoEconomy.recoveryAction(finalReplay.identity(), PLAYER,
                Witness.NONE, account.confirmedOperation(), null, false));
        } finally {
            finalReplay.closeAsync().join();
        }
    }

    @Test
    void aKilledProcessRetainsTheCommittedResultAndItsPendingCredit() throws Exception {
        killChildAt(StopAt.RESULT_COMMITTED);
        CasinoJournal journal = reopen();
        try {
            var snapshot = journal.nextOperations(List.of(PLAYER)).join();
            assertTrue(snapshot.roundClosed(ROUND));
            assertThrows(CompletionException.class, () -> journal.refund(ROUND).join());
            var account = snapshot.accounts().get(PLAYER);
            Operation credit = account.pending().getFirst();
            assertEquals(Kind.CREDIT, credit.kind());
            assertEquals(PAYOUT, credit.amount());
            assertEquals(RecoveryAction.APPLY, CasinoEconomy.recoveryAction(journal.identity(), PLAYER,
                Witness.read(readPlayer()), account.confirmedOperation(), credit, false));
            assertEquals(STARTING_BALANCE.subtract(STAKE), balance(readPlayer()));
            Witness persisted = witness(journal, credit);
            writePlayer(directory, persisted, balance(readPlayer()).add(credit.amount()));
            assertTrue(PlayerCheckpoint.isDurable(directory, PLAYER, persisted));
            journal.confirm(credit.id()).join();
            assertEquals(STARTING_BALANCE.subtract(STAKE).add(PAYOUT), balance(readPlayer()));
            assertTrue(journal.snapshot(List.of(PLAYER)).join().accounts().get(PLAYER).pending().isEmpty());
        } finally {
            journal.closeAsync().join();
        }
    }

    private CasinoJournal reopen() {
        return CasinoJournal.open(directory.resolve("casino.journal")).join();
    }

    private CompoundTag readPlayer() throws IOException {
        return readPlayer(directory);
    }

    private void killChildAt(StopAt phase) throws Exception {
        Path ready = directory.resolve("ready");
        Path log = directory.resolve(phase.name() + ".log");
        Files.deleteIfExists(ready);
        String executableName = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        Path executable = Path.of(System.getProperty("java.home"), "bin", executableName);
        Process child = new ProcessBuilder(executable.toString(), "-classpath", childClassPath(),
            Worker.class.getName(), directory.toString(), phase.name())
            .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            long deadline = System.nanoTime() + CHILD_TIMEOUT.toNanos();
            while (!Files.isRegularFile(ready) && child.isAlive() && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            assertTrue(Files.isRegularFile(ready), () -> "Child did not reach " + phase + "\n" + readLog(log));
            assertEquals(phase.name(), Files.readString(ready));
            assertTrue(child.isAlive());
            child.destroyForcibly();
            assertTrue(child.waitFor(CHILD_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));
            assertNotEquals(0, child.exitValue());
        } finally {
            if (child.isAlive()) {
                child.destroyForcibly().waitFor(CHILD_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            }
        }
    }

    private static String childClassPath() throws Exception {
        // Gradle's test worker loads the project classpath through its test class loader.
        var entries = new LinkedHashSet<String>();
        for (ClassLoader loader = Worker.class.getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader instanceof URLClassLoader urls) {
                for (var url : urls.getURLs()) {
                    if (url.getProtocol().equals("file")) {
                        entries.add(Path.of(url.toURI()).toString());
                    }
                }
            }
        }
        entries.addAll(List.of(System.getProperty("java.class.path").split(File.pathSeparator)));
        return String.join(File.pathSeparator, entries);
    }

    private static String readLog(Path log) {
        try {
            return Files.readString(log);
        } catch (IOException error) {
            return error.toString();
        }
    }

    private static Witness witness(CasinoJournal journal, Operation operation) {
        return new Witness(journal.identity(), operation.id(), false);
    }

    private static BigInteger balance(CompoundTag tag) {
        return new BigInteger(tag.getString("CobbleDollars"));
    }

    private static CompoundTag readPlayer(Path directory) throws IOException {
        return NbtIo.readCompressed(directory.resolve(PLAYER + ".dat"), NbtAccounter.create(64 * 1024));
    }

    private static void writePlayer(Path directory, Witness witness, BigInteger balance) throws IOException {
        Path temporary = writeTemporaryPlayer(directory, witness, balance);
        Files.move(temporary, directory.resolve(PLAYER + ".dat"), StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING);
    }

    private static Path writeTemporaryPlayer(Path directory, Witness witness, BigInteger balance) throws IOException {
        CompoundTag tag = new CompoundTag();
        witness.write(tag);
        tag.putString("CobbleDollars", balance.toString());
        Path temporary = Files.createTempFile(directory, "player-", ".dat");
        NbtIo.writeCompressed(tag, temporary);
        return temporary;
    }

    public static final class Worker {
        public static void main(String[] args) throws Exception {
            Path directory = Path.of(args[0]);
            StopAt phase = StopAt.valueOf(args[1]);
            CasinoJournal journal = CasinoJournal.open(directory.resolve("casino.journal")).join();
            if (phase == StopAt.REFUND_CHECKPOINT) {
                var account = journal.nextOperations(List.of(PLAYER)).join().accounts().get(PLAYER);
                Operation debit = account.pending().getFirst();
                Witness saved = Witness.read(readPlayer(directory));
                if (CasinoEconomy.recoveryAction(journal.identity(), PLAYER, saved, account.confirmedOperation(), debit, false)
                    != RecoveryAction.CONFIRM || !PlayerCheckpoint.isDurable(directory, PLAYER, saved)) {
                    throw new IllegalStateException("Durable debit was not recovered");
                }
                journal.confirm(debit.id()).join();
                Operation refund = journal.nextOperations(List.of(PLAYER)).join().accounts().get(PLAYER).pending().getFirst();
                if (refund.kind() != Kind.CREDIT || !refund.amount().equals(STAKE)) {
                    throw new IllegalStateException("Expected a single authorized refund");
                }
                saveCheckpoint(directory, journal, refund, balance(readPlayer(directory)).add(refund.amount()));
            } else {
                writePlayer(directory, Witness.NONE, STARTING_BALANCE);
                if (!PlayerCheckpoint.isDurable(directory, PLAYER, Witness.NONE)) {
                    throw new IllegalStateException("Expected the initial wallet to be durable");
                }
                if (phase != StopAt.BEFORE_RESERVE) {
                    Operation debit = journal.prepareReservation(ROUND, REQUEST, PLAYER, STAKE).join();
                    BigInteger debited = STARTING_BALANCE.subtract(STAKE);
                    if (phase == StopAt.TEMPORARY_DEBIT) {
                        writeTemporaryPlayer(directory, witness(journal, debit), debited);
                    } else if (phase != StopAt.PREPARED) {
                        saveCheckpoint(directory, journal, debit, debited);
                    }
                    if (phase == StopAt.RESULT_COMMITTED) {
                        journal.confirm(debit.id()).join();
                        journal.commitResult(ROUND, "durable-result", Map.of(PLAYER, PAYOUT)).join();
                    }
                }
            }
            Path temporary = Files.writeString(directory.resolve("ready.tmp"), phase.name());
            Files.move(temporary, directory.resolve("ready"), StandardCopyOption.ATOMIC_MOVE);
            new CountDownLatch(1).await();
        }

        private static void saveCheckpoint(Path directory, CasinoJournal journal, Operation operation, BigInteger balance)
            throws IOException {
            Witness expected = witness(journal, operation);
            writePlayer(directory, expected, balance);
            if (!PlayerCheckpoint.isDurable(directory, PLAYER, expected)) {
                throw new IllegalStateException("Expected the wallet and witness in one durable file");
            }
        }
    }
}
