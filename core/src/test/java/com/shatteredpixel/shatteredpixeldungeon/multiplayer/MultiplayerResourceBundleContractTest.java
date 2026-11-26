package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards the bilingual UI contract for multiplayer screens and error mapping.
 * This is a source/resource check only; it does not replace rendered UI review.
 */
public class MultiplayerResourceBundleContractTest {

    private static final Pattern PROPERTY_KEY = Pattern.compile("^\\s*([^\\s=:#]+)\\s*[=:]");
    private static final Pattern MESSAGE_LOOKUP = Pattern.compile("Messages\\.get\\(\\\"([^\\\"]+)\\\"\\)");
    private static final Pattern RESOURCE_LITERAL = Pattern.compile(
            "\\\"((?:mode|connection|lan|bt|bluetooth|room|multiplayer|transport|host|internet|join|create)_[a-z0-9_]+)\\\"");

    @Test
    public void englishAndArabicBundlesHaveUniqueMatchingNonEmptyKeys() throws Exception {
        File root = findRepositoryRoot();
        File englishFile = new File(root, "core/src/main/assets/messages/ui/multiplayer.properties");
        File arabicFile = new File(root, "core/src/main/assets/messages/ui/multiplayer_ar.properties");

        Set<String> englishDeclared = readDeclaredKeys(englishFile);
        Set<String> arabicDeclared = readDeclaredKeys(arabicFile);
        Assert.assertFalse("English bundle must declare resource keys", englishDeclared.isEmpty());
        Assert.assertFalse("Arabic bundle must declare resource keys", arabicDeclared.isEmpty());

        Properties english = loadProperties(englishFile);
        Properties arabic = loadProperties(arabicFile);
        Assert.assertEquals("English declarations and parsed values differ", englishDeclared,
                english.stringPropertyNames());
        Assert.assertEquals("Arabic declarations and parsed values differ", arabicDeclared,
                arabic.stringPropertyNames());
        Assert.assertEquals("Arabic bundle must contain every English key", englishDeclared, arabicDeclared);

        assertNoEmptyValues("English", english);
        assertNoEmptyValues("Arabic", arabic);
    }

    @Test
    public void multiplayerUiAndErrorMappingReferenceOnlyLocalizedKeys() throws Exception {
        File root = findRepositoryRoot();
        String[] sources = {
                "core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerSetupScene.java",
                "core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerTransportScene.java",
                "core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/windows/WndMultiplayerLobby.java",
                "core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerErrorMessages.java"
        };
        Set<String> referenced = new HashSet<String>();
        for (String source : sources) {
            String text = new String(Files.readAllBytes(new File(root, source).toPath()), StandardCharsets.UTF_8);
            Matcher lookups = MESSAGE_LOOKUP.matcher(text);
            while (lookups.find()) referenced.add(lookups.group(1));
            // Includes keys returned dynamically by MultiplayerErrorMessages and selected through UI state.
            Matcher literals = RESOURCE_LITERAL.matcher(text);
            while (literals.find()) referenced.add(literals.group(1));
        }

        Assert.assertTrue("Expected a meaningful set of multiplayer resource references", referenced.size() >= 100);
        Properties english = loadProperties(new File(root,
                "core/src/main/assets/messages/ui/multiplayer.properties"));
        Properties arabic = loadProperties(new File(root,
                "core/src/main/assets/messages/ui/multiplayer_ar.properties"));
        Set<String> missingEnglish = new HashSet<String>(referenced);
        missingEnglish.removeAll(english.stringPropertyNames());
        Set<String> missingArabic = new HashSet<String>(referenced);
        missingArabic.removeAll(arabic.stringPropertyNames());

        Assert.assertTrue("Missing English multiplayer resources: " + missingEnglish,
                missingEnglish.isEmpty());
        Assert.assertTrue("Missing Arabic multiplayer resources: " + missingArabic,
                missingArabic.isEmpty());
    }

    private static File findRepositoryRoot() throws IOException {
        File current = new File(System.getProperty("user.dir")).getCanonicalFile();
        while (current != null) {
            if (new File(current, "core/src/main/assets/messages/ui/multiplayer.properties").isFile()) {
                return current;
            }
            current = current.getParentFile();
        }
        throw new IOException("Could not locate repository root from " + System.getProperty("user.dir"));
    }

    private static Set<String> readDeclaredKeys(File file) throws IOException {
        Set<String> keys = new HashSet<String>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(file.toPath()), StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!")) continue;
                Matcher matcher = PROPERTY_KEY.matcher(line);
                Assert.assertTrue("Unrecognized resource declaration at " + file + ":" + lineNumber, matcher.find());
                String key = matcher.group(1);
                Assert.assertTrue("Duplicate resource key '" + key + "' at " + file + ":" + lineNumber,
                        keys.add(key));
            }
        }
        return keys;
    }

    private static Properties loadProperties(File file) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = new FileInputStream(file)) {
            properties.load(input);
        }
        return properties;
    }

    private static void assertNoEmptyValues(String label, Properties properties) {
        for (String key : properties.stringPropertyNames()) {
            String value = properties.getProperty(key);
            Assert.assertNotNull(label + " value is null for " + key, value);
            Assert.assertFalse(label + " value is blank for " + key, value.trim().isEmpty());
        }
    }
}
