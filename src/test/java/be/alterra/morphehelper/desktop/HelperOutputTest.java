package be.alterra.morphehelper.desktop;

import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HelperOutputTest {

    @Test
    public void writesProgressAndResultAtomically() throws Exception {
        File dir = Files.createTempDirectory("morphe-output-").toFile();
        dir.deleteOnExit();
        HelperOutput output = new HelperOutput(dir);
        output.progress(1024L, 4096L, "Downloading from f-droid.org");
        JSONObject progress = new JSONObject(HelperFiles.readString(
                new File(dir, "progress.json")));
        assertEquals(1024L, progress.getLong("downloadedBytes"));
        assertEquals(4096L, progress.getLong("totalBytes"));
        assertEquals("Downloading from f-droid.org", progress.getString("message"));

        output.result("No matching build", "f-droid.org");
        JSONObject result = new JSONObject(HelperFiles.readString(
                new File(dir, "result.json")));
        assertEquals("No matching build", result.getString("message"));
        assertEquals("f-droid.org", result.getString("source"));
    }

    @Test
    public void truncatesLongMessages() {
        String longMessage = "x".repeat(500);
        assertEquals(300, HelperOutput.cleanMessage(longMessage).length());
        assertEquals(null, HelperOutput.cleanMessage("   "));
        assertTrue(HelperOutput.cleanMessage("hello\nworld").indexOf('\n') < 0);
    }
}
