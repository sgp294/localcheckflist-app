package com.checkflist.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Resizes and compresses stored images using standard JDK {@code java.desktop}
 * ({@link ImageIO} / {@link BufferedImage}) with no external dependencies.
 */
public final class ImageOptimizer {

    private static final int ALPHA_THRESHOLD = 250;

    /** Compression profile for managed covers and platform icons. */
    public enum TargetKind {
        COVER(900, 0.82f, false),
        PLATFORM_ICON(256, 0.85f, true);

        final int maxDimension;
        final float jpegQuality;
        final boolean allowAlphaPng;

        TargetKind(int maxDimension, float jpegQuality, boolean allowAlphaPng) {
            this.maxDimension = maxDimension;
            this.jpegQuality = jpegQuality;
            this.allowAlphaPng = allowAlphaPng;
        }
    }

    /** Result of optimizing raw image bytes. */
    public record OptimizationResult(
            byte[] bytes,
            String extension,
            boolean optimized,
            long originalSize,
            long finalSize) {

        /** Returns the non-negative number of bytes saved by optimization. */
        public long bytesSaved() {
            return Math.max(0L, originalSize - finalSize);
        }
    }

    private ImageOptimizer() {
    }

    /** Selects the optimization profile based on whether {@code targetFolder} holds platform icons. */
    public static TargetKind kindForDirectory(Path targetFolder) {
        if (targetFolder != null) {
            Path normalized = targetFolder.toAbsolutePath().normalize();
            Path platformsDir = LocalImageStorage.getPlatformIconsDir();
            if (normalized.startsWith(platformsDir)) {
                return TargetKind.PLATFORM_ICON;
            }
        }
        return TargetKind.COVER;
    }

    /**
     * Returns {@code true} if {@code image} has an alpha channel and at least
     * one pixel with alpha strictly below {@value #ALPHA_THRESHOLD}.
     */
    public static boolean hasRealTransparency(BufferedImage image) {
        if (image == null || !image.getColorModel().hasAlpha()) {
            return false;
        }
        int width = image.getWidth();
        int height = image.getHeight();
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            image.getRGB(0, y, width, 1, row, 0, width);
            for (int argb : row) {
                if (((argb >>> 24) & 0xFF) < ALPHA_THRESHOLD) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Anti-bloat rule: keeps the original file intact when it is already a
     * standard JPG/PNG, did not need resizing, and recompression does not save
     * any bytes.
     */
    public static boolean shouldKeepOriginal(
            String originalExtension,
            boolean resized,
            long originalSize,
            long recompressedSize) {
        String ext = normalizeExtension(originalExtension);
        boolean standard = ".jpg".equals(ext) || ".jpeg".equals(ext) || ".png".equals(ext);
        return standard && !resized && recompressedSize >= originalSize;
    }

    /**
     * Resizes and recompresses image bytes according to {@code kind}. Bytes
     * that cannot be decoded by standard {@link ImageIO} (e.g., unsupported
     * formats like {@code .webp}/{@code .avif}) are returned untouched.
     */
    public static OptimizationResult optimize(
            byte[] originalBytes,
            String originalExtension,
            TargetKind kind) {
        String cleanExt = normalizeExtension(originalExtension);
        if (originalBytes == null || originalBytes.length == 0 || kind == null) {
            byte[] safe = originalBytes == null ? new byte[0] : originalBytes;
            return new OptimizationResult(safe, cleanExt, false, safe.length, safe.length);
        }

        BufferedImage source;
        try {
            source = ImageIO.read(new ByteArrayInputStream(originalBytes));
        } catch (IOException | RuntimeException ex) {
            return new OptimizationResult(
                    originalBytes, cleanExt, false, originalBytes.length, originalBytes.length);
        }

        if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
            return new OptimizationResult(
                    originalBytes, cleanExt, false, originalBytes.length, originalBytes.length);
        }

        int srcW = source.getWidth();
        int srcH = source.getHeight();
        int maxSide = Math.max(srcW, srcH);
        boolean resized = maxSide > kind.maxDimension;
        int dstW = srcW;
        int dstH = srcH;
        if (resized) {
            double scale = (double) kind.maxDimension / maxSide;
            dstW = Math.max(1, (int) Math.round(srcW * scale));
            dstH = Math.max(1, (int) Math.round(srcH * scale));
        }

        boolean keepPng = kind.allowAlphaPng && hasRealTransparency(source);
        BufferedImage prepared = renderPrepared(source, dstW, dstH, keepPng);

        byte[] encoded;
        String targetExt;
        try {
            if (keepPng) {
                encoded = encodePng(prepared);
                targetExt = ".png";
            } else {
                encoded = encodeJpeg(prepared, kind.jpegQuality);
                targetExt = ".jpg";
            }
        } catch (IOException ex) {
            return new OptimizationResult(
                    originalBytes, cleanExt, false, originalBytes.length, originalBytes.length);
        }

        if (shouldKeepOriginal(cleanExt, resized, originalBytes.length, encoded.length)) {
            return new OptimizationResult(
                    originalBytes, cleanExt, false, originalBytes.length, originalBytes.length);
        }
        return new OptimizationResult(
                encoded, targetExt, true, originalBytes.length, encoded.length);
    }

    private static BufferedImage renderPrepared(
            BufferedImage source,
            int dstW,
            int dstH,
            boolean keepAlpha) {
        int imageType = keepAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage output = new BufferedImage(dstW, dstH, imageType);
        Graphics2D g = output.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (!keepAlpha) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, dstW, dstH);
            }
            g.drawImage(source, 0, 0, dstW, dstH, null);
        } finally {
            g.dispose();
        }
        return output;
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", out)) {
            throw new IOException("No PNG ImageIO writer available.");
        }
        return out.toByteArray();
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        if (!writers.hasNext()) {
            throw new IOException("No JPEG ImageIO writer available.");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(Math.max(0.1f, Math.min(1.0f, quality)));
            }
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static String normalizeExtension(String extension) {
        if (extension == null || extension.isBlank()) {
            return "";
        }
        String lower = extension.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith(".") ? lower : "." + lower;
    }
}
