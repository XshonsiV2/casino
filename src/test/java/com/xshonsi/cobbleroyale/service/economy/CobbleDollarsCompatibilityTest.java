package com.xshonsi.cobbleroyale.service.economy;

import org.junit.jupiter.api.Test;

import java.lang.invoke.MethodHandles;
import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AUDIT-03 verification for CobbleDollars version constraint and runtime ABI capability checks.
 */
final class CobbleDollarsCompatibilityTest {

    public interface CompatiblePlayerContract {
        BigInteger cobbleDollars$getCobbleDollars();
        void cobbleDollars$setCobbleDollars(BigInteger amount);
    }

    public interface WrongSignatureContract {
        long cobbleDollars$getCobbleDollars();
        void cobbleDollars$setCobbleDollars(long amount);
    }

    public interface MissingSetterContract {
        BigInteger cobbleDollars$getCobbleDollars();
    }

    public static final class ValidPlayer implements CompatiblePlayerContract, PlayerWitness {
        private BigInteger balance = BigInteger.valueOf(500);
        private Witness witness = Witness.NONE;

        @Override
        public BigInteger cobbleDollars$getCobbleDollars() {
            return balance;
        }

        @Override
        public void cobbleDollars$setCobbleDollars(BigInteger amount) {
            balance = amount;
        }

        @Override
        public Witness cobbleroyale$getWitness() {
            return witness;
        }

        @Override
        public void cobbleroyale$setWitness(Witness witness) {
            this.witness = witness;
        }
    }

    public static final class PlayerWithoutWitness implements CompatiblePlayerContract {
        private BigInteger balance = BigInteger.ZERO;

        @Override
        public BigInteger cobbleDollars$getCobbleDollars() {
            return balance;
        }

        @Override
        public void cobbleDollars$setCobbleDollars(BigInteger amount) {
            balance = amount;
        }
    }

    public static final class PlayerWithoutProviderMixin implements PlayerWitness {
        private Witness witness = Witness.NONE;

        @Override
        public Witness cobbleroyale$getWitness() {
            return witness;
        }

        @Override
        public void cobbleroyale$setWitness(Witness witness) {
            this.witness = witness;
        }
    }

    public static final class PlayerWithWrongSignature implements WrongSignatureContract, PlayerWitness {
        private Witness witness = Witness.NONE;

        @Override
        public long cobbleDollars$getCobbleDollars() {
            return 0L;
        }

        @Override
        public void cobbleDollars$setCobbleDollars(long amount) {}

        @Override
        public Witness cobbleroyale$getWitness() {
            return witness;
        }

        @Override
        public void cobbleroyale$setWitness(Witness witness) {
            this.witness = witness;
        }
    }

    public static final class PlayerMissingSetter implements MissingSetterContract, PlayerWitness {
        private Witness witness = Witness.NONE;

        @Override
        public BigInteger cobbleDollars$getCobbleDollars() {
            return BigInteger.ZERO;
        }

        @Override
        public Witness cobbleroyale$getWitness() {
            return witness;
        }

        @Override
        public void cobbleroyale$setWitness(Witness witness) {
            this.witness = witness;
        }
    }

    @Test
    void acceptsSupportedBeta51Beta6Beta61AndTwoXVersions() {
        for (String supported : List.of(
                "2.0.0+Beta-5.1+1.21.1",
                "2.0.0+Beta-5.2+1.21.1",
                "2.0.0+Beta-6+1.21.1",
                "2.0.0+Beta-6.1+1.21.1",
                "2.0.0+Beta-10+1.21.1",
                "2.0.0",
                "2.0.1+1.21.1",
                "2.1.0+1.21.1",
                "2.9.9")) {
            assertDoesNotThrow(() -> CobbleDollarsAdapter.validateVersion(supported),
                    "Expected version to be accepted: " + supported);
        }
    }

    @Test
    void rejectsUnsupportedMajorPreReleaseLegacyBetaAndBlankVersions() {
        for (String unsupported : List.of(
                "",
                "   ",
                "not-a-version",
                "1.5.2",
                "1.9.9+1.21.1",
                "3.0.0",
                "3.0.0+1.21.1",
                "2.0.0+Beta-5.0+1.21.1",
                "2.0.0+Beta-5.0.1+1.21.1",
                "2.0.0+Alpha-1+1.21.1",
                "2.0.0+Beta-5+1.21.1",
                "2.0.0+Beta-4.9+1.21.1",
                "2.0.0-alpha.1",
                "2.0.0-beta.5")) {
            assertThrows(CobbleDollarsAdapter.IncompatibleProviderException.class,
                    () -> CobbleDollarsAdapter.validateVersion(unsupported),
                    "Expected version to be rejected: " + unsupported);
        }
        assertThrows(CobbleDollarsAdapter.IncompatibleProviderException.class,
                () -> CobbleDollarsAdapter.validateVersion(null));
    }

    @Test
    void verifiesCompatibleCapabilitiesAndInvokesBalanceHandles() throws Throwable {
        CobbleDollarsAdapter.Capabilities caps = CobbleDollarsAdapter.verifyCapabilities(
                ValidPlayer.class, CompatiblePlayerContract.class, PlayerWitness.class, MethodHandles.lookup());
        ValidPlayer player = new ValidPlayer();
        BigInteger initial = (BigInteger) caps.read().invoke(player);
        assertEquals(BigInteger.valueOf(500), initial);
        caps.write().invoke(player, BigInteger.valueOf(775));
        assertEquals(BigInteger.valueOf(775), player.cobbleDollars$getCobbleDollars());
    }

    @Test
    void rejectsMissingMixinsWrongMethodSignaturesAndNonInterfaceContract() {
        var lookup = MethodHandles.lookup();
        var missingWitness = assertThrows(CobbleDollarsAdapter.IncompatibleProviderException.class,
                () -> CobbleDollarsAdapter.verifyCapabilities(
                        PlayerWithoutWitness.class, CompatiblePlayerContract.class, PlayerWitness.class, lookup));
        assertTrue(missingWitness.getMessage().contains("witness"));

        assertThrows(CobbleDollarsAdapter.IncompatibleProviderException.class,
                () -> CobbleDollarsAdapter.verifyCapabilities(
                        PlayerWithoutProviderMixin.class, CompatiblePlayerContract.class, PlayerWitness.class, lookup));

        assertThrows(CobbleDollarsAdapter.IncompatibleProviderException.class,
                () -> CobbleDollarsAdapter.verifyCapabilities(
                        PlayerWithWrongSignature.class, WrongSignatureContract.class, PlayerWitness.class, lookup));

        assertThrows(CobbleDollarsAdapter.IncompatibleProviderException.class,
                () -> CobbleDollarsAdapter.verifyCapabilities(
                        PlayerMissingSetter.class, MissingSetterContract.class, PlayerWitness.class, lookup));

        assertThrows(CobbleDollarsAdapter.IncompatibleProviderException.class,
                () -> CobbleDollarsAdapter.verifyCapabilities(
                        ValidPlayer.class, ValidPlayer.class, PlayerWitness.class, lookup));
    }
}
