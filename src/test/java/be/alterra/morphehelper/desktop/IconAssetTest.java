package be.alterra.morphehelper.desktop;

import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class IconAssetTest {

    @Test
    public void pngIconHasTransparentCornersAndOpaqueCenter() throws Exception {
        try (InputStream input = IconAssetTest.class.getResourceAsStream("/icon.png")) {
            assertNotNull("icon.png is missing", input);
            BufferedImage image = ImageIO.read(input);
            assertNotNull(image);
            assertEquals(512, image.getWidth());
            assertEquals(512, image.getHeight());
            assertEquals("top-left corner should be transparent",
                    0, image.getRGB(0, 0) >>> 24);
            assertEquals("top-right corner should be transparent",
                    0, image.getRGB(511, 0) >>> 24);
            assertEquals("bottom-left corner should be transparent",
                    0, image.getRGB(0, 511) >>> 24);
            assertEquals("bottom-right corner should be transparent",
                    0, image.getRGB(511, 511) >>> 24);
            assertEquals("center should stay opaque",
                    255, image.getRGB(256, 256) >>> 24);
        }
    }

    @Test
    public void icoIconContainsMultipleSizes() throws Exception {
        byte[] data;
        try (InputStream input = IconAssetTest.class.getResourceAsStream("/icon.ico")) {
            assertNotNull("icon.ico is missing", input);
            data = input.readAllBytes();
        }
        assertTrue("ICO header is truncated", data.length > 6);
        assertEquals("ICO reserved field", 0, data[0] & 0xff);
        assertEquals("ICO type should be icon", 1, data[2] & 0xff);
        int frames = (data[4] & 0xff) | ((data[5] & 0xff) << 8);
        assertTrue("ICO should include multiple sizes", frames >= 5);
    }
}
