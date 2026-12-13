package com.xshonsi.cobbleroyale.qa;

import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.merchant.CapsulePresentation;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardCatalog;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardDelivery;
import com.xshonsi.cobbleroyale.merchant.RoyalePokemonCapsuleItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Development-only visual check with the real item renderer and a disposable Cobblemon save. */
final class CapsuleArtQa {
    private record Fixture(CapsulePresentation tier, String species, boolean shiny) {}

    private static final List<Fixture> FIXTURES = List.of(
            new Fixture(CapsulePresentation.COMMON, "rattata", false),
            new Fixture(CapsulePresentation.UNCOMMON, "alolan_vulpix", true),
            new Fixture(CapsulePresentation.RARE, "onix", false),
            new Fixture(CapsulePresentation.BONUS, "cutiefly", false),
            new Fixture(CapsulePresentation.ULTRARARE, "galarian_weezing", false),
            new Fixture(CapsulePresentation.LEGENDARY, "lugia", false));

    private final Path output;
    private final List<String> results = new ArrayList<>();
    private boolean loaded;
    private int initialTicks;
    private int tierIndex;
    private int frame;
    private volatile int received;
    private volatile RuntimeException failure;

    CapsuleArtQa() {
        this(Path.of(System.getProperty("cobbleroyale.qa.out")));
    }

    CapsuleArtQa(Path output) {
        this.output = output;
    }

    void startInQaWorld() {
        loaded = true;
        initialize();
    }

    void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (failure != null) {
            throw failure;
        }
        if (!loaded && client.screen instanceof TitleScreen) {
            loaded = true;
            client.options.guiScale().set(Integer.getInteger("cobbleroyale.qa.scale", 2));
            client.options.renderDistance().set(4);
            client.getWindow().setWindowed(Integer.getInteger("cobbleroyale.qa.width", 1280),
                    Integer.getInteger("cobbleroyale.qa.height", 720));
            String name = "Capsule Art QA " + System.currentTimeMillis();
            client.createWorldOpenFlows().createFreshLevel(name,
                    new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                            new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(656443L, false, false),
                    registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                            .value().createWorldDimensions(), client.screen);
        }
        if (client.player == null || client.level == null || client.getSingleplayerServer() == null) {
            return;
        }
        if (initialTicks < 32) {
            if (++initialTicks == 20) {
                client.setScreen(new Gallery());
            } else if (initialTicks == 31) {
                capture(client, "inventory-context.png");
                client.setScreen(null);
            }
            return;
        }

        if (tierIndex >= FIXTURES.size()) {
            return;
        }

        Fixture fixture = FIXTURES.get(tierIndex);
        if (++frame == 1) {
            sendToServer(client, fixture, false);
        } else if (frame == 10) {
            capture(client, fixture.tier().poolId() + "-hand.png");
            sendToServer(client, fixture, true);
        } else if (frame == 20) {
            capture(client, fixture.tier().poolId() + "-opening.png");
        } else if (frame == 35) {
            capture(client, fixture.tier().poolId() + "-reveal.png");
        } else if (frame == 58) {
            if (received != tierIndex + 1) {
                throw new IllegalStateException("No native delivery recorded for " + fixture.tier());
            }
            results.add(fixture.tier().poolId() + "," + fixture.species() + "," + fixture.shiny() + ",1");
            frame = 0;
            if (++tierIndex == FIXTURES.size()) {
                writeSummary();
                client.stop();
            }
        }
    }

    private void sendToServer(Minecraft client, Fixture fixture, boolean open) {
        var server = client.getSingleplayerServer();
        UUID playerId = client.player.getUUID();
        server.execute(() -> {
            try {
                var player = server.getPlayerList().getPlayer(playerId);
                var item = MerchantRegistry.capsuleItem(fixture.tier().poolId());
                if (!open) {
                    var reward = PokemonRewardCatalog.validateDirect(fixture.species(), 20, 15, "default");
                    if (!reward.valid()) {
                        throw new IllegalArgumentException("Invalid visual QA fixture: " + reward.rejectionReason());
                    }
                    var stack = RoyalePokemonCapsuleItem.stampReward(item, UUID.randomUUID().toString(),
                            fixture.tier().poolId(), reward, fixture.shiny(), false);
                    player.getInventory().selected = 0;
                    player.getInventory().setItem(0, stack);
                    player.containerMenu.broadcastChanges();
                } else {
                    int before = PokemonRewardDelivery.partyOccupiedCount(player);
                    item.use(player.level(), player, InteractionHand.MAIN_HAND);
                    if (PokemonRewardDelivery.partyOccupiedCount(player) != before + 1
                            || !player.getMainHandItem().isEmpty()) {
                        throw new IllegalStateException("Capsule claim did not deliver one party Pokémon and consume its item");
                    }
                    received++;
                }
            } catch (RuntimeException error) {
                failure = error;
            }
        });
    }

    private void capture(Minecraft client, String filename) {
        try {
            Files.createDirectories(output);
            try (NativeImage shot = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
                shot.writeToFile(output.resolve(filename));
            }
        } catch (IOException error) {
            throw new IllegalStateException("Could not capture capsule QA " + filename, error);
        }
    }

    private void writeSummary() {
        try {
            Files.write(output.resolve("claims.csv"),
                    ("rareza,especie,variocolor,recibidos\n" + String.join("\n", results) + "\n")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new IllegalStateException("Could not record capsule claim verification", error);
        }
    }

    private static final class Gallery extends Screen {
        private Gallery() {
            super(Component.literal("Capsule Art QA"));
        }

        @Override
        public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            gui.fillGradient(0, 0, width, height, 0xff25182d, 0xff110c1b);
            gui.drawCenteredString(font, getTitle(), width/2, 15, 0xfff9dfa6);
            int cellWidth = Math.min(118, (width - 24) / 3);
            int firstX = (width - cellWidth * 3) / 2;
            int cellHeight = Math.min(100, (height - 40) / 2);
            for (int i = 0; i < FIXTURES.size(); i++) {
                var tier = FIXTURES.get(i).tier();
                int x = firstX + i%3*cellWidth;
                int y = 34 + i/3*cellHeight;
                gui.fill(x+3, y, x+cellWidth-3, y+cellHeight-3, 0xff000000 | tier.color());
                gui.fill(x+4, y+1, x+cellWidth-4, y+cellHeight-4, 0xff21192b);
                var pose = gui.pose();
                pose.pushPose();
                pose.translate(x+cellWidth/2.0f, y+cellHeight/2.0f-7, 0);
                pose.scale(3.25f, 3.25f, 1f);
                gui.renderFakeItem(new ItemStack(MerchantRegistry.capsuleItem(tier.poolId())), -8, -8);
                pose.popPose();
                var label = Component.translatable("item.cobbleroyale.royale_capsule_" + tier.poolId());
                var lines = font.split(label, cellWidth - 12);
                int offset = y + cellHeight - 16 - 9 * (lines.size() - 1);
                for (var line : lines) {
                    gui.drawString(font, line, x + (cellWidth - font.width(line)) / 2, offset, 0xffecd6aa, false);
                    offset += 9;
                }
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
