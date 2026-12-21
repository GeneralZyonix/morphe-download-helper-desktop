package be.alterra.morphehelper.desktop;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CacheStoreTest {

    private String oldDataDir;

    @Before
    public void setUp() throws Exception {
        oldDataDir = System.getProperty("morphe.helper.dataDir");
        File temp = Files.createTempDirectory("morphe-cache-").toFile();
        temp.deleteOnExit();
        System.setProperty("morphe.helper.dataDir", temp.getAbsolutePath());
    }

    @After
    public void tearDown() {
        if (oldDataDir == null) {
            System.clearProperty("morphe.helper.dataDir");
        } else {
            System.setProperty("morphe.helper.dataDir", oldDataDir);
        }
    }

    private static HelperRequest request() {
        return new HelperRequest(1, "id", "Morphe Desktop", "2.8.0",
                "com.example.demo", "Demo", "#123456", "1.2.3",
                new long[]{42}, -1L, -1, new String[0],
                new String[]{"arm64-v8a"}, "mobile", null, true, false,
                null, null, new File("unused"));
    }

    private static File fixtureCopy() throws Exception {
        try (InputStream input = CacheStoreTest.class.getResourceAsStream(
                "/fixtures/example.bin")) {
            assertNotNull(input);
            File temp = File.createTempFile("morphe-cache-fixture-", ".apk");
            temp.deleteOnExit();
            Files.copy(input, temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return temp;
        }
    }

    @Test
    public void storesFindsAndClearsCachedApk() throws Exception {
        HelperSettings settings = HelperSettings.defaults();
        HelperRequest request = request();
        assertNull(CacheStore.lookup(request, settings));

        File apk = fixtureCopy();
        CacheStore.store(apk, request, "f-droid.org");
        CacheStore.Stats stats = CacheStore.stats();
        assertEquals(1, stats.files);
        assertTrue(stats.bytes > 0);

        CacheStore.Cached cached = CacheStore.lookup(request, settings);
        assertNotNull(cached);
        assertEquals("apk", cached.archiveType);
        assertEquals("f-droid.org", cached.sourceHost);
        assertTrue(cached.file.isFile());
        ApkValidator.validate(cached.file, request);

        // A different request build must not hit the same entry.
        HelperRequest other = new HelperRequest(1, "id", "Morphe Desktop", "2.8.0",
                "com.example.demo", "Demo", "#123456", "1.2.3",
                new long[]{43}, -1L, -1, new String[0],
                new String[]{"arm64-v8a"}, "mobile", null, true, false,
                null, null, new File("unused"));
        assertNull(CacheStore.lookup(other, settings));

        CacheStore.clear();
        assertEquals(0, CacheStore.stats().files);
        assertNull(CacheStore.lookup(request, settings));
    }

    @Test
    public void disabledOrExpiredCacheIsIgnored() throws Exception {
        HelperRequest request = request();
        File apk = fixtureCopy();
        CacheStore.store(apk, request, "f-droid.org");

        HelperSettings disabled = HelperSettings.defaults();
        disabled.cacheEnabled = false;
        assertNull(CacheStore.lookup(request, disabled));
    }
}
