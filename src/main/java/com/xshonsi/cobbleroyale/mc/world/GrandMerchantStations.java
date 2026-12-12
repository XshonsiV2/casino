package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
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
    private static final Map<String, List<Station>> LEGACY_STATIONS = Map.of(
            "grand_royale_palace", List.of(
                    new Station(CASHIER, 44, 14, Direction.NORTH, "calcite"),
                    new Station(CHIP_DEALER, 66, 30, Direction.WEST, "gold_block"),
                    new Station(BANKER, 16, 17, Direction.EAST, "red_terracotta"),
                    new Station(PRIZE_DEALER, 74, 14, Direction.SOUTH, "red_terracotta"),
                    new Station(TM_INSTRUCTOR, 76, 16, Direction.WEST, "red_terracotta"),
                    new Station(BATTLE_GEAR, 74, 52, Direction.SOUTH, "cyan_terracotta"),
                    new Station(SNACKMASTER, 44, 66, Direction.EAST, "spruce_planks"),
                    new Station(MR_LUCKY, 86, 65, Direction.WEST, "red_terracotta")),
            "salon_royale", List.of(
                    new Station(CASHIER, 12, 10, Direction.NORTH, "calcite"),
                    new Station(CHIP_DEALER, 38, 17, Direction.SOUTH, "polished_deepslate"),
                    new Station(BANKER, 9, 16, Direction.EAST, "polished_deepslate"),
                    new Station(PRIZE_DEALER, 41, 13, Direction.WEST, "red_terracotta"),
                    new Station(TM_INSTRUCTOR, 31, 15, Direction.EAST, "gold_block"),
                    new Station(BATTLE_GEAR, 35, 35, Direction.NORTH, "cyan_terracotta"),
                    new Station(SNACKMASTER, 23, 43, Direction.NORTH, "spruce_planks"),
                    new Station(MR_LUCKY, 41, 43, Direction.WEST, "polished_deepslate")));

    private static final Map<String, List<BlockPos>> LEGACY_RECEPTIONS = Map.of(
            "grand_royale_palace", List.of(new BlockPos(45, 1, 18), new BlockPos(50, 1, 18)),
            "salon_royale", List.of(new BlockPos(10, 1, 11)));

    public record Station(MerchantRole role, BlockPos localPos, Direction facing, ResourceLocation floor) {
        Station(MerchantRole role, int x, int z, Direction facing, String vanillaFloor) {
            this(role, new BlockPos(x, 1, z), facing, ResourceLocation.withDefaultNamespace(vanillaFloor));
        }
    }

    public enum Result { PLACED, PRESENT, OBSTRUCTED, UNLOADED }

    private GrandMerchantStations() {}

    static void placeGenerated(ServerLevelAccessor level, GrandStructureCatalog.StructureSpec spec, BlockPos origin,
                               Rotation rotation, BoundingBox segment, BoundingBox chunk, ResourceLocation template) {
        boolean legacy = template.getPath().startsWith("grand_v3/" + spec.id() + "/");
        List<Station> stations = legacy ? LEGACY_STATIONS.get(spec.id()) : spec.merchants();
        for (Station station : stations) {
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
        if (hasCurrentReception(level, spec, origin, rotation)) {
            return install(level, spec, origin, rotation, spec.merchants(), true);
        }
        Block reception = BuiltInRegistries.BLOCK.get(CobbleRoyale.id("royale_reception"));
        for (BlockPos local : LEGACY_RECEPTIONS.getOrDefault(spec.id(), List.of())) {
            BlockPos pos = origin.offset(spec.rotateOffset(local, rotation));
            if (matchesReception(level, reception, pos, rotation.rotate(Direction.NORTH))) {
                return install(level, spec, origin, rotation, LEGACY_STATIONS.get(spec.id()), true);
            }
        }
        return Map.of();
    }

    static Map<MerchantRole, Result> placeNew(ServerLevel level, GrandStructureCatalog.StructureSpec spec, BlockPos origin) {
        return install(level, spec, origin, Rotation.NONE, spec.merchants(), false);
    }

    private static boolean hasCurrentReception(ServerLevel level, GrandStructureCatalog.StructureSpec spec,
                                               BlockPos origin, Rotation rotation) {
        Block reception = BuiltInRegistries.BLOCK.get(CobbleRoyale.id("royale_reception"));
        return spec.placements().stream()
                .filter(anchor -> anchor.assemblyKey().equals("royale_reception") && anchor.label().startsWith("lobby/"))
                .anyMatch(anchor -> matchesReception(level, reception,
                        origin.offset(spec.rotateOffset(anchor.rootOffset(), rotation)), rotation.rotate(anchor.facing())));
    }

    private static boolean matchesReception(ServerLevel level, Block reception, BlockPos pos, Direction facing) {
        if (!level.hasChunkAt(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.is(reception) && state.getValue(HorizontalDirectionalBlock.FACING) == facing;
    }

    private static Map<MerchantRole, Result> install(ServerLevel level, GrandStructureCatalog.StructureSpec spec,
                                                     BlockPos origin, Rotation rotation, List<Station> stations,
                                                     boolean checkSavedEntities) {
        Map<MerchantRole, Result> results = new EnumMap<>(MerchantRole.class);
        for (Station station : stations) {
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
        for (Station station : spec.merchants()) {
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
        if (!(previous.isAir() || previous.equals(atelier)) || !BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos.below()).getBlock()).equals(station.floor())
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
