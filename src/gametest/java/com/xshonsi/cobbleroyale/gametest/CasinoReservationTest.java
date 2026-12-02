package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class CasinoReservationTest {
    private static final int ASSERTION_DEADLINE = 200;
    private static final BigInteger STARTING_BALANCE = new BigInteger("21474836490");
    private static final BigInteger WAGER = BigInteger.valueOf(15);
    private static final BigInteger PAYOUT = BigInteger.valueOf(30);

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = ASSERTION_DEADLINE + 20)
    public void settlesWagerAndPayoutThroughVanillaCheckpoints(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        CompoundTag original = player.saveWithoutId(new CompoundTag());

        CompoundTag fixture = original.copy();
        fixture.putString("CobbleDollars", STARTING_BALANCE.toString());
        player.load(fixture);
        server.getPlayerList().saveAll();

        ReservationScenario scenario = new ReservationScenario(test, player, original);
        test.onEachTick(scenario::advance);
    }

    private static final class ReservationScenario {
        private final GameTestHelper test;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final CompoundTag original;
        private final UUID round = UUID.randomUUID();
        private final CompletableFuture<CasinoEconomy> opening;
        private final Path playerFile;
        private CompletableFuture<Boolean> reservation;
        private Witness savedDebit;
        private CompletableFuture<Void> committedResult;

        private ReservationScenario(GameTestHelper test, ServerPlayer player, CompoundTag original) {
            this.test = test;
            this.server = test.getLevel().getServer();
            this.player = player;
            this.original = original;
            this.opening = CasinoEconomy.open(server, true);
            this.playerFile = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
        }

        private void advance() {
            try {
                test.assertTrue(test.getTick() < ASSERTION_DEADLINE, "Casino did not settle its wager and payout");
                if (!opening.isDone()) {
                    return;
                }
                CasinoEconomy economy = opening.join();
                if (reservation == null) {
                    test.assertTrue(economy.isAvailable(), "Test economy opened");
                    reservation = economy.reserve(round, UUID.randomUUID(), player, WAGER);
                }

                economy.tick();
                Witness witness = PlayerWitness.class.cast(player).cobbleroyale$getWitness();
                if (savedDebit == null && witness.operation() > 0) {
                    checkpointDebit(economy, witness);
                    savedDebit = witness;
                }

                if (reservation.isDone() && committedResult == null) {
                    test.assertTrue(reservation.join(), "Reservation was confirmed");
                    test.assertTrue(savedDebit != null, "Reservation required the vanilla save");
                    committedResult = economy.commitResult(round, "fixture:win", Map.of(player.getUUID(), PAYOUT));
                }

                if (committedResult != null && committedResult.isDone()) {
                    committedResult.join();
                    if (witness.operation() > savedDebit.operation()) {
                        checkpointPayout(economy, witness);
                        finish();
                        test.succeed();
                    }
                }
            } catch (RuntimeException failure) {
                finish();
                throw failure;
            }
        }

        private void checkpointDebit(CasinoEconomy economy, Witness witness) {
            test.assertFalse(reservation.isDone(), "Debit remains provisional before the save");
            test.assertFalse(witness.ambiguous(), "Provider debit and live witness agree");
            BigInteger expectedBalance = STARTING_BALANCE.subtract(WAGER);
            test.assertValueEqual(economy.balance(player), expectedBalance, "Live provider debit");
            assertCheckpoint(STARTING_BALANCE, Witness.NONE);

            server.getPlayerList().saveAll();
            assertCheckpoint(expectedBalance, witness);
        }

        private void checkpointPayout(CasinoEconomy economy, Witness witness) {
            BigInteger afterDebit = STARTING_BALANCE.subtract(WAGER);
            BigInteger afterPayout = afterDebit.add(PAYOUT);
            test.assertFalse(witness.ambiguous(), "Provider payout and live witness agree");
            test.assertValueEqual(economy.balance(player), afterPayout, "Live provider payout");
            assertCheckpoint(afterDebit, savedDebit);

            server.getPlayerList().saveAll();
            assertCheckpoint(afterPayout, witness);

            ServerPlayer reloaded = new ServerPlayer(server, test.getLevel(), player.getGameProfile(), player.clientInformation());
            test.assertTrue(server.getPlayerList().load(reloaded).isPresent(), "Vanilla reloaded the winning player");
            test.assertValueEqual(economy.balance(reloaded), afterPayout, "Reloaded provider payout");
            test.assertValueEqual(PlayerWitness.class.cast(reloaded).cobbleroyale$getWitness(), witness, "Reloaded payout witness");
        }

        private void assertCheckpoint(BigInteger amount, Witness witness) {
            CompoundTag checkpoint = readFile();
            test.assertValueEqual(checkpoint.getString("CobbleDollars"), amount.toString(), "Vanilla-saved balance");
            test.assertValueEqual(Witness.read(checkpoint), witness, "Vanilla-saved operation witness");
        }

        private CompoundTag readFile() {
            try {
                return NbtIo.readCompressed(playerFile, NbtAccounter.unlimitedHeap());
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        private void finish() {
            opening.thenAccept(CasinoEconomy::close);
            player.load(original);
            server.getPlayerList().remove(player);
        }
    }
}
