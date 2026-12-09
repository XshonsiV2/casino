package com.xshonsi.cobbleroyale.release;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Release metadata, official Casinomon Royale 1.0.0 branding, dependency constraint,
 * cleanliness, and dedicated-server client-classload isolation verification.
 */
final class ReleaseMetadataAndVersionTest {
    private static final String EXPECTED_VERSION = "1.0.0";
    private static final String EXPECTED_ARCHIVES_BASE = "casinomon-royale";
    private static final String EXPECTED_MOD_NAME = "Casinomon Royale";
    private static final String EXPECTED_CD_RANGE = ">=2.0.0 <3.0.0";

    @Test
    void gradlePropertiesFabricMetadataAndLangDeclareCasinomonRoyale100() throws IOException {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("gradle.properties"))) {
            props.load(in);
        }
        assertEquals(EXPECTED_VERSION, props.getProperty("mod_version"),
                "gradle.properties mod_version must be " + EXPECTED_VERSION);
        assertEquals(EXPECTED_ARCHIVES_BASE, props.getProperty("archives_base_name"));

        JsonObject modJson = JsonParser.parseString(
                Files.readString(Path.of("src/main/resources/fabric.mod.json"), StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals("cobbleroyale", modJson.get("id").getAsString(),
                "Internal mod id must stay cobbleroyale for world/config/journal compatibility");
        assertEquals(EXPECTED_MOD_NAME, modJson.get("name").getAsString());
        assertEquals("${version}", modJson.get("version").getAsString());
        String description = modJson.get("description").getAsString().toLowerCase(Locale.ROOT);
        assertFalse(description.contains("free points"));
        assertFalse(description.contains("cobble royale"),
                "fabric.mod.json description must not contain legacy brand name");
        JsonObject depends = modJson.getAsJsonObject("depends");
        assertEquals(EXPECTED_CD_RANGE, depends.get("cobbledollars").getAsString(),
                "fabric.mod.json must bound cobbledollars strictly to " + EXPECTED_CD_RANGE);
        assertEquals(">=1.8.0", depends.get("cobblemon").getAsString());
        assertEquals(">=21", depends.get("java").getAsString());

        for (String lang : List.of("en_us", "es_es", "es_mx")) {
            Path langPath = Path.of("src/main/resources/assets/cobbleroyale/lang/" + lang + ".json");
            JsonObject entries = JsonParser.parseString(Files.readString(langPath, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals(EXPECTED_MOD_NAME, entries.get("itemGroup.cobbleroyale.casino").getAsString(),
                    "Creative tab title must be Casinomon Royale in " + lang);
            for (Map.Entry<String, JsonElement> entry : entries.entrySet()) {
                String value = entry.getValue().getAsString().toLowerCase(Locale.ROOT);
                assertFalse(value.contains("cobble royale"),
                        "Legacy brand leaked in " + lang + " key " + entry.getKey() + ": " + entry.getValue());
            }
        }
    }

    @Test
    void compiledServerClassesNeverReferenceClientOnlyPackages() throws IOException {
        Path mainClasses = Path.of("build/classes/java/main/com/xshonsi/cobbleroyale");
        if (!Files.isDirectory(mainClasses)) {
            return;
        }
        List<String> violations = new ArrayList<>();
        try (var walk = Files.walk(mainClasses)) {
            for (Path classFile : walk.filter(p -> p.toString().endsWith(".class")).toList()) {
                String rel = mainClasses.relativize(classFile).toString().replace('\\', '/');
                if (rel.startsWith("client/")) {
                    continue;
                }
                List<String> refs = extractUtf8Constants(Files.readAllBytes(classFile));
                for (String ref : refs) {
                    if (ref.contains("net/minecraft/client/")
                            || ref.contains("com/xshonsi/cobbleroyale/client/")
                            || ref.contains("net/fabricmc/fabric/api/client/")) {
                        violations.add(rel + " -> " + ref);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "Dedicated-server safety violation: common/server classes reference client classes: " + violations);
    }

    @Test
    void releaseJarMetadataEntriesAndServerSafetyPassWhenArtifactPresent() throws IOException {
        String configured = System.getProperty("cobbleroyale.releaseJar");
        Path jarPath = null;
        if (configured != null && !configured.isBlank()) {
            jarPath = Path.of(configured);
            assertTrue(Files.isRegularFile(jarPath), "Specified releaseJar does not exist: " + jarPath);
        } else {
            Path defaultBuild = Path.of("build/libs/" + EXPECTED_ARCHIVES_BASE + "-" + EXPECTED_VERSION + ".jar");
            if (Files.isRegularFile(defaultBuild)) {
                jarPath = defaultBuild;
            }
        }
        if (jarPath == null) {
            return; // Executed explicitly against the built release JAR during release certification
        }

        assertEquals(EXPECTED_ARCHIVES_BASE + "-" + EXPECTED_VERSION + ".jar", jarPath.getFileName().toString());
        try (ZipFile zip = new ZipFile(jarPath.toFile())) {
            ZipEntry modEntry = zip.getEntry("fabric.mod.json");
            assertNotNull(modEntry, "fabric.mod.json missing inside release JAR");
            String modText;
            try (InputStream in = zip.getInputStream(modEntry)) {
                modText = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            JsonObject modJson = JsonParser.parseString(modText).getAsJsonObject();
            assertEquals("cobbleroyale", modJson.get("id").getAsString());
            assertEquals(EXPECTED_MOD_NAME, modJson.get("name").getAsString());
            assertEquals(EXPECTED_VERSION, modJson.get("version").getAsString(),
                    "Built JAR fabric.mod.json version must be " + EXPECTED_VERSION);
            assertEquals(EXPECTED_CD_RANGE, modJson.getAsJsonObject("depends").get("cobbledollars").getAsString());

            List<String> forbiddenEntries = new ArrayList<>();
            List<String> serverClientLeaks = new ArrayList<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory()) {
                    continue;
                }
                String name = e.getName();
                if (name.contains("/qa/") || name.contains("/gametest/") || name.endsWith("GameTest.class")
                        || name.endsWith(".DS_Store") || name.endsWith(".bak") || name.endsWith(".tmp")
                        || name.contains("home/xshonsi")) {
                    forbiddenEntries.add(name);
                }
                if (name.startsWith("com/xshonsi/cobbleroyale/") && name.endsWith(".class")
                        && !name.startsWith("com/xshonsi/cobbleroyale/client/")) {
                    try (InputStream in = zip.getInputStream(e)) {
                        for (String ref : extractUtf8Constants(in.readAllBytes())) {
                            if (ref.contains("net/minecraft/client/")
                                    || ref.contains("com/xshonsi/cobbleroyale/client/")
                                    || ref.contains("net/fabricmc/fabric/api/client/")) {
                                serverClientLeaks.add(name + " -> " + ref);
                            }
                        }
                    }
                }
            }
            assertTrue(forbiddenEntries.isEmpty(), "Forbidden entries in release JAR: " + forbiddenEntries);
            assertTrue(serverClientLeaks.isEmpty(), "Client class references in server classes: " + serverClientLeaks);
        }
    }

    /** Minimal JVM classfile constant-pool UTF-8 extractor (JVMS §4.4) with zero external dependencies. */
    private static List<String> extractUtf8Constants(byte[] bytes) throws IOException {
        List<String> strings = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            int magic = in.readInt();
            if (magic != 0xCAFEBABE) {
                return strings;
            }
            in.readUnsignedShort(); // minor
            in.readUnsignedShort(); // major
            int cpCount = in.readUnsignedShort();
            for (int i = 1; i < cpCount; i++) {
                int tag = in.readUnsignedByte();
                switch (tag) {
                    case 1 -> strings.add(in.readUTF()); // CONSTANT_Utf8
                    case 3, 4, 9, 10, 11, 12, 17, 18 -> in.skipBytes(4);
                    case 5, 6 -> { // Long, Double take 2 slots
                        in.skipBytes(8);
                        i++;
                    }
                    case 7, 8, 16, 19, 20 -> in.skipBytes(2);
                    case 15 -> in.skipBytes(3);
                    default -> throw new IOException("Unsupported constant pool tag " + tag);
                }
            }
        }
        return strings;
    }
}
