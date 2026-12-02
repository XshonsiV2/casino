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
    private static final Pattern BETA = Pattern.compile("^2\\.0\\.0\\+Beta-(\\d+)(?:\\.(\\d+))?(?:\\+.*)?$", Pattern.CASE_INSENSITIVE);

    private final MinecraftServer server;
    private final MethodHandle read;
    private final MethodHandle write;

    private CobbleDollarsAdapter(MinecraftServer server, MethodHandle read, MethodHandle write) {
        this.server = server;
        this.read = read;
        this.write = write;
    }

    public static CobbleDollarsAdapter link(MinecraftServer server) throws ReflectiveOperationException {
        var mod = FabricLoader.getInstance().getModContainer("cobbledollars")
            .orElseThrow(() -> new ClassNotFoundException("CobbleDollars is unavailable"));
        String version = mod.getMetadata().getVersion().getFriendlyString();
        Matcher beta = BETA.matcher(version);
        if (beta.matches()) {
            BigInteger major = new BigInteger(beta.group(1));
            BigInteger minor = beta.group(2) == null ? BigInteger.ZERO : new BigInteger(beta.group(2));
            int order = major.compareTo(BigInteger.valueOf(5));
            if (order < 0 || order == 0 && minor.signum() == 0) {
                LOGGER.warn("CobbleDollars {} precedes the verified baseline Beta-5.1", version);
            }
        }

        Class<?> playerInterface = Class.forName(PLAYER_INTERFACE, false, CobbleDollarsAdapter.class.getClassLoader());
        if (!playerInterface.isAssignableFrom(ServerPlayer.class) || !PlayerWitness.class.isAssignableFrom(ServerPlayer.class)) {
            throw new ReflectiveOperationException("The required ServerPlayer mixins are unavailable");
        }
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        MethodHandle read = lookup.findVirtual(playerInterface, "cobbleDollars$getCobbleDollars",
            MethodType.methodType(BigInteger.class)).asType(MethodType.methodType(BigInteger.class, ServerPlayer.class));
        MethodHandle write = lookup.findVirtual(playerInterface, "cobbleDollars$setCobbleDollars",
            MethodType.methodType(void.class, BigInteger.class)).asType(MethodType.methodType(void.class, ServerPlayer.class, BigInteger.class));
        return new CobbleDollarsAdapter(server, read, write);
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
