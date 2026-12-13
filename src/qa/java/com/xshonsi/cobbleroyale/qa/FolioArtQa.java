package com.xshonsi.cobbleroyale.qa;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Development-only inspection of the actual baked Java contract item models. */
final class FolioArtQa {
    private static final List<String> FOLIOS = List.of("royale_species_contract", "royale_contract_eevee",
            "royale_contract_scyther", "royale_contract_dratini", "royale_contract_rotom",
            "royale_contract_ditto", "royale_contract_porygon");

    private final Path output = Path.of(System.getProperty("cobbleroyale.qa.out"));
    private boolean opened;

    void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (!opened && client.screen instanceof TitleScreen) {
            opened = true;
            client.getWindow().setWindowed(Integer.getInteger("cobbleroyale.qa.width", 1280),
                    Integer.getInteger("cobbleroyale.qa.height", 720));
            client.options.guiScale().set(Integer.getInteger("cobbleroyale.qa.scale", 2));
            openGallery(client, output, client::stop);
        }
    }

    static void openGallery(Minecraft client, Path output, Runnable complete) {
        client.setScreen(new Gallery(output, complete));
    }

    private static final class Gallery extends Screen {
        private final List<ItemStack> items = FOLIOS.stream().map(key -> {
            var id = ResourceLocation.fromNamespaceAndPath("cobbleroyale", key);
            return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
        }).toList();

        private final Path output;
        private final Runnable complete;
        private int renderedFrames;

        private Gallery(Path output, Runnable complete) {
            super(Component.literal("Royale Contract Model QA"));
            this.output = output;
            this.complete = complete;
        }

        @Override
        public void render(GuiGraphics gui, int mouseX, int mouseY, float delta) {
            gui.fillGradient(0, 0, width, height, 0xff23192f, 0xff110b1a);
            gui.drawCenteredString(font, getTitle(), width / 2, 17, 0xfff1d9ab);
            final int columns = 4;
            final int cellWidth = Math.min(130, (width - 20) / columns);
            final int cellHeight = Math.min(125, (height - 40) / 2);
            final int first = (width - columns * cellWidth) / 2;
            for (int i = 0; i < items.size(); i++) {
                int x = first + i % columns * cellWidth;
                int y = 37 + i / columns * cellHeight;
                gui.fill(x + 3, y, x + cellWidth - 3, y + cellHeight - 4, 0xff947648);
                gui.fill(x + 4, y + 1, x + cellWidth - 4, y + cellHeight - 5, 0xff251e31);
                var item = items.get(i);
                var pose = gui.pose();
                pose.pushPose();
                pose.translate(x + cellWidth / 2.0f, y + cellHeight / 2.0f - 9, 0);
                pose.scale(4.2f, 4.2f, 1f);
                gui.renderFakeItem(item, -8, -8);
                pose.popPose();
                var lines = font.split(item.getHoverName(), cellWidth - 14);
                int textY = y + cellHeight - 16 - 9 * (lines.size() - 1);
                for (var line : lines) {
                    gui.drawString(font, line, x + (cellWidth - font.width(line)) / 2, textY, 0xfff1d9ab, false);
                    textY += 9;
                }
            }
            if (++renderedFrames == 15) {
                gui.flush();
                try {
                    Files.createDirectories(output);
                    try (NativeImage image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
                        image.writeToFile(output.resolve("folios.png"));
                    }
                    complete.run();
                } catch (IOException error) {
                    throw new IllegalStateException("Could not capture the folio model gallery", error);
                }
            }
        }
    }
}
