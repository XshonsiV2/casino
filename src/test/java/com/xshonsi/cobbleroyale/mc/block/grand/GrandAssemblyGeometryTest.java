package com.xshonsi.cobbleroyale.mc.block.grand;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.management.ThreadMXBean;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;

public final class GrandAssemblyGeometryTest {
    private static final VoxelShape SELECTION_FALLBACK = Block.box(1, 0, 1, 15, 16, 15);
    private static volatile GrandAssemblySpec parsedSpec;

    @Test
    void allManifestCollisionsAndSelectionOutlinesMatchTheSourceInEveryOrientation() throws IOException {
        for (var entry : manifests().entrySet()) {
            String key = entry.getKey();
            GrandAssemblySpec spec = GrandAssemblySpec.parse(key, entry.getValue());
            for (JsonElement element : entry.getValue().getAsJsonArray("parts")) {
                JsonObject row = element.getAsJsonObject();
                GrandPart part = spec.partByName(row.get("part").getAsString());
                for (Direction facing : Direction.Plane.HORIZONTAL) {
                    VoxelShape expected = Shapes.empty();
                    for (JsonElement geometry : row.getAsJsonArray("collision_voxels")) {
                        var pair = geometry.getAsJsonArray();
                        var low = pair.get(0).getAsJsonArray();
                        var high = pair.get(1).getAsJsonArray();
                        double x0 = low.get(0).getAsDouble(), y0 = low.get(1).getAsDouble(), z0 = low.get(2).getAsDouble();
                        double x1 = high.get(0).getAsDouble(), y1 = high.get(1).getAsDouble(), z1 = high.get(2).getAsDouble();
                        VoxelShape box = switch (facing) {
                            case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
                            case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
                            case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
                            default -> Block.box(x0, y0, z0, x1, y1, z1);
                        };
                        expected = Shapes.or(expected, box);
                    }
                    String location = key + "/" + part.name() + "/" + facing;
                    assertFalse(Shapes.joinIsNotEmpty(expected, spec.collisionShape(part, facing), BooleanOp.NOT_SAME),
                            () -> "Collision differs at " + location);
                    VoxelShape outline = expected.isEmpty() ? SELECTION_FALLBACK : expected;
                    assertFalse(Shapes.joinIsNotEmpty(outline, spec.outlineShape(part, facing), BooleanOp.NOT_SAME),
                            () -> "Selection differs at " + location);
                }
            }
        }
    }

    public static void main(String[] args) throws IOException {
        Map<String, JsonObject> input = manifests();
        var thread = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int i = 0; i < 8; i++) {
            parseCatalog(input);
        }
        System.out.println("sample,manifests,wall_ms,thread_cpu_ms,thread_allocated_bytes");
        for (int sample = 1; sample <= 12; sample++) {
            long allocationsBefore = thread.getCurrentThreadAllocatedBytes();
            long cpuBefore = thread.getCurrentThreadCpuTime();
            long start = System.nanoTime();
            parseCatalog(input);
            long elapsed = System.nanoTime() - start;
            long cpu = thread.getCurrentThreadCpuTime() - cpuBefore;
            long allocated = thread.getCurrentThreadAllocatedBytes() - allocationsBefore;
            System.out.printf(Locale.ROOT, "%d,%d,%.3f,%.3f,%d%n",
                    sample, input.size(), elapsed / 1e6, cpu / 1e6, allocated);
        }
    }

    private static void parseCatalog(Map<String, JsonObject> documents) {
        documents.forEach((key, document) -> parsedSpec = GrandAssemblySpec.parse(key, document));
    }

    private static Map<String, JsonObject> manifests() throws IOException {
        var documents = new LinkedHashMap<String, JsonObject>();
        var keys = Stream.of(GrandAssemblyCatalog.CLASSIC_GAME_KEYS, GrandAssemblyCatalog.EXPANSION_GAME_KEYS,
                GrandAssemblyCatalog.FURNITURE_KEYS).flatMap(java.util.Collection::stream).toList();
        for (String key : keys) {
            String path = "/data/cobbleroyale/grand_v3/manifests/" + key + ".json";
            try (var stream = Objects.requireNonNull(GrandAssemblyGeometryTest.class.getResourceAsStream(path), path);
                 var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                documents.put(key, JsonParser.parseReader(reader).getAsJsonObject());
            }
        }
        return documents;
    }
}
