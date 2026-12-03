package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlock;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.GrandRouletteBlock;
import com.xshonsi.cobbleroyale.mc.block.GrandRoulettePart;
import com.xshonsi.cobbleroyale.service.economy.CobbleDollarsAdapter;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

public final class CasinoWorldTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void placesAndRegistersAllGames(GameTestHelper test) {
        int x = 1;
        for (GameKind kind : GameKind.values()) {
            BlockPos pos = new BlockPos(x++, 1, 1);
            CasinoBlock block = CasinoBlocks.block(kind);
            ResourceLocation id = CobbleRoyale.id(kind.id());
            test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(block), id, "Block registry ID");
            Item item = BuiltInRegistries.ITEM.get(id);
            test.assertTrue(item instanceof BlockItem blockItem && blockItem.getBlock() == block,
                    "Expected placeable item for " + id);

            test.setBlock(pos, block.defaultBlockState().setValue(CasinoBlock.FACING, Direction.SOUTH));
            test.assertBlockPresent(block, pos);
            test.assertBlockProperty(pos, CasinoBlock.FACING, Direction.SOUTH);
            CasinoBlockEntity table = requireTable(test, pos);
            test.assertValueEqual(table.getType(), CasinoBlocks.TABLE_ENTITY, "Block entity type");
            test.assertValueEqual(table.kind(), kind, "Table game");
            test.assertValueEqual(table.visualPhase(), 0, "Initial phase");
            test.assertValueEqual(table.visualResult(), -1, "Initial result");
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void rotatesFurnitureCollisionInsideItsExistingFootprint(GameTestHelper test) {
        BlockPos pos = test.absolutePos(new BlockPos(1, 1, 1));
        CasinoBlock cabinet = CasinoBlocks.block(GameKind.SLOTS);
        // The side next to the lever is asymmetric. Probe it once for each horizontal rotation.
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Vec3 point = switch (facing) {
                case NORTH -> new Vec3(.05, .49, .58);
                case EAST -> new Vec3(.42, .49, .05);
                case SOUTH -> new Vec3(.95, .49, .42);
                case WEST -> new Vec3(.58, .49, .95);
                default -> throw new IllegalStateException("Non-horizontal facing " + facing);
            };
            VoxelShape cabinetShape = cabinet.defaultBlockState().setValue(CasinoBlock.FACING, facing)
                    .getCollisionShape(test.getLevel(), pos);
            test.assertTrue(cabinetShape.toAabbs().stream().anyMatch(box -> box.contains(point)),
                    "The cabinet's lever collision follows " + facing);
            for (boolean american : new boolean[]{false, true}) {
                for (GrandRoulettePart part : GrandRoulettePart.values()) {
                    VoxelShape shape = CasinoBlocks.grandRoulette(american).defaultBlockState()
                            .setValue(GrandRouletteBlock.FACING, facing).setValue(GrandRouletteBlock.PART, part)
                            .getCollisionShape(test.getLevel(), pos);
                    test.assertTrue(!shape.isEmpty(), "Selectable grand-roulette part " + part);
                    var bounds = shape.bounds();
                    test.assertTrue(bounds.minX >= 0 && bounds.maxX <= 1 && bounds.minZ >= 0 && bounds.maxZ <= 1
                                    && bounds.minY >= 0 && bounds.maxY <= 1,
                            "Collision inside part " + part + " facing " + facing);
                    if (part.isStool()) {
                        test.assertTrue(Math.abs(bounds.maxY - 8.5 / 16) < 1e-6, "Cushion height for " + part);
                    }
                }
            }
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void serializesTableVisualStateForClients(GameTestHelper test) {
        BlockPos pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE));
        CasinoBlockEntity table = requireTable(test, pos);
        table.visual(1, 17, 80);
        table.updateRouletteVisual(
                List.of(new CasinoBlockEntity.WorldChip("corner:17-18-20-21", 2, BigInteger.valueOf(10_000_000))),
                List.of(17, 0, 32)
        );
        ClientboundBlockEntityDataPacket packet = table.getUpdatePacket();

        test.assertValueEqual(packet.getPos(), test.absolutePos(pos), "Packet position");
        test.assertValueEqual(packet.getType(), CasinoBlocks.TABLE_ENTITY, "Packet block entity type");

        CasinoBlockEntity clientCopy = new CasinoBlockEntity(packet.getPos(), table.getBlockState());
        clientCopy.loadWithComponents(packet.getTag(), test.getLevel().registryAccess());
        test.assertValueEqual(clientCopy.visualPhase(), 1, "Synchronized phase");
        test.assertValueEqual(clientCopy.visualTicks(), 0, "Synchronized animation clock");
        test.assertValueEqual(clientCopy.visualResult(), 17, "Synchronized result");
        test.assertValueEqual(clientCopy.visualDuration(), 80, "Synchronized duration");
        test.assertValueEqual(clientCopy.rouletteChips().size(), 1, "Synchronized roulette chip count");
        test.assertValueEqual(clientCopy.rouletteChips().getFirst().betId(), "corner:17-18-20-21", "Synchronized chip betId");
        test.assertValueEqual(clientCopy.rouletteHistory(), List.of(17, 0, 32), "Synchronized roulette history");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    @SuppressWarnings("removal")
    public void placesSeatsAndClearsGrandRouletteMultiblock(GameTestHelper test) {
        GrandRouletteBlock euroGrand = CasinoBlocks.grandRoulette(false);
        GrandRouletteBlock amerGrand = CasinoBlocks.grandRoulette(true);
        test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(euroGrand),
                CobbleRoyale.id("european_roulette_grand"), "European grand ID");
        test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(amerGrand),
                CobbleRoyale.id("american_roulette_grand"), "American grand ID");

        BlockPos origin = new BlockPos(6, 1, 3);
        Direction facing = Direction.NORTH;
        test.setBlock(origin, euroGrand.defaultBlockState()
                .setValue(GrandRouletteBlock.FACING, facing)
                .setValue(GrandRouletteBlock.PART, GrandRoulettePart.WHEEL_FL));
        euroGrand.placeMultiblockParts(test.getLevel(), test.absolutePos(origin), facing);

        for (GrandRoulettePart part : GrandRoulettePart.values()) {
            BlockPos partPos = origin.offset(part.offset(facing));
            test.assertBlockPresent(euroGrand, partPos);
            test.assertBlockProperty(partPos, GrandRouletteBlock.PART, part);
            if (part.isController()) {
                CasinoBlockEntity table = requireTable(test, partPos);
                test.assertTrue(table.isGrand(), "Controller reports grand roulette table");
                test.assertValueEqual(table.kind(), GameKind.EUROPEAN_ROULETTE, "Grand table game kind");
            } else {
                test.assertTrue(test.getLevel().getBlockEntity(test.absolutePos(partPos)) == null,
                        "Secondary part " + part + " must not allocate a BlockEntity");
            }
        }

        // Verify right-clicking a stool seats the player on that stool
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        try {
            BlockPos stoolPos = test.absolutePos(origin.offset(GrandRoulettePart.STOOL_3.offset(facing)));
            player.teleportTo(stoolPos.getX() + 0.5, stoolPos.getY() + 0.5, stoolPos.getZ() + 0.5);
            CasinoBlockEntity controller = requireTable(test, origin);
            controller.interact(player, GrandRoulettePart.STOOL_3.seatIndex());
            test.assertTrue(player.isPassenger(), "Interacting with a grand roulette stool seats the player");
            test.assertTrue(Math.abs(player.getVehicle().getX() - (stoolPos.getX() + 0.5)) < 0.1,
                    "Seated player is centered on STOOL_3");
            player.stopRiding();
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }

        // Breaking any part clears the full 5x2 + stools multiblock
        BlockPos secondary = origin.offset(GrandRoulettePart.FELT_B3.offset(facing));
        test.setBlock(secondary, Blocks.AIR);
        for (GrandRoulettePart part : GrandRoulettePart.values()) {
            test.assertBlockPresent(Blocks.AIR, origin.offset(part.offset(facing)));
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void savesNativeBalanceAndWitnessTogether(GameTestHelper test) throws ReflectiveOperationException, IOException {
        MinecraftServer server = test.getLevel().getServer();
        CobbleDollarsAdapter adapter = CobbleDollarsAdapter.link(server);
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        CompoundTag original = player.saveWithoutId(new CompoundTag());
        try {
            BigInteger startingBalance = new BigInteger("21474836490");
            CompoundTag fixture = original.copy();
            fixture.putString("CobbleDollars", startingBalance.toString());
            player.load(fixture);
            test.assertValueEqual(adapter.balance(player), startingBalance, "Fixture native balance");

            PlayerWitness playerWitness = PlayerWitness.class.cast(player);
            test.assertValueEqual(playerWitness.cobbleroyale$getWitness(), PlayerWitness.Witness.NONE, "New player witness");
            PlayerWitness.Witness expectedWitness = new PlayerWitness.Witness(UUID.randomUUID(), 1, false);
            playerWitness.cobbleroyale$setWitness(expectedWitness);
            server.getPlayerList().saveAll();

            Path checkpoint = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
            CompoundTag persisted = NbtIo.readCompressed(checkpoint, NbtAccounter.unlimitedHeap());
            test.assertValueEqual(persisted.getString("CobbleDollars"), startingBalance.toString(), "Saved native balance");
            test.assertValueEqual(PlayerWitness.Witness.read(persisted), expectedWitness, "Saved witness in the same player file");

            ServerPlayer reloaded = new ServerPlayer(server, test.getLevel(), player.getGameProfile(), player.clientInformation());
            test.assertTrue(server.getPlayerList().load(reloaded).isPresent(), "Vanilla reloaded the saved player file");
            test.assertValueEqual(adapter.balance(reloaded), startingBalance, "Reloaded native balance");
            test.assertValueEqual(PlayerWitness.class.cast(reloaded).cobbleroyale$getWitness(), expectedWitness, "Reloaded witness");
        } finally {
            player.load(original);
            server.getPlayerList().remove(player);
        }
        test.succeed();
    }

    private static CasinoBlockEntity requireTable(GameTestHelper test, BlockPos pos) {
        BlockEntity blockEntity = test.getBlockEntity(pos);
        test.assertTrue(blockEntity instanceof CasinoBlockEntity, "Expected casino block entity at " + pos);
        return (CasinoBlockEntity) blockEntity;
    }
}
