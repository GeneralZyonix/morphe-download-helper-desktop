package be.alterra.morphehelper.desktop;

import org.json.JSONObject;
import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RegistrationTest {

    @Test
    public void describeHasNoLaunchAndShowsIdentity() {
        JSONObject json = new JSONObject(Registration.describeJson());
        assertEquals(1, json.getInt("protocolVersion"));
        assertEquals(Registration.ID, json.getString("id"));
        assertEquals(Registration.NAME, json.getString("name"));
        assertEquals(BuildInfo.version(), json.getString("version"));
        assertEquals(Registration.AUTHOR, json.getString("author"));
        assertFalse(json.has("launch"));
        assertTrue(Registration.isValidRegistration(json));
    }

    @Test
    public void registrationIncludesLaunchJar() {
        File jar = new File("build/libs/MorpheDownloadHelperDesktop-v0.2.0.jar");
        JSONObject json = Registration.buildJson(jar, true);
        JSONObject launch = json.getJSONObject("launch");
        assertEquals("jar", launch.getString("type"));
        assertEquals(jar.getAbsolutePath(), launch.getString("path"));
        assertTrue(Registration.isValidRegistration(json));
    }

    @Test
    public void helpersFolderMatchesMorphe() {
        assertTrue(Registration.helpersDirectory().getPath()
                .replace('\\', '/')
                .toLowerCase()
                .endsWith("morphe/download-helpers"));
        assertEquals(Registration.ID + ".json",
                Registration.registrationFile().getName());
    }
}
