package be.alterra.morphehelper.desktop;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.Locale;

import static org.junit.Assert.assertTrue;

public class DesktopShortcutTest {

    private String oldDesktopDir;
    private String oldJar;
    private String oldDataDir;

    @Before
    public void setUp() throws Exception {
        oldDesktopDir = System.getProperty("morphe.helper.desktopDir");
        oldJar = System.getProperty("morphe.helper.jar");
        oldDataDir = System.getProperty("morphe.helper.dataDir");
        File temp = Files.createTempDirectory("morphe-shortcut-").toFile();
        temp.deleteOnExit();
        System.setProperty("morphe.helper.desktopDir", new File(temp, "desktop").getAbsolutePath());
        System.setProperty("morphe.helper.dataDir", new File(temp, "data").getAbsolutePath());
        File jar = new File(temp, "MorpheDownloadHelperDesktop-v0.2.0.jar");
        Files.write(jar.toPath(), new byte[]{1, 2, 3});
        jar.deleteOnExit();
        System.setProperty("morphe.helper.jar", jar.getAbsolutePath());
    }

    @After
    public void tearDown() {
        restore("morphe.helper.desktopDir", oldDesktopDir);
        restore("morphe.helper.jar", oldJar);
        restore("morphe.helper.dataDir", oldDataDir);
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    @Test
    public void createsPlatformShortcutInDesktopFolder() throws Exception {
        File shortcut = DesktopShortcut.create();
        assertTrue(shortcut.isFile());
        String name = shortcut.getName().toLowerCase(Locale.US);
        String os = System.getProperty("os.name", "").toLowerCase(Locale.US);
        if (os.contains("win")) {
            assertTrue(name.endsWith(".lnk"));
        } else if (os.contains("mac")) {
            assertTrue(name.endsWith(".command"));
        } else {
            assertTrue(name.endsWith(".desktop"));
        }
    }
}
