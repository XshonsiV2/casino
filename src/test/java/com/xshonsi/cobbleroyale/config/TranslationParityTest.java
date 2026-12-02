package com.xshonsi.cobbleroyale.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

final class TranslationParityTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("%s");

    @Test
    void allThreeLocalesHaveIdenticalKeysNonEmptyValuesAndMatchingPlaceholders() throws IOException {
        JsonObject enUs = loadLang("en_us");
        JsonObject esEs = loadLang("es_es");
        JsonObject esMx = loadLang("es_mx");

        Set<String> enKeys = enUs.keySet();
        assertEquals(enKeys, esEs.keySet(), "es_es keys must match en_us");
        assertEquals(enKeys, esMx.keySet(), "es_mx keys must match en_us");

        for (Map.Entry<String, JsonElement> entry : enUs.entrySet()) {
            String key = entry.getKey();
            String enVal = entry.getValue().getAsString();
            String esVal = esEs.get(key).getAsString();
            String mxVal = esMx.get(key).getAsString();
            assertFalse(enVal.isBlank(), "Empty en_us value for " + key);
            assertFalse(esVal.isBlank(), "Empty es_es value for " + key);
            assertFalse(mxVal.isBlank(), "Empty es_mx value for " + key);
            int expectedArgs = countPlaceholders(enVal);
            assertEquals(expectedArgs, countPlaceholders(esVal), "Placeholder mismatch in es_es for " + key);
            assertEquals(expectedArgs, countPlaceholders(mxVal), "Placeholder mismatch in es_mx for " + key);
        }
    }

    private static JsonObject loadLang(String code) throws IOException {
        String resource = "/assets/cobbleroyale/lang/" + code + ".json";
        try (InputStream stream = TranslationParityTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, "Missing translation file: " + resource);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static int countPlaceholders(String value) {
        Matcher matcher = PLACEHOLDER.matcher(value);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }
}
