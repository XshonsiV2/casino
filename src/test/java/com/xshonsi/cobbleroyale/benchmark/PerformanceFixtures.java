package com.xshonsi.cobbleroyale.benchmark;

import com.sun.management.ThreadMXBean;
import com.xshonsi.cobbleroyale.ai.AiProfile;
import com.xshonsi.cobbleroyale.ai.PokerAgent;
import com.xshonsi.cobbleroyale.ai.ProfilePokerAgent;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.v3.omaha.BoundedOmahaAgent;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

import java.lang.management.ManagementFactory;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;

public final class PerformanceFixtures {
    private static final int WARMUP = 1000;
    private static final int SAMPLES = 2000;
    private static final String SESSION = "00000000-0000-0000-0000-000000000001";
    private static final String ROUND = "00000000-0000-0000-0000-000000000002";
    private static volatile int consumed;

    private PerformanceFixtures() {}

    public static void main(String[] args) {
        System.out.println("fixture,samples,p50_us,p95_us,p99_us,max_us,mean_cpu_us,mean_alloc_bytes,encoded_bytes");
        var holes = List.of(new Card(Card.Rank.ACE, Card.Suit.SPADES),
                new Card(Card.Rank.KING, Card.Suit.HEARTS), new Card(Card.Rank.TEN, Card.Suit.SPADES),
                new Card(Card.Rank.NINE, Card.Suit.HEARTS));
        var board = List.of(new Card(Card.Rank.ACE, Card.Suit.CLUBS),
                new Card(Card.Rank.TEN, Card.Suit.DIAMONDS), new Card(Card.Rank.JACK, Card.Suit.CLUBS));
        RngService holdemRandom = new Random(43)::nextInt;
        RngService omahaRandom = new Random(44)::nextInt;
        var holdem = new ProfilePokerAgent(AiProfile.ADVANCED);
        var holdemContext = new PokerAgent.PublicContext(UUID.fromString(SESSION), HoldemRound.Street.FLOP,
                holes.subList(0, 2), board, BigInteger.valueOf(500), BigInteger.ZERO, BigInteger.valueOf(100),
                BigInteger.TEN, BigInteger.valueOf(20), 8, Set.of(HoldemRound.Action.FOLD, HoldemRound.Action.CALL));
        var omaha = new BoundedOmahaAgent();
        var omahaContext = new BoundedOmahaAgent.PublicContext(OmahaRound.Street.FLOP, holes,
                board, 100, 500, 10, 20, 500, 5, Set.of(OmahaRound.Action.FOLD, OmahaRound.Action.CALL));
        measure("holdem_advanced_flop_9_seats", () -> holdem.decide(holdemContext, holdemRandom).action().ordinal());
        measure("omaha_flop_6_seats", () -> omaha.decide(omahaContext, omahaRandom).action().ordinal());
        measure("holdem_20_decisions_serial", () -> {
            int value = 0;
            for (int i = 0; i < 20; i++) {
                value += holdem.decide(holdemContext, holdemRandom).action().ordinal();
            }
            return value;
        });
        measure("omaha_20_decisions_serial", () -> {
            int value = 0;
            for (int i = 0; i < 20; i++) {
                value += omaha.decide(omahaContext, omahaRandom).action().ordinal();
            }
            return value;
        });

        var classic = new TableVisualSnapshot(
                new TableSnapshot(BlockPos.ZERO, 9, "european_roulette", false,
                        List.of(new TableText("phase.playing")), List.of()),
                new TableVisualSnapshot.Cards(List.of(), List.of(), false),
                new TableVisualSnapshot.RouletteState(false, List.of(), List.of(0, 14, 22, 3, 5)));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(1024), RegistryAccess.EMPTY);
        try {
            measure("codec_roulette_spectator", () -> {
                buffer.clear();
                TableVisualSnapshot.CODEC.encode(buffer, classic);
                return buffer.readableBytes();
            });
            measureOmahaCodec(buffer, false);
            measureOmahaCodec(buffer, true);
        } finally {
            buffer.release();
        }
    }

    private static void measureOmahaCodec(RegistryFriendlyByteBuf buffer, boolean seated) {
        var snapshot = new MinigameSnapshotPayload(BlockPos.ZERO, 14, "omaha", SESSION, ROUND,
                "playing", false, 125, 6, 6, seated, Map.of("street", "flop", "pot", "120"),
                seated ? Map.of("own_stack", "940") : Map.of(),
                List.of("AS", "KS", "7D"), seated ? List.of("AH", "KD", "9S", "8C") : List.of(),
                List.of(new TableText("phase.playing")), List.of());
        measure(seated ? "codec_omaha_seat" : "codec_omaha_spectator", () -> {
            buffer.clear();
            MinigameSnapshotPayload.CODEC.encode(buffer, snapshot);
            return buffer.readableBytes();
        });
    }

    private static void measure(String fixture, IntSupplier workload) {
        for (int i = 0; i < WARMUP; i++) {
            consumed = workload.getAsInt();
        }
        var thread = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long[] latency = new long[SAMPLES];
        long allocatedBefore = thread.getCurrentThreadAllocatedBytes();
        long cpuBefore = thread.getCurrentThreadCpuTime();
        for (int i = 0; i < latency.length; i++) {
            long start = System.nanoTime();
            consumed = workload.getAsInt();
            latency[i] = System.nanoTime() - start;
        }
        long cpu = thread.getCurrentThreadCpuTime() - cpuBefore;
        long allocated = thread.getCurrentThreadAllocatedBytes() - allocatedBefore;
        Arrays.sort(latency);
        String size = fixture.startsWith("codec_") ? Integer.toString(consumed) : "";
        System.out.printf(Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%d,%s%n",
                fixture, latency.length, percentile(latency, 0.50), percentile(latency, 0.95),
                percentile(latency, 0.99), percentile(latency, 1.0), cpu / (1000.0 * SAMPLES), allocated / SAMPLES, size);
    }

    private static double percentile(long[] sorted, double fraction) {
        return sorted[(int) Math.ceil(sorted.length * fraction) - 1] / 1000.0;
    }
}
