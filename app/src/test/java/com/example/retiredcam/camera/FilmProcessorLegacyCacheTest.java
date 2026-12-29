package com.example.retiredcam.camera;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class FilmProcessorLegacyCacheTest {

    @Test
    public void startupCleanupRemovesLegacyRawCacheAndTempFilesOnly() throws IOException {
        Path dir = Files.createTempDirectory("retired-cam-legacy-cache");
        Path legacy = dir.resolve("last_raw_frame.jpg");
        Path legacyTemp = dir.resolve("last_raw_frame.jpg.tmp");
        Path unrelated = dir.resolve("unrelated.txt");
        try {
            Files.write(legacy, new byte[]{1, 2, 3});
            Files.write(legacyTemp, new byte[]{4, 5});
            Files.write(unrelated, "keep".getBytes(StandardCharsets.UTF_8));

            FilmProcessor.deleteLegacyCache(dir.toFile());

            assertFalse("Legacy cross-session raw frame must be removed", Files.exists(legacy));
            assertFalse("Legacy temp file must be removed", Files.exists(legacyTemp));
            assertTrue("Unrelated cache data must remain", Files.exists(unrelated));

            // Repeated startup cleanup and a null directory are safe no-ops.
            FilmProcessor.deleteLegacyCache(dir.toFile());
            FilmProcessor.deleteLegacyCache(null);
            assertTrue(Files.exists(unrelated));
        } finally {
            Files.deleteIfExists(legacy);
            Files.deleteIfExists(legacyTemp);
            Files.deleteIfExists(unrelated);
            Files.deleteIfExists(dir);
        }
    }
}
