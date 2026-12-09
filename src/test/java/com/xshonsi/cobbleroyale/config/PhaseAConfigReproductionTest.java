package com.xshonsi.cobbleroyale.config;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies all 13 Phase A configuration scenarios (A through M) under the Schema 7
 * explicit {@link MinigameFundingPolicy} model without patching {@code minigameWagers}.
 */
final class PhaseAConfigReproductionTest {
    @TempDir
    Path tempDir;

    private record FixtureCase(String label, String resourceName) {}

    private static final List<FixtureCase> CASES = List.of(
            new FixtureCase("A_clean_absent", null),
            new FixtureCase("B_schema5_no_wagers", "case_b_schema5_no_wagers.json"),
            new FixtureCase("C_schema6_no_wagers", "case_c_schema6_no_wagers.json"),
            new FixtureCase("D_schema6_empty_wagers", "case_d_schema6_empty_wagers.json"),
            new FixtureCase("E_schema6_single_id", "case_e_schema6_single_id.json"),
            new FixtureCase("F_schema6_partial_ids", "case_f_schema6_partial_ids.json"),
            new FixtureCase("G_schema6_all_12", "case_g_schema6_all_12.json"),
            new FixtureCase("H_demo_only", "case_h_demo_only.json"),
            new FixtureCase("I_economy_disabled", "case_i_economy_disabled.json"),
            new FixtureCase("J_custom_bounds", "case_j_custom_bounds.json"),
            new FixtureCase("K_omaha_low_round_cap", "case_k_omaha_low_round_cap.json"),
            new FixtureCase("L_grand_suffix_keys", "case_l_grand_suffix_keys.json"),
            new FixtureCase("M1_historical_main_schema4", "case_m1_historical_main_schema4.json"),
            new FixtureCase("M2_historical_v30_schema5", "case_m2_historical_v30_schema5.json"),
            new FixtureCase("M3_historical_v42_schema6_empty", "case_m3_historical_v42_schema6_empty.json")
    );

    private Path materialize(FixtureCase fc) throws IOException {
        Path path = tempDir.resolve(fc.label() + "/cobbleroyale.json");
        if (fc.resourceName() == null) {
            return path;
        }
        Files.createDirectories(path.getParent());
        try (InputStream in = getClass().getResourceAsStream("/config/phase_a/" + fc.resourceName())) {
            assertNotNull(in, "Missing fixture: " + fc.resourceName());
            Files.writeString(path, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        return path;
    }

    @Test
    void verifiesAllThirteenPhaseAConfigFixturesUnderSchemaSevenExplicitPolicy() throws IOException {
        Map<String, CasinoConfig> loaded = new LinkedHashMap<>();
        for (FixtureCase fc : CASES) {
            Path path = materialize(fc);
            if ("L_grand_suffix_keys".equals(fc.label())) {
                assertThrows(RuntimeException.class, () -> CasinoConfig.load(path),
                        "Case L (_grand suffix keys) must fail closed on load");
                continue;
            }
            CasinoConfig cfg = CasinoConfig.load(path);
            assertEquals(CasinoConfig.SCHEMA, cfg.schemaVersion(), fc.label());
            loaded.put(fc.label(), cfg);
            // Reload must be idempotent
            assertEquals(cfg, CasinoConfig.load(path), "Idempotent reload for " + fc.label());
        }

        // A, B, C, G, J, M1, M2 -> DEFAULT_FUNDED with 12/12 funded
        for (String full : List.of("A_clean_absent", "B_schema5_no_wagers", "C_schema6_no_wagers",
                "G_schema6_all_12", "J_custom_bounds", "M1_historical_main_schema4", "M2_historical_v30_schema5")) {
            CasinoConfig cfg = loaded.get(full);
            assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, cfg.minigameFundingPolicy(), full);
            assertEquals(12, countFunded(cfg), full);
        }
        // J custom bounds (250..5000): non-Omaha adapted to 250, Omaha stays 1000
        assertEquals(BigInteger.valueOf(250), loaded.get("J_custom_bounds").minigameWager(MinigameId.COIN_FLIP));
        assertEquals(BigInteger.valueOf(1000), loaded.get("J_custom_bounds").minigameWager(MinigameId.OMAHA));

        // D and M3 (historical V4.2 schema 6 with {}) -> PRESERVED as PRACTICE, never auto-funded
        for (String emptyCase : List.of("D_schema6_empty_wagers", "M3_historical_v42_schema6_empty")) {
            CasinoConfig cfg = loaded.get(emptyCase);
            assertEquals(MinigameFundingPolicy.PRACTICE, cfg.minigameFundingPolicy(), emptyCase);
            assertTrue(cfg.minigameWagers().isEmpty(), emptyCase);
            assertEquals(0, countFunded(cfg), emptyCase);
            for (MinigameId id : MinigameId.values()) {
                assertTrue(cfg.resolveMinigameFunding(id).isExplicitPractice(), emptyCase + ":" + id.id());
            }
        }

        // E (single ID) -> PRESERVED as CUSTOM (1/12 funded, 11 explicitly listed as unfunded)
        CasinoConfig caseE = loaded.get("E_schema6_single_id");
        assertEquals(MinigameFundingPolicy.CUSTOM, caseE.minigameFundingPolicy());
        assertEquals(1, countFunded(caseE));
        assertEquals(BigInteger.valueOf(100), caseE.minigameWager(MinigameId.COIN_FLIP));
        assertEquals(11, caseE.unfundedCustomMinigames().size());
        assertTrue(caseE.resolveMinigameFunding(MinigameId.CRASH).isExplicitPractice());

        // F (partial IDs: 4/12) -> PRESERVED as CUSTOM (4/12 funded, 8 explicitly listed as unfunded)
        CasinoConfig caseF = loaded.get("F_schema6_partial_ids");
        assertEquals(MinigameFundingPolicy.CUSTOM, caseF.minigameFundingPolicy());
        assertEquals(4, countFunded(caseF));
        assertEquals(BigInteger.valueOf(250), caseF.minigameWager(MinigameId.MINES));
        assertEquals(8, caseF.unfundedCustomMinigames().size());

        // H (demoOnlyMode=true) -> explicit practice for all 12 despite DEFAULT_FUNDED wagers
        CasinoConfig caseH = loaded.get("H_demo_only");
        assertTrue(caseH.demoOnlyMode());
        assertEquals(0, countFunded(caseH));
        for (MinigameId id : MinigameId.values()) {
            assertEquals("demo_only_mode", caseH.resolveMinigameFunding(id).diagnosticReason());
        }

        // I (economyEnabled=false) -> DEFAULT_FUNDED wagers intact, economyEnabled=false blocks runtime
        CasinoConfig caseI = loaded.get("I_economy_disabled");
        assertFalse(caseI.economyEnabled());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, caseI.minigameFundingPolicy());
        assertEquals(12, countFunded(caseI));

        // K (maximumRoundTotal=500 < 1000 for Omaha) -> 11/12 funded, Omaha is UNCONFIGURED_WAGER (NEVER silent practice!)
        CasinoConfig caseK = loaded.get("K_omaha_low_round_cap");
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, caseK.minigameFundingPolicy());
        assertEquals(11, countFunded(caseK));
        assertNull(caseK.minigameWager(MinigameId.OMAHA));
        var omahaRes = caseK.resolveMinigameFunding(MinigameId.OMAHA);
        assertEquals(CasinoConfig.MinigameFundingState.UNCONFIGURED_WAGER, omahaRes.state());
        assertFalse(omahaRes.isExplicitPractice());

        // Disabled fallback config (used when Case L fails to load) MUST NOT silently degrade to practice
        CasinoConfig fallback = CasinoConfig.disabledDefaults();
        assertFalse(fallback.economyEnabled());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, fallback.minigameFundingPolicy());
        assertEquals(12, countFunded(fallback));
    }

    private static int countFunded(CasinoConfig cfg) {
        int count = 0;
        for (MinigameId id : MinigameId.values()) {
            if (cfg.resolveMinigameFunding(id).isFunded()) count++;
        }
        return count;
    }
}
