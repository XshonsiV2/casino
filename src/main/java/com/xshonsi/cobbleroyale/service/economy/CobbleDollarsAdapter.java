package com.xshonsi.cobbleroyale.service.economy;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.math.BigInteger;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

/** The only provider-specific write path. The economy authorizes every call. */
public final class CobbleDollarsAdapter {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PLAYER_INTERFACE = "fr.harmex.cobbledollars.common.utils.CobbleDollarsPlayer";
    private static final Pattern SEMVER = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)(?:-([^+]+))?(?:\\+(.*))?$");
    private static final Pattern BETA_META = Pattern.compile("^Beta-(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:\\+.*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALPHA_META = Pattern.compile("^Alpha(?:[-.+].*)?$", Pattern.CASE_INSENSITIVE);

    /** Raised when the CobbleDollars mod is not installed. */
    public static final class MissingProviderException extends ReflectiveOperationException {
        public MissingProviderException(String message) {
            super(message);
        }
    }

    /** Raised when CobbleDollars is installed but fails version or runtime ABI capability verification. */
    public static final class IncompatibleProviderException extends ReflectiveOperationException {
        public IncompatibleProviderException(String message) {
            super(message);
        }

        public IncompatibleProviderException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    record Capabilities(MethodHandle read, MethodHandle write) {}

    private final MinecraftServer server;
    private final String providerVersion;
    private final MethodHandle read;
    private final MethodHandle write;

    private CobbleDollarsAdapter(MinecraftServer server, String providerVersion, MethodHandle read, MethodHandle write) {
        this.server = server;
        this.providerVersion = providerVersion;
        this.read = read;
        this.write = write;
    }

    public static CobbleDollarsAdapter link(MinecraftServer server) throws ReflectiveOperationException {
        var mod = FabricLoader.getInstance().getModContainer("cobbledollars")
            .orElseThrow(() -> new MissingProviderException("CobbleDollars mod is not installed"));
        String version = mod.getMetadata().getVersion().getFriendlyString();
        validateVersion(version);

        Class<?> playerInterface;
        try {
            playerInterface = Class.forName(PLAYER_INTERFACE, false, CobbleDollarsAdapter.class.getClassLoader());
        } catch (ClassNotFoundException error) {
            throw new IncompatibleProviderException(
                "CobbleDollars " + version + " does not expose required interface " + PLAYER_INTERFACE, error);
        }
        Capabilities capabilities = verifyCapabilities(
            ServerPlayer.class, playerInterface, PlayerWitness.class, MethodHandles.publicLookup());
        LOGGER.info("Verified CobbleDollars {} runtime contract ({})", version, PLAYER_INTERFACE);
        return new CobbleDollarsAdapter(server, version, capabilities.read(), capabilities.write());
    }

    /**
     * Validates that a CobbleDollars version string satisfies the supported 2.x contract
     * (minimum verified release: {@code 2.0.0+Beta-5.1}; strictly {@code >=2.0.0 <3.0.0}).
     */
    public static void validateVersion(String version) throws IncompatibleProviderException {
        if (version == null || version.isBlank()) {
            throw new IncompatibleProviderException("CobbleDollars version metadata is blank");
        }
        Matcher semver = SEMVER.matcher(version.trim());
        if (!semver.matches()) {
            throw new IncompatibleProviderException("Unrecognized CobbleDollars version format: " + version);
        }
        BigInteger major = new BigInteger(semver.group(1));
        BigInteger minor = new BigInteger(semver.group(2));
        BigInteger patch = new BigInteger(semver.group(3));
        String preRelease = semver.group(4);
        String buildMeta = semver.group(5);

        if (!major.equals(BigInteger.TWO)) {
            throw new IncompatibleProviderException(
                "Unsupported CobbleDollars major version " + version + " (supported: >=2.0.0 <3.0.0, minimum Beta-5.1)");
        }
        if (minor.signum() == 0 && patch.signum() == 0) {
            if (preRelease != null && !preRelease.isBlank()) {
                throw new IncompatibleProviderException(
                    "Unsupported CobbleDollars pre-release " + version + " (minimum verified: 2.0.0+Beta-5.1)");
            }
            if (buildMeta != null) {
                if (ALPHA_META.matcher(buildMeta).matches()) {
                    throw new IncompatibleProviderException(
                        "CobbleDollars " + version + " is an unsupported alpha build (minimum verified: 2.0.0+Beta-5.1)");
                }
                Matcher beta = BETA_META.matcher(buildMeta);
                if (beta.matches()) {
                    BigInteger betaMajor = new BigInteger(beta.group(1));
                    BigInteger betaMinor = beta.group(2) == null ? BigInteger.ZERO : new BigInteger(beta.group(2));
                    int order = betaMajor.compareTo(BigInteger.valueOf(5));
                    if (order < 0 || (order == 0 && betaMinor.signum() == 0)) {
                        throw new IncompatibleProviderException(
                            "CobbleDollars " + version + " precedes the minimum supported Beta-5.1");
                    }
                }
            }
        }
    }

    static Capabilities verifyCapabilities(Class<?> playerClass, Class<?> playerInterface,
                                           Class<?> witnessInterface, MethodHandles.Lookup lookup)
            throws IncompatibleProviderException {
        if (playerInterface == null || !playerInterface.isInterface()) {
            throw new IncompatibleProviderException("CobbleDollars player contract is not an interface");
        }
        if (!playerInterface.isAssignableFrom(playerClass)) {
            throw new IncompatibleProviderException(
                playerClass.getSimpleName() + " does not implement " + playerInterface.getName());
        }
        if (!witnessInterface.isAssignableFrom(playerClass)) {
            throw new IncompatibleProviderException(
                playerClass.getSimpleName() + " does not implement required witness mixin " + witnessInterface.getName());
        }
        try {
            MethodHandle read = lookup.findVirtual(playerInterface, "cobbleDollars$getCobbleDollars",
                MethodType.methodType(BigInteger.class))
                .asType(MethodType.methodType(BigInteger.class, playerClass));
            MethodHandle write = lookup.findVirtual(playerInterface, "cobbleDollars$setCobbleDollars",
                MethodType.methodType(void.class, BigInteger.class))
                .asType(MethodType.methodType(void.class, playerClass, BigInteger.class));
            return new Capabilities(read, write);
        } catch (NoSuchMethodException | IllegalAccessException error) {
            throw new IncompatibleProviderException(
                "CobbleDollars player interface is missing required BigInteger balance accessors", error);
        }
    }

    public String providerVersion() {
        return providerVersion;
    }

    public BigInteger balance(ServerPlayer player) {
        requireServerThread();
        try {
            BigInteger amount = (BigInteger) read.invokeExact(player);
            return Objects.requireNonNull(amount, "CobbleDollars returned no balance");
        } catch (Throwable error) {
            throw new IllegalStateException("Unable to read the CobbleDollars balance", error);
        }
    }

    void writeBalance(ServerPlayer player, BigInteger amount) {
        requireServerThread();
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("CobbleDollars balance would be negative");
        }
        try {
            write.invokeExact(player, amount);
        } catch (Throwable error) {
            throw new IllegalStateException("Unable to update the CobbleDollars balance", error);
        }
    }

    private void requireServerThread() {
        if (!server.isSameThread()) {
            throw new IllegalStateException("CobbleDollars requires the server thread");
        }
    }
}
