package com.xshonsi.cobbleroyale.gametest;

import com.cobblemon.mod.common.CobblemonItemComponents;
import com.cobblemon.mod.common.block.entity.DisplayCaseBlockEntity;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.mc.block.IronTailDisplay;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.world.GrandCasinoStructure;
import com.xshonsi.cobbleroyale.mc.world.GrandCasinoStructurePiece;
import com.xshonsi.cobbleroyale.mc.world.GrandMerchantStations;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardCatalog;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardDelivery;
import com.xshonsi.cobbleroyale.merchant.RoyalePokemonCapsuleItem;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

public final class MerchantPlacementGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE, batch = "venue_north", timeoutTicks = 800)
    public void both_venues_assemble_facing_north(GameTestHelper test) {
        assertRotatedVenues(test, Rotation.NONE, -52);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "venue_east", timeoutTicks = 800)
    public void both_venues_assemble_facing_east(GameTestHelper test) {
        assertRotatedVenues(test, Rotation.CLOCKWISE_90, 12);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "venue_south", timeoutTicks = 800)
    public void both_venues_assemble_facing_south(GameTestHelper test) {
        assertRotatedVenues(test, Rotation.CLOCKWISE_180, 76);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "venue_west", timeoutTicks = 800)
    public void both_venues_assemble_facing_west(GameTestHelper test) {
        assertRotatedVenues(test, Rotation.COUNTERCLOCKWISE_90, 140);
    }

    private record Venue(GrandStructureCatalog.StructureSpec spec, BlockPos origin) {}

    private static void assertRotatedVenues(GameTestHelper test, Rotation rotation, int y) {
        var level = test.getLevel();
        watchVenue(test, y + 16);
        var venues = List.of(
                new Venue(GrandStructureCatalog.byId("grand_royale_palace"), new BlockPos(-48, y, -48)),
                new Venue(GrandStructureCatalog.byId("salon_royale"), new BlockPos(-28, y + 32, -24)));
        for (Venue venue : venues) {
            forceChunks(level, venue.spec(), venue.origin(), rotation, true);
        }
        test.startSequence().thenWaitUntil(() -> awaitMerchantEntityChunks(test, venues, rotation)).thenExecute(() -> {
            try {
                for (Venue venue : venues) {
                    var spec = venue.spec();
                    var origin = venue.origin();
                    placePieces(level, spec, origin, rotation, false);
                    assertStations(test, spec, origin, rotation, spec.merchants().size());
                    for (var station : spec.merchants()) {
                        var pos = origin.offset(spec.rotateOffset(station.localPos(), rotation));
                        var table = level.getBlockState(pos);
                        test.assertTrue(table.is(MerchantRegistry.atelierBlock(station.role()))
                                        && table.getValue(HorizontalDirectionalBlock.FACING) == rotation.rotate(station.facing()),
                                spec.id() + " misplaced station " + station.role() + " in " + rotation);
                    }
                    assertAlreadyPlaced(test, spec, origin, rotation);
                    assertAssemblyParts(test, spec, origin, rotation);
                    assertExhibits(test, spec, origin, rotation);
                    assertIronTailOnFountain(test, spec, origin, rotation);
                }
            } finally {
                for (Venue venue : venues) {
                    stationVillagers(level, venue.spec(), venue.origin(), rotation).forEach(Villager::discard);
                    forceChunks(level, venue.spec(), venue.origin(), rotation, false);
                }
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "venue_commands", timeoutTicks = 800)
    public void registered_place_command_builds_both_venues(GameTestHelper test) {
        var level = test.getLevel();
        watchVenue(test, 210);
        var venues = List.of(
                new Venue(GrandStructureCatalog.byId("grand_royale_palace"), new BlockPos(-48, 198, -48)),
                new Venue(GrandStructureCatalog.byId("salon_royale"), new BlockPos(64, 264, -28)));
        var rotation = Rotation.NONE;
        for (Venue venue : venues) {
            forceChunks(level, venue.spec(), venue.origin(), rotation, true);
        }
        test.startSequence().thenWaitUntil(() -> awaitMerchantEntityChunks(test, venues, rotation)).thenExecute(() -> {
            try {
                var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4);
                var dispatcher = level.getServer().getCommands().getDispatcher();
                for (Venue venue : venues) {
                    var pos = venue.origin();
                    int result = dispatcher.execute("casino admin structure place " + venue.spec().id()
                            + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ(), source);
                    test.assertValueEqual(result, 1, "Registered place command succeeds for " + venue.spec().id());
                    assertExhibits(test, venue.spec(), pos, rotation);
                    assertIronTailOnFountain(test, venue.spec(), pos, rotation);
                }
            } catch (CommandSyntaxException e) {
                throw new IllegalStateException("Unable to execute registered place command: " + e.getMessage(), e);
            }
        }).thenWaitUntil(() -> {
            for (Venue venue : venues) {
                assertStations(test, venue.spec(), venue.origin(), rotation, venue.spec().merchants().size());
            }
        }).thenExecute(() -> {
            for (Venue venue : venues) {
                stationVillagers(level, venue.spec(), venue.origin(), rotation).forEach(Villager::discard);
                forceChunks(level, venue.spec(), venue.origin(), rotation, false);
            }
        }).thenSucceed();
    }

    private static void awaitMerchantEntityChunks(GameTestHelper test, List<Venue> venues, Rotation rotation) {
        for (Venue venue : venues) {
            for (var station : venue.spec().merchants()) {
                var pos = venue.origin().offset(venue.spec().rotateOffset(station.localPos(), rotation));
                test.assertTrue(test.getLevel().areEntitiesLoaded(ChunkPos.asLong(pos)), "Waiting for venue entities");
            }
        }
    }

    private static void assertIronTailOnFountain(GameTestHelper test, GrandStructureCatalog.StructureSpec spec,
                                                  BlockPos origin, Rotation rotation) {
        BlockPos local = spec.id().equals("grand_royale_palace")
                ? new BlockPos(48, 11, 41) : new BlockPos(24, 8, 26);
        BlockPos anchor = origin.offset(spec.rotateOffset(local, rotation));
        var level = test.getLevel();
        var state = level.getBlockState(anchor);
        if (spec.id().equals("salon_royale")) {
            test.assertTrue(!state.is(IronTailDisplay.BLOCK), "Boutique fountain stays unchanged");
            return;
        }
        test.assertTrue(level.getBlockState(anchor.below()).is(Blocks.RED_CONCRETE),
                "Iron Tail stands on the original red Poké Ball crown");
        test.assertTrue(state.is(IronTailDisplay.BLOCK)
                        && state.getValue(HorizontalDirectionalBlock.FACING) == rotation.rotate(Direction.NORTH),
                "Iron Tail sits directly on the rotated fountain and faces the entrance");
        test.assertTrue(level.getBlockEntity(anchor) instanceof IronTailDisplay.DisplayEntity,
                "Installed fountain anchor creates a persistent display entity");
    }

    private static void assertExhibits(GameTestHelper test, GrandStructureCatalog.StructureSpec spec,
                                       BlockPos origin, Rotation rotation) {
        test.assertTrue(!spec.exhibits().isEmpty(), spec.id() + " should have a Pokémon gallery");
        for (var exhibit : spec.exhibits()) {
            var pos = origin.offset(spec.rotateOffset(exhibit.localPos(), rotation));
            var state = test.getLevel().getBlockState(pos);
            var blockEntity = test.getLevel().getBlockEntity(pos);
            test.assertTrue(blockEntity instanceof DisplayCaseBlockEntity
                            && state.getValue(HorizontalDirectionalBlock.FACING) == rotation.rotate(exhibit.facing()),
                    spec.id() + " expected facing on Pokémon case at " + pos);
            var model = ((DisplayCaseBlockEntity) blockEntity).getStack().get(CobblemonItemComponents.POKEMON_ITEM);
            test.assertTrue(model != null && model.getSpecies().equals(exhibit.species()),
                    spec.id() + " missing Pokémon figure " + exhibit.species());
        }
    }

    private static void assertAssemblyParts(GameTestHelper test, GrandStructureCatalog.StructureSpec spec,
                                            BlockPos origin, Rotation rotation) {
        for (var anchor : spec.placements()) {
            var assembly = GrandAssemblyCatalog.byKey(anchor.assemblyKey());
            var block = (AbstractGrandMultiblock) BuiltInRegistries.BLOCK.get(CobbleRoyale.id(assembly.blockId()));
            var facing = rotation.rotate(anchor.facing());
            for (var part : anchor.partOffsets().entrySet()) {
                var pos = origin.offset(spec.rotateOffset(part.getValue(), rotation));
                var state = test.getLevel().getBlockState(pos);
                test.assertTrue(state.is(block) && state.getValue(AbstractGrandMultiblock.FACING) == facing
                                && state.getValue(block.partProperty()).equals(assembly.partByName(part.getKey())),
                        spec.id() + " malformed rotated part " + anchor.label() + "/" + part.getKey() + " at " + pos);
            }
        }
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "merchant_station_retrofit", timeoutTicks = 800)
    public void retrofit_preserves_old_casino_and_skips_a_player_block(GameTestHelper test) {
        var level = test.getLevel();
        watchVenue(test, 232);
        var spec = GrandStructureCatalog.byId("salon_royale");
        var origin = new BlockPos(-24, 232, -28);
        BlockPos cashier = origin.offset(12, 1, 10);
        forceChunks(level, spec, origin, Rotation.NONE, true);
        test.startSequence().thenWaitUntil(() -> {
            for (int x = -2; x <= 1; x++) {
                for (int z = -2; z <= 1; z++) {
                    test.assertTrue(level.areEntitiesLoaded(ChunkPos.asLong(x, z)), "Waiting for saved casino entities");
                }
            }
        }).thenExecute(() -> {
            try {
                placePieces(level, spec, origin, Rotation.NONE, true);
                assertStations(test, spec, origin, Rotation.NONE, 0);
                level.setBlock(cashier, Blocks.DIAMOND_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                var first = GrandMerchantStations.retrofit(level, spec, origin, Rotation.NONE);
                test.assertTrue(first.get(MerchantRole.CASHIER) == GrandMerchantStations.Result.OBSTRUCTED
                        && level.getBlockState(cashier).is(Blocks.DIAMOND_BLOCK), "Retrofitting must preserve the player block");
                test.assertTrue(first.values().stream().filter(result -> result == GrandMerchantStations.Result.PLACED).count() == 7,
                        "Only the cashier should be blocked: " + first);
                assertStations(test, spec, origin, Rotation.NONE, 7);
                level.setBlock(cashier, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                var second = GrandMerchantStations.retrofit(level, spec, origin, Rotation.NONE);
                test.assertTrue(second.get(MerchantRole.CASHIER) == GrandMerchantStations.Result.PLACED
                        && second.values().stream().filter(result -> result == GrandMerchantStations.Result.PRESENT).count() == 7,
                        "Retry must create only the missing station: " + second);
                assertStations(test, spec, origin, Rotation.NONE, 8);
            } finally {
                stationVillagers(level, spec, origin, Rotation.NONE).forEach(Villager::discard);
                forceChunks(level, spec, origin, Rotation.NONE, false);
            }
        }).thenSucceed();
    }

    private static void watchVenue(GameTestHelper test, int y) {
        ServerPlayer observer = test.makeMockServerPlayerInLevel();
        observer.setGameMode(GameType.CREATIVE);
        observer.teleportTo(test.getLevel(), 0.5, y + 35.0, 0.5, 0.0F, 0.0F);
    }

    private static void forceChunks(ServerLevel level, GrandStructureCatalog.StructureSpec spec, BlockPos origin,
                                    Rotation rotation, boolean force) {
        int lastX = origin.getX() + spec.rotatedSizeX(rotation) - 1;
        int lastZ = origin.getZ() + spec.rotatedSizeZ(rotation) - 1;
        for (int x = origin.getX() >> 4; x <= lastX >> 4; x++) {
            for (int z = origin.getZ() >> 4; z <= lastZ >> 4; z++) {
                level.setChunkForced(x, z, force);
            }
        }
    }

    private static void assertAlreadyPlaced(GameTestHelper test, GrandStructureCatalog.StructureSpec spec,
                                            BlockPos origin, Rotation rotation) {
        var repeat = GrandMerchantStations.retrofit(test.getLevel(), spec, origin, rotation);
        test.assertTrue(repeat.size() == 8 && repeat.values().stream()
                .allMatch(result -> result == GrandMerchantStations.Result.PRESENT),
                "Generated stations must be idempotent: " + repeat);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void capsule_and_contract_receipts_follow_purchase_across_players(GameTestHelper test)
            throws ReflectiveOperationException {
        var buyer = test.makeMockServerPlayerInLevel();
        var replay = test.makeMockServerPlayerInLevel();
        buyer.setGameMode(GameType.SURVIVAL);
        replay.setGameMode(GameType.SURVIVAL);
        var eevee = PokemonRewardCatalog.validateDirect("eevee", 15, 20, "boosted");
        for (boolean direct : new boolean[]{true, false}) {
            String operation = UUID.randomUUID().toString();
            var item = direct ? MerchantRegistry.contractItem("eevee") : MerchantRegistry.capsuleItem("common");
            ItemStack paid = RoyalePokemonCapsuleItem.stampReward(item, operation, direct ? "direct" : "common",
                    eevee, false, direct);
            ItemStack staleCopy = paid.copy();
            buyer.setItemInHand(InteractionHand.MAIN_HAND, paid);
            test.assertTrue(item.use(test.getLevel(), buyer, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "First claim must succeed");
            test.assertTrue(buyer.getMainHandItem().isEmpty(), "Claim must consume the original item");
            var uuid = PokemonRewardDelivery.findDeliveredPokemonUuid(buyer, operation).orElseThrow();
            Object storage = com.cobblemon.mod.common.Cobblemon.INSTANCE.getStorage();
            Object party = storage.getClass().getMethod("getParty", ServerPlayer.class)
                    .invoke(storage, buyer);
            Object pokemon = party.getClass().getMethod("get", UUID.class).invoke(party, uuid);
            test.assertValueEqual(party.getClass().getMethod("remove", com.cobblemon.mod.common.pokemon.Pokemon.class)
                    .invoke(party, pokemon), true, "Remove the original reward from native storage");
            test.assertTrue(PokemonRewardDelivery.findDeliveredPokemonUuid(buyer, operation).isEmpty(),
                    "Neither native store may contain the original reward");
            buyer.setItemInHand(InteractionHand.MAIN_HAND, staleCopy.copy());
            test.assertTrue(!item.use(test.getLevel(), buyer, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "Removing the original Pokémon must not clear the paid claim receipt");
            replay.setItemInHand(InteractionHand.MAIN_HAND, staleCopy);
            test.assertTrue(!item.use(test.getLevel(), replay, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "A second player without the first Pokémon cannot claim the same purchase");
            test.assertTrue(PokemonRewardDelivery.findDeliveredPokemonUuid(replay, operation).isEmpty(),
                    "Replay must leave the second player's native storage empty");
        }
        test.succeed();
    }

    private static void assertStations(GameTestHelper test, GrandStructureCatalog.StructureSpec spec,
                                       BlockPos origin, Rotation rotation, int count) {
        var level = test.getLevel();
        var villagers = stationVillagers(level, spec, origin, rotation);
        EnumSet<MerchantRole> roles = EnumSet.noneOf(MerchantRole.class);
        test.assertTrue(villagers.size() == count, spec.id() + " expected " + count + " merchants; got "
                + villagers.stream().map(villager -> MerchantRegistry.roleOf(villager.getVillagerData().getProfession()))
                        .toList());
        for (Villager villager : villagers) {
            var role = MerchantRegistry.roleOf(villager.getVillagerData().getProfession()).orElseThrow();
            test.assertTrue(roles.add(role), "Repeated station for " + role);
            BlockPos pos = BlockPos.containing(villager.getX(), origin.getY() + 1, villager.getZ());
            var table = level.getBlockState(pos);
            test.assertTrue(table.is(MerchantRegistry.atelierBlock(role)), "Wrong Atelier under " + role);
            Direction facing = table.getValue(HorizontalDirectionalBlock.FACING);
            test.assertTrue(Direction.fromYRot(villager.getYRot()) == facing, "Merchant and Atelier face different ways");
            test.assertTrue(level.getBlockState(pos.relative(facing)).isAir(), "Blocked public approach at " + role);
        }
    }

    private static List<Villager> stationVillagers(ServerLevel level, GrandStructureCatalog.StructureSpec spec,
                                                    BlockPos origin, Rotation rotation) {
        BlockPos max = origin.offset(spec.rotatedSizeX(rotation) - 1, spec.sizeY() - 1, spec.rotatedSizeZ(rotation) - 1);
        return level.getEntitiesOfClass(Villager.class, new AABB(origin.getX(), origin.getY(), origin.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1),
                villager -> villager.getTags().contains("cobbleroyale.grand_merchant"));
    }

    private static void placePieces(ServerLevel level, GrandStructureCatalog.StructureSpec spec, BlockPos origin,
                                    Rotation rotation, boolean historical) {
        for (int i = 0; i < spec.segments().size(); i++) {
            var segment = spec.segments().get(i);
            var bounds = GrandCasinoStructure.rotatedSegmentBoundingBox(origin, spec, segment, rotation);
            var template = historical
                    ? ResourceLocation.fromNamespaceAndPath(segment.template().getNamespace(),
                            segment.template().getPath().replace("grand_v3/venue_v2/", "grand_v3/"))
                    : segment.template();
            var piece = new GrandCasinoStructurePiece(level.getStructureManager(), spec.id(), i, template,
                    rotation, origin, origin.offset(spec.segmentOrigin(segment, rotation)), bounds, 0);
            if (historical) {
                var tag = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
                tag.remove("GenerateMerchants");
                piece = new GrandCasinoStructurePiece(level.getStructureManager(), tag);
            }
            for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
                for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) {
                    level.getChunk(x, z);
                    var pos = new ChunkPos(x, z);
                    var clip = new BoundingBox(pos.getMinBlockX(), level.getMinBuildHeight(), pos.getMinBlockZ(),
                            pos.getMaxBlockX(), level.getMaxBuildHeight() - 1, pos.getMaxBlockZ());
                    piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
                            level.getRandom(), clip, pos, origin);
                }
            }
        }
    }
}
