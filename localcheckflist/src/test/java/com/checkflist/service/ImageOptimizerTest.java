package com.checkflist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.checkflist.service.ImageOptimizer.OptimizationResult;
import com.checkflist.service.ImageOptimizer.TargetKind;

/**
 * Unit tests for {@link ImageOptimizer} covering resizing, transparency
 * handling, anti-bloat retention, and safe fallback for unsupported formats.
 */
class ImageOptimizerTest {

    @Test
    void optimizesLargePngCoverToMax900JpegFlatteningAlpha() throws IOException {
        byte[] input = createSolidImage(1400, 2100, BufferedImage.TYPE_INT_ARGB, new Color(40, 100, 200, 128), "png");

        OptimizationResult result = ImageOptimizer.optimize(input, ".png", TargetKind.COVER);

        assertTrue(result.optimized());
        assertEquals(".jpg", result.extension());
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.bytes()));
        assertNotNull(decoded);
        assertEquals(900, Math.max(decoded.getWidth(), decoded.getHeight()));
        assertEquals(600, decoded.getWidth());
        assertEquals(900, decoded.getHeight());
        assertFalse(decoded.getColorModel().hasAlpha());
    }

    @Test
    void opaquePlatformIconConvertsToResizedJpeg() throws IOException {
        byte[] input = createSolidImage(512, 512, BufferedImage.TYPE_INT_ARGB, new Color(25, 25, 30, 255), "png");

        OptimizationResult result = ImageOptimizer.optimize(input, ".png", TargetKind.PLATFORM_ICON);

        assertTrue(result.optimized());
        assertEquals(".jpg", result.extension());
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.bytes()));
        assertNotNull(decoded);
        assertEquals(256, decoded.getWidth());
        assertEquals(256, decoded.getHeight());
    }

    @Test
    void transparentPlatformIconPreservesPngAlphaAndResizesTo256() throws IOException {
        BufferedImage image = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(220, 50, 50, 255));
        g.fillOval(64, 64, 384, 384);
        g.dispose();
        byte[] input = encode(image, "png");

        OptimizationResult result = ImageOptimizer.optimize(input, ".png", TargetKind.PLATFORM_ICON);

        assertTrue(result.optimized());
        assertEquals(".png", result.extension());
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.bytes()));
        assertNotNull(decoded);
        assertEquals(256, decoded.getWidth());
        assertEquals(256, decoded.getHeight());
        assertTrue(ImageOptimizer.hasRealTransparency(decoded));
    }

    @Test
    void shouldKeepOriginalWhenStandardImageNotResizedAndNotSmaller() {
        assertTrue(ImageOptimizer.shouldKeepOriginal(".jpg", false, 1000, 1200));
        assertTrue(ImageOptimizer.shouldKeepOriginal(".jpeg", false, 1000, 1000));
        assertTrue(ImageOptimizer.shouldKeepOriginal(".png", false, 1000, 1500));
        assertFalse(ImageOptimizer.shouldKeepOriginal(".png", false, 1000, 800));
        assertFalse(ImageOptimizer.shouldKeepOriginal(".png", true, 1000, 1500));
        assertFalse(ImageOptimizer.shouldKeepOriginal(".webp", false, 1000, 1500));
    }

    @Test
    void keepsNonDecodableBytesUntouched() {
        byte[] raw = "not-a-real-webp".getBytes();
        OptimizationResult result = ImageOptimizer.optimize(raw, ".webp", TargetKind.COVER);

        assertFalse(result.optimized());
        assertEquals(".webp", result.extension());
        assertEquals(raw.length, result.bytes().length);
        assertEquals(0L, result.bytesSaved());
    }

    private static byte[] createSolidImage(int w, int h, int type, Color color, String format) throws IOException {
        BufferedImage image = new BufferedImage(w, h, type);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return encode(image, format);
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, out));
        return out.toByteArray();
    }
}
