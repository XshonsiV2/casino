package com.xshonsi.cobbleroyale.mc.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Classpath-backed catalog of the segmented Grand V3/V4.3 luxury casino buildings:
 * - {@code grand_royale_palace}: 96x28x96 across 9 NBT templates (17 games + 14 furniture families)
 * - {@code salon_royale}: 48x23x56 across 4 NBT templates (8 games + 14 furniture families)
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

    public record ExhibitPlacement(ResourceLocation species, BlockPos localPos, Direction facing) {}

    public record StructureSpec(
            String id,
            int sizeX,
            int sizeY,
            int sizeZ,
            BlockPos entryOffset,
            int dataVersion,
            List<Segment> segments,
            List<AnchorPlacement> placements,
            List<GrandMerchantStations.Station> merchants,
            List<ExhibitPlacement> exhibits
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

        public int rotatedSizeX(Rotation rotation) {
            return switch (rotation) {
                case CLOCKWISE_90, COUNTERCLOCKWISE_90 -> sizeZ;
                case NONE, CLOCKWISE_180 -> sizeX;
            };
        }

        public int rotatedSizeZ(Rotation rotation) {
            return switch (rotation) {
                case CLOCKWISE_90, COUNTERCLOCKWISE_90 -> sizeX;
                case NONE, CLOCKWISE_180 -> sizeZ;
            };
        }

        /**
         * Maps an unrotated building-local position (dx, dy, dz) into the normalized
         * [0..rotatedSizeX-1] x [0..sizeY-1] x [0..rotatedSizeZ-1] bounding box for {@code rotation}.
         */
        public BlockPos rotateOffset(BlockPos local, Rotation rotation) {
            int dx = local.getX();
            int dy = local.getY();
            int dz = local.getZ();
            return switch (rotation) {
                case NONE -> local;
                case CLOCKWISE_90 -> new BlockPos(sizeZ - 1 - dz, dy, dx);
                case CLOCKWISE_180 -> new BlockPos(sizeX - 1 - dx, dy, sizeZ - 1 - dz);
                case COUNTERCLOCKWISE_90 -> new BlockPos(dz, dy, sizeX - 1 - dx);
            };
        }

        /**
         * Returns the exact local origin to pass to {@code StructureTemplate.placeInWorld} with
         * {@code settings.setRotation(rotation)} so all segments stitch inside the normalized rotated footprint.
         */
        public BlockPos segmentOrigin(Segment segment, Rotation rotation) {
            return rotateOffset(segment.originOffset(), rotation);
        }

        public FloorFootprint floorFootprint() {
            return FLOOR_FOOTPRINTS.computeIfAbsent(id, ignored -> computeFloorFootprint(this));
        }
    }

    /**
     * Exact y=0 occupied-column mask extracted once from the structure's NBT templates.
     * Both buildings have zero roof overhang beyond their y=0 floor footprint, so this mask
     * identifies every column that belongs to the structure interior/foundation without
     * unnecessarily carving outside exterior walls.
     */
    public static final class FloorFootprint {
        private final int sizeX;
        private final int sizeZ;
        private final BitSet occupied;
        private final int columnCount;

        private FloorFootprint(int sizeX, int sizeZ, BitSet occupied, int columnCount) {
            this.sizeX = sizeX;
            this.sizeZ = sizeZ;
            this.occupied = occupied;
            this.columnCount = columnCount;
        }

        public int columnCount() {
            return columnCount;
        }

        public boolean hasFloorUnrotated(int dx, int dz) {
            if (dx < 0 || dz < 0 || dx >= sizeX || dz >= sizeZ) {
                return false;
            }
            return occupied.get(dz * sizeX + dx);
        }

        public boolean hasFloorRotated(int rx, int rz, Rotation rotation) {
            int dx;
            int dz;
            switch (rotation) {
                case NONE -> {
                    dx = rx;
                    dz = rz;
                }
                case CLOCKWISE_90 -> {
                    dx = rz;
                    dz = sizeZ - 1 - rx;
                }
                case CLOCKWISE_180 -> {
                    dx = sizeX - 1 - rx;
                    dz = sizeZ - 1 - rz;
                }
                case COUNTERCLOCKWISE_90 -> {
                    dx = sizeX - 1 - rz;
                    dz = rx;
                }
                default -> throw new IllegalStateException("Unexpected rotation: " + rotation);
            }
            return hasFloorUnrotated(dx, dz);
        }
    }

    private static final Map<String, FloorFootprint> FLOOR_FOOTPRINTS = new ConcurrentHashMap<>();

    private static FloorFootprint computeFloorFootprint(StructureSpec spec) {
        BitSet bits = new BitSet(spec.sizeX() * spec.sizeZ());
        for (Segment seg : spec.segments()) {
            String path = "/data/cobbleroyale/structure/" + seg.template().getPath() + ".nbt";
            try (InputStream in = GrandStructureCatalog.class.getResourceAsStream(path)) {
                if (in == null) {
                    continue;
                }
                CompoundTag nbt = NbtIo.readCompressed(in, NbtAccounter.create(64L * 1024 * 1024));
                ListTag blocks = nbt.getList("blocks", Tag.TAG_COMPOUND);
                BlockPos off = seg.originOffset();
                for (int i = 0; i < blocks.size(); i++) {
                    CompoundTag b = blocks.getCompound(i);
                    ListTag pos = b.getList("pos", Tag.TAG_INT);
                    int wy = off.getY() + pos.getInt(1);
                    if (wy == 0) {
                        int wx = off.getX() + pos.getInt(0);
                        int wz = off.getZ() + pos.getInt(2);
                        if (wx >= 0 && wx < spec.sizeX() && wz >= 0 && wz < spec.sizeZ()) {
                            bits.set(wz * spec.sizeX() + wx);
                        }
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Failed reading floor footprint for " + seg.template(), e);
            }
        }
        return new FloorFootprint(spec.sizeX(), spec.sizeZ(), bits, bits.cardinality());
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
                        List.copyOf(placements),
                        readMerchants(doc, id, size),
                        readExhibits(doc)
                ));
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read Grand V3 structure manifest: " + path, e);
            }
        }
        SPECS = Collections.unmodifiableMap(map);
    }

    private static List<GrandMerchantStations.Station> readMerchants(JsonObject doc, String id, JsonArray size) {
        var stations = new ArrayList<GrandMerchantStations.Station>();
        var roles = new HashSet<MerchantRole>();
        var positions = new HashSet<BlockPos>();
        for (JsonElement element : doc.getAsJsonArray("merchants")) {
            JsonObject station = element.getAsJsonObject();
            var role = MerchantRole.byKey(station.get("role").getAsString()).orElseThrow();
            JsonArray xyz = station.getAsJsonArray("position");
            var pos = new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
            var facing = Direction.byName(station.get("facing").getAsString());
            var floorId = ResourceLocation.parse(station.get("floor").getAsString());
            if (facing == null || !facing.getAxis().isHorizontal()
                    || pos.getX() < 1 || pos.getX() >= size.get(0).getAsInt() - 1
                    || pos.getY() != 1 || pos.getZ() < 1 || pos.getZ() >= size.get(2).getAsInt() - 1
                    || !roles.add(role) || !positions.add(pos)) {
                throw new IllegalStateException("Invalid merchant station for " + id + ": " + station);
            }
            stations.add(new GrandMerchantStations.Station(role, pos, facing, floorId));
        }
        if (stations.size() != MerchantRole.values().length) {
            throw new IllegalStateException("Missing merchant roles for " + id);
        }
        return List.copyOf(stations);
    }

    private static List<ExhibitPlacement> readExhibits(JsonObject doc) {
        List<ExhibitPlacement> exhibits = new ArrayList<>();
        for (JsonElement element : doc.getAsJsonArray("exhibits")) {
            JsonObject exhibit = element.getAsJsonObject();
            JsonArray xyz = exhibit.getAsJsonArray("position");
            ResourceLocation species = ResourceLocation.fromNamespaceAndPath("cobblemon", exhibit.get("species").getAsString());
            BlockPos pos = new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
            Direction facing = Direction.byName(exhibit.get("facing").getAsString());
            if (facing == null || !facing.getAxis().isHorizontal()) {
                throw new IllegalStateException("Invalid exhibit facing: " + exhibit);
            }
            exhibits.add(new ExhibitPlacement(species, pos, facing));
        }
        return List.copyOf(exhibits);
    }

    private GrandStructureCatalog() {}

    public static StructureSpec byId(String id) {
        return SPECS.get(id);
    }

    public static Collection<StructureSpec> all() {
        return SPECS.values();
    }
}
