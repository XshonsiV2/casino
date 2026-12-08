package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.game.v3.andarbahar.AndarBaharHandler;
import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.xshonsi.cobbleroyale.game.cards.ScriptedDeck.draws;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class AndarBaharPresentationTest {
    @ParameterizedTest
    @CsvSource({
        "AS, AH, andar, bahar",
        "AD, AS, bahar, andar"
    })
    void showsFourMostRecentCardsOnEachWingIncludingTheMatchingCard(
            String joker, String match, String startingSide, String matchedSide) {
        UUID player = new UUID(0, 1);
        TestSessionContext ctx = new TestSessionContext(draws(
                joker, "2C", "3C", "4C", "5C", "6C", "7C", "8C", "9C", "TC", "JC", "QC", "KC",
                "2D", "3D", "4D", "5D", "6D", "7D", "8D", "9D", "TD", "JD", "QD", match));
        ctx.seat(player, "Alice");
        AndarBaharHandler handler = new AndarBaharHandler();
        handler.onAction(ctx, player, "select_side", matchedSide);
        for (int deal = 2; deal <= 24; deal++) {
            ctx.advanceTicks(4);
            handler.onTick(ctx);
        }

        MinigameProjection projection = handler.project(ctx, player);
        assertEquals(MinigamePhase.SHOWING, projection.phase());
        assertEquals(MinigameSnapshotPayload.MAX_CARDS, projection.publicCards().size());
        assertEquals(matchedSide, projection.publicFields().get("first_visible_side"));
        assertEquals(matchedSide, projection.publicFields().get("matched_side"));
        MinigameSnapshotPayload snapshot = new MinigameSnapshotPayload(
                BlockPos.ZERO, 1L, "andar_bahar", ctx.sessionId().toString(), ctx.roundId().toString(),
                projection.phase(), true, ctx.sessionPoints(player), 1, 4, true,
                projection.publicFields(), projection.privateFields(), projection.publicCards(),
                projection.privateCards(), projection.lines(), projection.controls());
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            MinigameSnapshotPayload.CODEC.encode(buffer, snapshot);
            MinigameSnapshotPayload decoded = MinigameSnapshotPayload.CODEC.decode(buffer);
            GrandLayout.Game game = GrandLayout.Game.ANDAR_BAHAR;
            GrandPresentation presentation = GrandPresentationAdapter.adapt(
                    game, decoded, 0, () -> {}, () -> {}, (action, option) -> {}, null);

            assertEquals(game.tiles(), presentation.tiles().size());
            assertEquals(CardCode.pretty(CardCode.decode(joker)), presentation.tiles().get(2).label().getString());
            List<String> firstWing = List.of("6♦", "8♦", "10♦", "Q♦");
            List<String> secondWing = List.of("7♦", "9♦", "J♦", CardCode.pretty(CardCode.decode(match)));
            assertEquals(firstWing, wingCards(presentation, "andar".equals(startingSide) ? 6 : 11));
            assertEquals(secondWing, wingCards(presentation, "andar".equals(matchedSide) ? 6 : 11));
        } finally {
            buffer.release();
        }
    }

    private static List<String> wingCards(GrandPresentation presentation, int startSlot) {
        return presentation.tiles().subList(startSlot, startSlot + 4).stream()
                .map(tile -> tile.label().getString()).toList();
    }
}
