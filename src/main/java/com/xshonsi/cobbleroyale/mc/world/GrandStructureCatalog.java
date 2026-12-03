package com.xshonsi.cobbleroyale.mc.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Classpath-backed catalog of Codex's segmented Grand V3 buildings:
 * - {@code grand_royale_palace}: 96x96x28 across 9 NBT templates (180 furnished anchors)
 * - {@code salon_royale}: 48x56x23 across 4 NBT templates (69 furnished anchors)
 */
public final class GrandStructureCatalog {
    public static final List<String> STRUCTURE_IDS = List.of("grand_royale_palace", "salon_royale");

    public record Segment(
            ResourceLocation template,
            BlockPos originOffset,
            int sizeX,
            int sizeY,
            int sizeZ,
            int blockCount,
            String sha256
    ) {
        public long volume() {
            return (long) sizeX * sizeY * sizeZ;
        }
    }

    public record AnchorPlacement(
            String assemblyKey,
            String label,
            BlockPos rootOffset,
            Direction facing,
            Map<String, BlockPos> partOffsets
    ) {}

    public record StructureSpec(
            String id,
            int sizeX,
            int sizeY,
            int sizeZ,
            BlockPos entryOffset,
            int dataVersion,
            List<Segment> segments,
            List<AnchorPlacement> placements
    ) {
        public long boundingVolume() {
            return (long) sizeX * sizeY * sizeZ;
        }

        public int totalTemplateBlocks() {
            int sum = 0;
            for (Segment seg : segments) {
                sum += seg.blockCount();
            }
            return sum;
        }
    }

    private static final Map<String, StructureSpec> SPECS;

    static {
        Map<String, StructureSpec> map = new LinkedHashMap<>();
        for (String id : STRUCTURE_IDS) {
            String path = "/data/cobbleroyale/grand_v3/structures/" + id + ".json";
            try (InputStream stream = GrandStructureCatalog.class.getResourceAsStream(path)) {
                if (stream == null) {
                    throw new IllegalStateException("Missing Grand V3 structure manifest: " + path);
                }
                JsonObject doc = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonArray size = doc.getAsJsonArray("size_xyz");
                JsonArray entry = doc.getAsJsonArray("entry");
                List<Segment> segments = new ArrayList<>();
                for (JsonElement elem : doc.getAsJsonArray("pieces")) {
                    JsonObject p = elem.getAsJsonObject();
                    JsonArray orig = p.getAsJsonArray("origin");
                    JsonArray pSize = p.getAsJsonArray("size");
                    segments.add(new Segment(
                            ResourceLocation.parse(p.get("template").getAsString()),
                            new BlockPos(orig.get(0).getAsInt(), orig.get(1).getAsInt(), orig.get(2).getAsInt()),
                            pSize.get(0).getAsInt(), pSize.get(1).getAsInt(), pSize.get(2).getAsInt(),
                            p.get("blocks").getAsInt(),
                            p.get("sha256").getAsString()
                    ));
                }
                List<AnchorPlacement> placements = new ArrayList<>();
                if (doc.has("placements") && doc.get("placements").isJsonArray()) {
                    for (JsonElement elem : doc.getAsJsonArray("placements")) {
                        JsonObject pl = elem.getAsJsonObject();
                        JsonArray r = pl.getAsJsonArray("root");
                        Direction facing = Direction.byName(
                                pl.get("facing").getAsString().toLowerCase(Locale.ROOT));
                        Map<String, BlockPos> parts = new LinkedHashMap<>();
                        if (pl.has("parts") && pl.get("parts").isJsonObject()) {
                            for (Map.Entry<String, JsonElement> pe : pl.getAsJsonObject("parts").entrySet()) {
                                JsonArray pa = pe.getValue().getAsJsonArray();
                                parts.put(pe.getKey(), new BlockPos(
                                        pa.get(0).getAsInt(), pa.get(1).getAsInt(), pa.get(2).getAsInt()));
                            }
                        }
                        placements.add(new AnchorPlacement(
                                pl.get("id").getAsString(),
                                pl.has("label") ? pl.get("label").getAsString() : pl.get("id").getAsString(),
                                new BlockPos(r.get(0).getAsInt(), r.get(1).getAsInt(), r.get(2).getAsInt()),
                                facing == null ? Direction.NORTH : facing,
                                Collections.unmodifiableMap(parts)
                        ));
                    }
                }
                map.put(id, new StructureSpec(
                        id,
                        size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt(),
                        new BlockPos(entry.get(0).getAsInt(), entry.get(1).getAsInt(), entry.get(2).getAsInt()),
                        doc.get("data_version").getAsInt(),
                        List.copyOf(segments),
                        List.copyOf(placements)
                ));
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read Grand V3 structure manifest: " + path, e);
            }
        }
        SPECS = Collections.unmodifiableMap(map);
    }

    private GrandStructureCatalog() {}

    public static StructureSpec byId(String id) {
        return SPECS.get(id);
    }

    public static Collection<StructureSpec> all() {
        return SPECS.values();
    }
}
