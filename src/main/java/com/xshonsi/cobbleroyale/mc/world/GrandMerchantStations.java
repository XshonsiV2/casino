package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.merchant.MerchantRole.*;

/** The installed Atelier and villager share one template-local column. */
public final class GrandMerchantStations {
    private static final String STATION_TAG = "cobbleroyale.grand_merchant";
    private static final Map<String, List<Station>> STATIONS = Map.of(
            "grand_royale_palace", List.of(
                    new Station(CASHIER, 44, 14, Direction.NORTH, Blocks.CALCITE),
                    new Station(CHIP_DEALER, 66, 30, Direction.WEST, Blocks.GOLD_BLOCK),
                    new Station(BANKER, 16, 17, Direction.EAST, Blocks.RED_TERRACOTTA),
                    new Station(PRIZE_DEALER, 74, 14, Direction.SOUTH, Blocks.RED_TERRACOTTA),
                    new Station(TM_INSTRUCTOR, 76, 16, Direction.WEST, Blocks.RED_TERRACOTTA),
                    new Station(BATTLE_GEAR, 74, 52, Direction.SOUTH, Blocks.CYAN_TERRACOTTA),
                    new Station(SNACKMASTER, 44, 66, Direction.EAST, Blocks.SPRUCE_PLANKS),
                    new Station(MR_LUCKY, 86, 65, Direction.WEST, Blocks.RED_TERRACOTTA)),
            "salon_royale", List.of(
                    new Station(CASHIER, 12, 10, Direction.NORTH, Blocks.CALCITE),
                    new Station(CHIP_DEALER, 38, 17, Direction.SOUTH, Blocks.POLISHED_DEEPSLATE),
                    new Station(BANKER, 9, 16, Direction.EAST, Blocks.POLISHED_DEEPSLATE),
                    new Station(PRIZE_DEALER, 41, 13, Direction.WEST, Blocks.RED_TERRACOTTA),
                    new Station(TM_INSTRUCTOR, 31, 15, Direction.EAST, Blocks.GOLD_BLOCK),
                    new Station(BATTLE_GEAR, 35, 35, Direction.NORTH, Blocks.CYAN_TERRACOTTA),
                    new Station(SNACKMASTER, 23, 43, Direction.NORTH, Blocks.SPRUCE_PLANKS),
                    new Station(MR_LUCKY, 41, 43, Direction.WEST, Blocks.POLISHED_DEEPSLATE)));

    record Station(MerchantRole role, int x, int z, Direction facing, Block floor) {
        BlockPos localPos() {
            return new BlockPos(x, 1, z);
        }
    }

    public enum Result { PLACED, PRESENT, OBSTRUCTED, UNLOADED }

    private GrandMerchantStations() {}

    static void placeGenerated(ServerLevelAccessor level, GrandStructureCatalog.StructureSpec spec, BlockPos origin,
                               Rotation rotation, BoundingBox segment, BoundingBox chunk) {
        for (Station station : STATIONS.getOrDefault(spec.id(), List.of())) {
            BlockPos pos = origin.offset(spec.rotateOffset(station.localPos(), rotation));
            if (segment.isInside(pos) && chunk.isInside(pos)) {
                Result result = place(level, station, pos, rotation.rotate(station.facing()), stationId(level, spec, origin, station));
                if (result == Result.OBSTRUCTED) {
                    CobbleRoyale.LOGGER.warn("Could not generate {} station in {} at {}", station.role(), spec.id(), pos);
                }
            }
        }
    }

    public static Map<MerchantRole, Result> retrofit(ServerLevel level, GrandStructureCatalog.StructureSpec spec,
                                                     BlockPos origin, Rotation rotation) {
        return install(level, spec, origin, rotation, true);
    }

    static Map<MerchantRole, Result> placeNew(ServerLevel level, GrandStructureCatalog.StructureSpec spec, BlockPos origin) {
        return install(level, spec, origin, Rotation.NONE, false);
    }

    private static Map<MerchantRole, Result> install(ServerLevel level, GrandStructureCatalog.StructureSpec spec,
                                                     BlockPos origin, Rotation rotation, boolean checkSavedEntities) {
        Map<MerchantRole, Result> results = new EnumMap<>(MerchantRole.class);
        // The original reception furniture identifies the chosen building and rotation.
        boolean recognised = spec.placements().stream().filter(anchor -> anchor.assemblyKey().equals("royale_reception"))
                .map(anchor -> origin.offset(spec.rotateOffset(anchor.rootOffset(), rotation)))
                .anyMatch(pos -> level.hasChunkAt(pos)
                        && level.getBlockState(pos).is(BuiltInRegistries.BLOCK
                                .get(CobbleRoyale.id("royale_reception"))));
        if (!recognised) {
            return results;
        }
        for (Station station : STATIONS.getOrDefault(spec.id(), List.of())) {
            BlockPos pos = origin.offset(spec.rotateOffset(station.localPos(), rotation));
            Direction facing = rotation.rotate(station.facing());
            BlockPos approach = pos.relative(facing);
            if (!level.hasChunkAt(pos) || !level.hasChunkAt(approach)
                    || (checkSavedEntities && !level.areEntitiesLoaded(ChunkPos.asLong(pos)))) {
                results.put(station.role(), Result.UNLOADED);
            } else if (!level.getBlockState(approach).isAir() || !level.getBlockState(approach.above()).isAir()
                    || !level.getBlockState(approach.below()).isFaceSturdy(level, approach.below(), Direction.UP)) {
                results.put(station.role(), Result.OBSTRUCTED);
            } else {
                results.put(station.role(), place(level, station, pos, facing, stationId(level, spec, origin, station)));
            }
        }
        return results;
    }

    static void removePlaced(ServerLevel level, GrandStructureCatalog.StructureSpec spec, BlockPos origin) {
        for (Station station : STATIONS.getOrDefault(spec.id(), List.of())) {
            Entity entity = level.getEntity(stationId(level, spec, origin, station));
            if (entity instanceof Villager villager && villager.getTags().contains(STATION_TAG)) {
                villager.discard();
            }
        }
    }

    private static UUID stationId(ServerLevelAccessor level, GrandStructureCatalog.StructureSpec spec,
                                  BlockPos origin, Station station) {
        String key = "cobbleroyale:grand_merchant:" + level.getLevel().dimension().location()
                + ":" + spec.id() + ":" + origin.asLong() + ":" + station.role().key();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static Result place(ServerLevelAccessor level, Station station, BlockPos pos, Direction facing, UUID id) {
        BlockState previous = level.getBlockState(pos);
        BlockState atelier = MerchantRegistry.atelierBlock(station.role()).defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, facing);
        Entity existing = level instanceof ServerLevel server ? server.getEntity(id) : null;
        if (existing != null && (!(existing instanceof Villager villager)
                || !villager.getTags().contains(STATION_TAG) || villager.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) > 0.25)) {
            return Result.OBSTRUCTED;
        }
        if (!(previous.isAir() || previous.equals(atelier)) || !level.getBlockState(pos.below()).is(station.floor())
                || !level.getBlockState(pos.above()).isAir() || !level.getBlockState(pos.above(2)).isAir()) {
            return Result.OBSTRUCTED;
        }
        if (existing != null && previous.equals(atelier)) {
            return Result.PRESENT;
        }

        Villager merchant = EntityType.VILLAGER.create(level.getLevel());
        if (merchant == null) {
            return Result.OBSTRUCTED;
        }
        float yaw = facing.toYRot();
        merchant.setUUID(id);
        merchant.moveTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, yaw, 0);
        merchant.setYHeadRot(yaw);
        merchant.setYBodyRot(yaw);
        merchant.setVillagerData(merchant.getVillagerData().setProfession(MerchantRegistry.profession(station.role())).setLevel(2));
        merchant.setCustomName(Component.translatable(station.role().villagerTranslationKey()));
        merchant.setPersistenceRequired();
        merchant.setNoAi(true);
        merchant.setInvulnerable(true);
        merchant.addTag(STATION_TAG);

        if (existing == null && level instanceof ServerLevel server
                && !server.getEntities(merchant, merchant.getBoundingBox()).isEmpty()) {
            return Result.OBSTRUCTED;
        }
        if (previous.isAir() && !level.setBlock(pos, atelier, Block.UPDATE_CLIENTS)) {
            return Result.OBSTRUCTED;
        }
        if (existing == null && !level.addFreshEntity(merchant)) {
            if (previous.isAir()) {
                level.setBlock(pos, previous, Block.UPDATE_CLIENTS);
            }
            return Result.OBSTRUCTED;
        }
        return Result.PLACED;
    }
}
