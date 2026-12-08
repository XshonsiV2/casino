package com.xshonsi.cobbleroyale.mc.block.grand;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Immutable runtime specification parsed directly from a Codex Grand V3 manifest JSON.
 * Provides exact O(1) rotated offsets, voxel collision shapes, light levels, seats, and motion rig data
 * for all four horizontal orientations without duplicating or approximating geometry.
 */
public final class GrandAssemblySpec {
    private static final VoxelShape INTERACTION_FALLBACK = Block.box(1.0, 0.0, 1.0, 15.0, 16.0, 15.0);
    private static final Map<Direction, VoxelShape> EMPTY_COLLISIONS = sharedShape(Shapes.empty());
    private static final Map<Direction, VoxelShape> INTERACTION_OUTLINES = sharedShape(INTERACTION_FALLBACK);

    public record SeatSpec(BlockPos offset, Direction facing, double mountX, double mountY, double mountZ) {
        /** World-space entity mount point relative to the multiblock root block position. */
        public Vec3 worldMount(BlockPos rootPos) {
            return new Vec3(
                    rootPos.getX() + mountX / 16.0,
                    rootPos.getY() + mountY / 16.0,
                    rootPos.getZ() + mountZ / 16.0
            );
        }
    }

    public record Keyframe(float time, float x, float y, float z) {}

    public record MotionPiece(ResourceLocation model, int x, int y, int z) {}

    public record MotionGroupSpec(
            String name,
            String channel,
            String trigger,
            String binding,
            Map<Direction, Vec3> rotatedPivotsVoxels,
            List<Keyframe> keyframes,
            List<Keyframe> translationKeyframes,
            List<MotionPiece> pieces
    ) {}

    private final String key;
    private final String category;
    private final String gameId;
    private final String blockId;
    private final String languageKey;
    private final boolean cutout;
    private final int width;
    private final int depth;
    private final int height;
    private final GrandPart rootPart;
    private final List<GrandPart> parts;
    private final Map<String, GrandPart> partsByName;
    private final Map<GrandPart, Integer> lightHints;
    private final Map<Direction, Map<GrandPart, BlockPos>> offsets;
    private final Map<GrandPart, Map<Direction, VoxelShape>> collisionShapes;
    private final Map<GrandPart, Map<Direction, VoxelShape>> outlineShapes;
    private final Map<Direction, List<SeatSpec>> seats;
    private final List<MotionGroupSpec> motionGroups;

    private GrandAssemblySpec(
            String key, String category, String gameId, String blockId, String languageKey, boolean cutout,
            int width, int depth, int height, GrandPart rootPart, List<GrandPart> parts,
            Map<String, GrandPart> partsByName, Map<GrandPart, Integer> lightHints,
            Map<Direction, Map<GrandPart, BlockPos>> offsets,
            Map<GrandPart, Map<Direction, VoxelShape>> collisionShapes,
            Map<GrandPart, Map<Direction, VoxelShape>> outlineShapes,
            Map<Direction, List<SeatSpec>> seats,
            List<MotionGroupSpec> motionGroups
    ) {
        this.key = key;
        this.category = category;
        this.gameId = gameId;
        this.blockId = blockId;
        this.languageKey = languageKey;
        this.cutout = cutout;
        this.width = width;
        this.depth = depth;
        this.height = height;
        this.rootPart = rootPart;
        this.parts = List.copyOf(parts);
        this.partsByName = Collections.unmodifiableMap(partsByName);
        this.lightHints = Collections.unmodifiableMap(lightHints);
        this.offsets = offsets;
        this.collisionShapes = collisionShapes;
        this.outlineShapes = outlineShapes;
        this.seats = seats;
        this.motionGroups = List.copyOf(motionGroups);
    }

    public static GrandAssemblySpec parse(String key, JsonObject doc) {
        String category = doc.get("class").getAsString();
        String gameId = doc.has("game_id") && !doc.get("game_id").isJsonNull()
                ? doc.get("game_id").getAsString() : null;
        String fullBlockId = doc.get("block_id").getAsString();
        String blockId = fullBlockId.contains(":") ? fullBlockId.split(":", 2)[1] : fullBlockId;
        String languageKey = doc.get("language_key").getAsString();
        boolean cutout = "cutout".equals(doc.get("render_layer").getAsString());
        JsonArray dims = doc.getAsJsonArray("width_depth_height");
        int width = dims.get(0).getAsInt();
        int depth = dims.get(1).getAsInt();
        int height = dims.get(2).getAsInt();

        String rootPartName = doc.get("root_part").getAsString();
        List<GrandPart> parts = new ArrayList<>();
        Map<String, GrandPart> partsByName = new LinkedHashMap<>();
        Map<GrandPart, Integer> lightHints = new LinkedHashMap<>();
        Map<GrandPart, Map<Direction, VoxelShape>> collisionShapes = new LinkedHashMap<>();
        Map<GrandPart, Map<Direction, VoxelShape>> outlineShapes = new LinkedHashMap<>();

        for (JsonElement elem : doc.getAsJsonArray("parts")) {
            JsonObject pObj = elem.getAsJsonObject();
            String pName = pObj.get("part").getAsString();
            JsonArray xyz = pObj.getAsJsonArray("xyz");
            GrandPart part = new GrandPart(pName, xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
            parts.add(part);
            partsByName.put(pName, part);
            lightHints.put(part, pObj.has("light_hint") ? Math.clamp(pObj.get("light_hint").getAsInt(), 0, 15) : 0);

            VoxelShape northCollision = Shapes.empty();
            for (JsonElement volElem : pObj.getAsJsonArray("collision_voxels")) {
                JsonArray pair = volElem.getAsJsonArray();
                JsonArray low = pair.get(0).getAsJsonArray();
                JsonArray high = pair.get(1).getAsJsonArray();
                VoxelShape box = Block.box(
                        low.get(0).getAsDouble(), low.get(1).getAsDouble(), low.get(2).getAsDouble(),
                        high.get(0).getAsDouble(), high.get(1).getAsDouble(), high.get(2).getAsDouble()
                );
                northCollision = Shapes.joinUnoptimized(northCollision, box, BooleanOp.OR);
            }
            Map<Direction, VoxelShape> rotatedCol = rotateShape(northCollision);
            collisionShapes.put(part, rotatedCol);
            outlineShapes.put(part, northCollision.isEmpty() ? INTERACTION_OUTLINES : rotatedCol);
        }

        GrandPart rootPart = partsByName.get(rootPartName);
        if (rootPart == null) {
            throw new IllegalArgumentException("Root part '" + rootPartName + "' missing in manifest " + key);
        }

        JsonObject rotDoc = doc.getAsJsonObject("rotation");
        Map<Direction, Map<GrandPart, BlockPos>> offsets = new EnumMap<>(Direction.class);
        Map<Direction, List<SeatSpec>> seats = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            JsonObject dirObj = rotDoc.getAsJsonObject(facing.getSerializedName());
            JsonObject offObj = dirObj.getAsJsonObject("offsets");
            Map<GrandPart, BlockPos> partOffsets = new LinkedHashMap<>(parts.size());
            for (GrandPart part : parts) {
                JsonArray arr = offObj.getAsJsonArray(part.name());
                partOffsets.put(part, new BlockPos(arr.get(0).getAsInt(), arr.get(1).getAsInt(), arr.get(2).getAsInt()));
            }
            offsets.put(facing, Collections.unmodifiableMap(partOffsets));

            List<SeatSpec> dirSeats = new ArrayList<>();
            for (JsonElement sElem : dirObj.getAsJsonArray("seats")) {
                JsonObject sObj = sElem.getAsJsonObject();
                JsonArray sOff = sObj.getAsJsonArray("offset");
                JsonArray sMount = sObj.getAsJsonArray("mount");
                Direction sFace = Direction.byName(sObj.get("facing").getAsString().toLowerCase(Locale.ROOT));
                dirSeats.add(new SeatSpec(
                        new BlockPos(sOff.get(0).getAsInt(), sOff.get(1).getAsInt(), sOff.get(2).getAsInt()),
                        sFace == null ? Direction.NORTH : sFace,
                        sMount.get(0).getAsDouble(), sMount.get(1).getAsDouble(), sMount.get(2).getAsDouble()
                ));
            }
            seats.put(facing, List.copyOf(dirSeats));
        }

        List<MotionGroupSpec> motionGroups = new ArrayList<>();
        if (doc.has("motion") && doc.get("motion").isJsonObject()) {
            JsonObject motionObj = doc.getAsJsonObject("motion");
            for (Map.Entry<String, JsonElement> entry : motionObj.entrySet()) {
                String boneName = entry.getKey();
                JsonObject bone = entry.getValue().getAsJsonObject();
                Map<Direction, Vec3> rotatedPivots = new EnumMap<>(Direction.class);
                for (Direction facing : Direction.Plane.HORIZONTAL) {
                    JsonArray pArr = rotDoc.getAsJsonObject(facing.getSerializedName())
                            .getAsJsonObject("pivots").getAsJsonArray(boneName);
                    rotatedPivots.put(facing, new Vec3(
                            pArr.get(0).getAsDouble(), pArr.get(1).getAsDouble(), pArr.get(2).getAsDouble()));
                }
                List<Keyframe> keyframes = parseKeyframes(bone.getAsJsonArray("keyframes"));
                List<Keyframe> transFrames = bone.has("translation_keyframes")
                        ? parseKeyframes(bone.getAsJsonArray("translation_keyframes")) : List.of();
                List<MotionPiece> pieces = new ArrayList<>();
                for (JsonElement pieceElem : bone.getAsJsonArray("pieces")) {
                    JsonObject pObj = pieceElem.getAsJsonObject();
                    JsonArray pXyz = pObj.getAsJsonArray("xyz");
                    pieces.add(new MotionPiece(
                            ResourceLocation.parse(pObj.get("model").getAsString()),
                            pXyz.get(0).getAsInt(), pXyz.get(1).getAsInt(), pXyz.get(2).getAsInt()
                    ));
                }
                motionGroups.add(new MotionGroupSpec(
                        boneName,
                        bone.get("channel").getAsString(),
                        bone.get("trigger").getAsString(),
                        bone.get("binding").getAsString(),
                        rotatedPivots,
                        keyframes,
                        transFrames,
                        pieces
                ));
            }
        }

        return new GrandAssemblySpec(
                key, category, gameId, blockId, languageKey, cutout,
                width, depth, height, rootPart, parts, partsByName, lightHints,
                offsets, collisionShapes, outlineShapes, seats, motionGroups
        );
    }

    private static List<Keyframe> parseKeyframes(JsonArray array) {
        if (array == null) {
            return List.of();
        }
        List<Keyframe> result = new ArrayList<>(array.size());
        for (JsonElement e : array) {
            JsonArray arr = e.getAsJsonArray();
            result.add(new Keyframe(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(),
                    arr.get(2).getAsFloat(), arr.get(3).getAsFloat()));
        }
        return List.copyOf(result);
    }

    private static Map<Direction, VoxelShape> rotateShape(VoxelShape north) {
        if (north.isEmpty()) {
            return EMPTY_COLLISIONS;
        }
        VoxelShape optimized = north.optimize();
        List<AABB> boxes = optimized.toAabbs();
        Map<Direction, VoxelShape> result = new EnumMap<>(Direction.class);
        VoxelShape east = Shapes.empty();
        VoxelShape south = Shapes.empty();
        VoxelShape west = Shapes.empty();
        for (AABB box : boxes) {
            east = Shapes.joinUnoptimized(east, Shapes.box(
                    1.0 - box.maxZ, box.minY, box.minX, 1.0 - box.minZ, box.maxY, box.maxX), BooleanOp.OR);
            south = Shapes.joinUnoptimized(south, Shapes.box(
                    1.0 - box.maxX, box.minY, 1.0 - box.maxZ, 1.0 - box.minX, box.maxY, 1.0 - box.minZ), BooleanOp.OR);
            west = Shapes.joinUnoptimized(west, Shapes.box(
                    box.minZ, box.minY, 1.0 - box.maxX, box.maxZ, box.maxY, 1.0 - box.minX), BooleanOp.OR);
        }
        result.put(Direction.NORTH, optimized);
        result.put(Direction.EAST, east.optimize());
        result.put(Direction.SOUTH, south.optimize());
        result.put(Direction.WEST, west.optimize());
        return result;
    }

    private static Map<Direction, VoxelShape> sharedShape(VoxelShape shape) {
        Map<Direction, VoxelShape> result = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            result.put(facing, shape);
        }
        return Collections.unmodifiableMap(result);
    }

    public String key() { return key; }
    public String category() { return category; }
    public boolean isGame() { return "game".equals(category); }
    public boolean isFurniture() { return "furniture".equals(category); }
    public String gameId() { return gameId; }
    public String blockId() { return blockId; }
    public String languageKey() { return languageKey; }
    public boolean isCutout() { return cutout; }
    public int width() { return width; }
    public int depth() { return depth; }
    public int height() { return height; }
    public GrandPart rootPart() { return rootPart; }
    public List<GrandPart> parts() { return parts; }
    public GrandPart partByName(String name) { return partsByName.get(name); }
    public int lightHint(GrandPart part) { return lightHints.getOrDefault(part, 0); }

    public Map<GrandPart, BlockPos> offsets(Direction facing) {
        return offsets.getOrDefault(facing, offsets.get(Direction.NORTH));
    }

    public BlockPos offset(Direction facing, GrandPart part) {
        return offsets(facing).getOrDefault(part, BlockPos.ZERO);
    }

    public BlockPos controllerPos(BlockPos partPos, Direction facing, GrandPart part) {
        BlockPos off = offset(facing, part);
        return partPos.offset(-off.getX(), -off.getY(), -off.getZ());
    }

    public VoxelShape collisionShape(GrandPart part, Direction facing) {
        Map<Direction, VoxelShape> byDir = collisionShapes.getOrDefault(part, collisionShapes.get(rootPart));
        return byDir == null ? Shapes.empty() : byDir.getOrDefault(facing, Shapes.empty());
    }

    public VoxelShape outlineShape(GrandPart part, Direction facing) {
        Map<Direction, VoxelShape> byDir = outlineShapes.getOrDefault(part, outlineShapes.get(rootPart));
        return byDir == null ? INTERACTION_FALLBACK : byDir.getOrDefault(facing, INTERACTION_FALLBACK);
    }

    public List<SeatSpec> seats(Direction facing) {
        return seats.getOrDefault(facing, List.of());
    }

    public int seatCount() {
        return seats.getOrDefault(Direction.NORTH, List.of()).size();
    }

    /** Returns world mount position for seatIndex, or null if no physical seat exists at that index. */
    public Vec3 seatWorldPos(BlockPos rootPos, Direction facing, int seatIndex) {
        List<SeatSpec> dirSeats = seats(facing);
        if (seatIndex < 0 || seatIndex >= dirSeats.size()) {
            return null;
        }
        return dirSeats.get(seatIndex).worldMount(rootPos);
    }

    /** Finds seat index matching a world-space perch position, or -1 if none. */
    public int seatIndexAt(BlockPos rootPos, Direction facing, BlockPos perchPos) {
        List<SeatSpec> dirSeats = seats(facing);
        for (int i = 0; i < dirSeats.size(); i++) {
            if (rootPos.offset(dirSeats.get(i).offset()).equals(perchPos)) {
                return i;
            }
        }
        return -1;
    }

    /** Finds nearest seat index for a clicked part offset, or -1 if assembly has no seats. */
    public int nearestSeatIndex(Direction facing, GrandPart clickedPart) {
        List<SeatSpec> dirSeats = seats(facing);
        if (dirSeats.isEmpty()) {
            return -1;
        }
        BlockPos partOff = offset(facing, clickedPart);
        int best = 0;
        double bestDistSq = Double.MAX_VALUE;
        for (int i = 0; i < dirSeats.size(); i++) {
            BlockPos seatOff = dirSeats.get(i).offset();
            double dx = seatOff.getX() - partOff.getX();
            double dz = seatOff.getZ() - partOff.getZ();
            double distSq = dx * dx + dz * dz;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = i;
            }
        }
        return best;
    }

    public List<MotionGroupSpec> motionGroups() {
        return motionGroups;
    }
}
