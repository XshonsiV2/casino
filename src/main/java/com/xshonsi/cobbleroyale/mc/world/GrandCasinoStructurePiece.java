package com.xshonsi.cobbleroyale.mc.world;

import com.cobblemon.mod.common.block.DisplayCaseBlock;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.Optional;

/**
 * Chunk-safe Minecraft 1.21.1 {@link StructurePiece} representing one NBT segment of
 * Grand Royale Palace or Salon Royale during natural world generation.
 *
 * <p>Lifecycle & safety guarantees:
 * <ul>
 *   <li>Strictly clipped to the active chunk's {@code chunkBox} — never loads or touches neighbor chunks.</li>
 *   <li>Clears interior blocks strictly inside the structure's exact {@code y=0} floor footprint
 *       (since Grand NBT templates omit interior air blocks) so terrain/trees never poke through rooms.</li>
 *   <li>Adds a bounded shallow plinth foundation skirt (at most {@code maxFoundationDepth} blocks beneath
 *       solid {@code y=0} floor columns, never disproportionate artificial platforms) so gentle slopes sit flush.</li>
 *   <li>Uses {@link Mirror#NONE} always, preserving exact asymmetric multiblock geometry across all 4 rotations.</li>
 *   <li>Persists completely via {@link #addAdditionalSaveData} so chunk unload/reload and server restarts
 *       never duplicate or corrupt partially generated structures.</li>
 * </ul>
 */
public final class GrandCasinoStructurePiece extends StructurePiece {
    public static final int MAX_ALLOWED_FOUNDATION_DEPTH = 6;
    private static final BlockState FOUNDATION_BLOCK = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public static final StructurePieceType.StructureTemplateType TYPE = GrandCasinoStructurePiece::new;

    private final StructureTemplateManager templateManager;
    private final String structureId;
    private final int segmentIndex;
    private final ResourceLocation templateId;
    private final Rotation rotation;
    private final BlockPos buildingOrigin;
    private final BlockPos segmentWorldOrigin;
    private final int maxFoundationDepth;
    private final boolean generateMerchants;

    public GrandCasinoStructurePiece(
            StructureTemplateManager templateManager,
            String structureId,
            int segmentIndex,
            ResourceLocation templateId,
            Rotation rotation,
            BlockPos buildingOrigin,
            BlockPos segmentWorldOrigin,
            BoundingBox segmentBox,
            int maxFoundationDepth
    ) {
        super(TYPE, segmentIndex, segmentBox);
        this.generateMerchants = true;
        this.templateManager = templateManager;
        this.structureId = structureId;
        this.segmentIndex = segmentIndex;
        this.templateId = templateId;
        this.rotation = rotation;
        this.buildingOrigin = buildingOrigin.immutable();
        this.segmentWorldOrigin = segmentWorldOrigin.immutable();
        this.maxFoundationDepth = Math.clamp(maxFoundationDepth, 0, MAX_ALLOWED_FOUNDATION_DEPTH);
    }

    public GrandCasinoStructurePiece(StructureTemplateManager templateManager, CompoundTag tag) {
        super(TYPE, tag);
        this.generateMerchants = tag.getBoolean("GenerateMerchants");
        this.templateManager = templateManager;
        this.structureId = tag.getString("StructureId");
        this.segmentIndex = tag.getInt("SegmentIndex");
        this.templateId = ResourceLocation.parse(tag.getString("Template"));
        Rotation parsedRot;
        try {
            parsedRot = Rotation.valueOf(tag.getString("Rotation"));
        } catch (IllegalArgumentException ignored) {
            parsedRot = Rotation.NONE;
        }
        this.rotation = parsedRot;
        this.buildingOrigin = new BlockPos(tag.getInt("BX"), tag.getInt("BY"), tag.getInt("BZ"));
        this.segmentWorldOrigin = new BlockPos(tag.getInt("SX"), tag.getInt("SY"), tag.getInt("SZ"));
        this.maxFoundationDepth = Math.clamp(tag.getInt("FoundationDepth"), 0, MAX_ALLOWED_FOUNDATION_DEPTH);
    }

    public String structureId() {
        return structureId;
    }

    public int segmentIndex() {
        return segmentIndex;
    }

    public Rotation pieceRotation() {
        return rotation;
    }

    public BlockPos buildingOrigin() {
        return buildingOrigin;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("StructureId", structureId);
        tag.putInt("SegmentIndex", segmentIndex);
        tag.putString("Template", templateId.toString());
        tag.putString("Rotation", rotation.name());
        tag.putInt("BX", buildingOrigin.getX());
        tag.putInt("BY", buildingOrigin.getY());
        tag.putInt("BZ", buildingOrigin.getZ());
        tag.putInt("SX", segmentWorldOrigin.getX());
        tag.putInt("SY", segmentWorldOrigin.getY());
        tag.putInt("SZ", segmentWorldOrigin.getZ());
        tag.putInt("FoundationDepth", maxFoundationDepth);
        tag.putBoolean("GenerateMerchants", generateMerchants);
    }

    @Override
    public void postProcess(
            WorldGenLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            RandomSource random,
            BoundingBox chunkBox,
            ChunkPos chunkPos,
            BlockPos pivot
    ) {
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        if (spec == null) {
            return;
        }
        if (level.getLevel() != null) {
            String dimId = level.getLevel().dimension().location().toString();
            if (!GrandWorldgenRuntime.profileFor(structureId).allowedDimensions().contains(dimId)) {
                return;
            }
        }
        Optional<StructureTemplate> maybeTemplate = templateManager.get(templateId);
        if (maybeTemplate.isEmpty()) {
            CobbleRoyale.LOGGER.error("Missing Grand worldgen template {} during postProcess in chunk {}",
                    templateId, chunkPos);
            return;
        }

        // Compute exact horizontal intersection of this piece's bounding box and the current chunkBox
        int minX = Math.max(this.boundingBox.minX(), chunkBox.minX());
        int maxX = Math.min(this.boundingBox.maxX(), chunkBox.maxX());
        int minZ = Math.max(this.boundingBox.minZ(), chunkBox.minZ());
        int maxZ = Math.min(this.boundingBox.maxZ(), chunkBox.maxZ());
        if (minX > maxX || minZ > maxZ) {
            return;
        }

        int baseY = buildingOrigin.getY();
        int topY = Math.min(baseY + spec.sizeY() - 1, level.getMaxBuildHeight() - 1);
        int minWorldY = level.getMinBuildHeight();
        GrandStructureCatalog.FloorFootprint footprint = spec.floorFootprint();

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            int rx = x - buildingOrigin.getX();
            for (int z = minZ; z <= maxZ; z++) {
                int rz = z - buildingOrigin.getZ();
                if (!footprint.hasFloorRotated(rx, rz, rotation)) {
                    continue;
                }
                // 1. Clear interior space strictly within the building's floor columns (y >= baseY)
                for (int y = topY; y >= baseY; y--) {
                    cursor.set(x, y, z);
                    BlockState existing = level.getBlockState(cursor);
                    if (!existing.isAir()) {
                        level.setBlock(cursor, AIR, Block.UPDATE_CLIENTS);
                    }
                }
                // 2. Shallow bounded foundation skirt directly below solid floor columns (max 1..5 blocks)
                for (int depth = 1; depth <= maxFoundationDepth; depth++) {
                    int fy = baseY - depth;
                    if (fy < minWorldY) {
                        break;
                    }
                    cursor.set(x, fy, z);
                    BlockState below = level.getBlockState(cursor);
                    if (!below.isAir() && !below.canBeReplaced() && below.getFluidState().isEmpty()) {
                        break;
                    }
                    level.setBlock(cursor, FOUNDATION_BLOCK, Block.UPDATE_CLIENTS);
                }
            }
        }

        // 3. Place the segment template strictly clipped to chunkBox with Mirror.NONE
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .setMirror(Mirror.NONE)
                .setBoundingBox(chunkBox)
                .setIgnoreEntities(false);
        maybeTemplate.get().placeInWorld(
                level, segmentWorldOrigin, segmentWorldOrigin, settings, random, Block.UPDATE_CLIENTS);
        orientDisplayCases(level, spec, chunkBox);
        if (generateMerchants) {
            GrandMerchantStations.placeGenerated(level, spec, buildingOrigin, rotation, boundingBox, chunkBox, templateId);
        }
        GrandWorldgenRuntime.recordPiecePostProcessed();
    }
    private void orientDisplayCases(WorldGenLevel level, GrandStructureCatalog.StructureSpec spec, BoundingBox chunk) {
        if (rotation == Rotation.NONE || !templateId.getPath().startsWith("grand_v3/venue_v2/")) {
            return;
        }
        // Cobblemon 1.8's display-case block lacks a StructureTemplate rotation override.
        for (var exhibit : spec.exhibits()) {
            BlockPos pos = buildingOrigin.offset(spec.rotateOffset(exhibit.localPos(), rotation));
            if (boundingBox.isInside(pos) && chunk.isInside(pos)) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof DisplayCaseBlock) {
                    level.setBlock(pos, state.setValue(HorizontalDirectionalBlock.FACING,
                            rotation.rotate(exhibit.facing())), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

}
