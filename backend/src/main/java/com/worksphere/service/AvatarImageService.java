package com.worksphere.service;

import com.worksphere.exception.AvatarProcessingBusyException;
import com.worksphere.exception.BadRequestException;
import org.springframework.stereotype.Service;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Validates, decodes, resizes, and re-encodes uploaded user avatar images entirely in memory.
 *
 * Security and memory safeguards (tuned for 512 MB containers):
 * - Enforces a strict 2 MB raw upload limit and 512 KB final stored limit.
 * - Verifies magic-byte signatures for JPEG and PNG only (never trusts filename or Content-Type).
 * - Rejects SVG, GIF, HTML, PDF, and all other formats before invoking ImageIO.
 * - Uses MemoryCacheImageInputStream / MemoryCacheImageOutputStream (zero disk temp files).
 * - Checks dimensions via ImageReader before decoding pixels (blocks decompression bombs).
 * - Bounds concurrent image decoding via a Semaphore so parallel uploads cannot exhaust heap.
 * - Re-encodes pixels onto a fresh BufferedImage with metadata ignored to strip EXIF/GPS/text chunks.
 */
@Service
public class AvatarImageService {

    public static final int MAX_UPLOAD_BYTES = 2 * 1024 * 1024;          // 2 MB
    public static final int MAX_STORED_BYTES = 512 * 1024;               // 512 KB
    public static final int MAX_INPUT_DIMENSION = 4096;                  // 4096 px max width/height
    public static final long MAX_INPUT_PIXELS = 16L * 1024L * 1024L;     // 16 megapixels
    public static final int MAX_OUTPUT_DIMENSION = 256;                  // 256 x 256 max stored size

    public static final String CONTENT_TYPE_JPEG = "image/jpeg";
    public static final String CONTENT_TYPE_PNG = "image/png";

    private static final int DEFAULT_MAX_CONCURRENT_DECODES = 2;
    private static final long DEFAULT_PERMIT_TIMEOUT_SECONDS = 5L;
    private static final float[] JPEG_QUALITIES = {0.85f, 0.72f, 0.58f};

    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final Semaphore decodeSemaphore;
    private final long permitTimeoutSeconds;

    public AvatarImageService() {
        this(DEFAULT_MAX_CONCURRENT_DECODES, DEFAULT_PERMIT_TIMEOUT_SECONDS);
    }

    AvatarImageService(int maxConcurrentDecodes, long permitTimeoutSeconds) {
        if (maxConcurrentDecodes <= 0 || permitTimeoutSeconds <= 0) {
            throw new IllegalArgumentException("Concurrency and timeout settings must be positive.");
        }
        this.decodeSemaphore = new Semaphore(maxConcurrentDecodes, true);
        this.permitTimeoutSeconds = permitTimeoutSeconds;
    }

    /**
     * Validates and processes raw image bytes into a bounded, metadata-free avatar image.
     *
     * @param rawBytes uploaded bytes (never trusted; must be non-empty JPEG or PNG <= 2 MB)
     * @return processed image bytes guaranteed to be JPEG or PNG, <= 256x256, and <= 512 KB
     */
    public ProcessedAvatar process(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) {
            throw new BadRequestException("Please upload a non-empty JPEG or PNG image.");
        }
        if (rawBytes.length > MAX_UPLOAD_BYTES) {
            throw new BadRequestException("Avatar image must be 2 MB or smaller.");
        }

        ImageFormat format = detectFormatBySignature(rawBytes);
        if (format == null) {
            throw new BadRequestException("Only JPEG and PNG avatar images are supported.");
        }

        boolean acquired;
        try {
            acquired = decodeSemaphore.tryAcquire(permitTimeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BadRequestException("Image processing was interrupted. Please try again.");
        }
        if (!acquired) {
            throw new AvatarProcessingBusyException("Avatar processing is temporarily busy. Please try again shortly.");
        }

        try {
            return decodeResizeAndReencode(rawBytes, format);
        } finally {
            decodeSemaphore.release();
        }
    }

    static ImageFormat detectFormatBySignature(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return ImageFormat.JPEG;
        }
        if (bytes.length >= PNG_SIGNATURE.length) {
            boolean matches = true;
            for (int i = 0; i < PNG_SIGNATURE.length; i++) {
                if (bytes[i] != PNG_SIGNATURE[i]) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return ImageFormat.PNG;
            }
        }
        return null;
    }

    private ProcessedAvatar decodeResizeAndReencode(byte[] rawBytes, ImageFormat format) {
        BufferedImage decoded = null;
        BufferedImage resized = null;
        ImageReader reader = null;

        try (ImageInputStream iis = new MemoryCacheImageInputStream(new ByteArrayInputStream(rawBytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format.formatName);
            if (!readers.hasNext()) {
                throw new IllegalStateException("No image reader available for format: " + format.formatName);
            }
            reader = readers.next();
            // ignoreMetadata=true drops EXIF, GPS, XMP, and text chunks during decoding
            reader.setInput(iis, true, true);

            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            validateDimensions(width, height);

            decoded = reader.read(0);
            if (decoded == null) {
                throw new BadRequestException("Uploaded image could not be decoded.");
            }

            int[] target = calculateTargetSize(width, height);
            boolean preserveAlpha = format == ImageFormat.PNG;
            resized = redrawCleanImage(decoded, target[0], target[1], preserveAlpha);

            if (format == ImageFormat.PNG) {
                byte[] pngBytes = encodePng(resized);
                if (pngBytes.length <= MAX_STORED_BYTES) {
                    return new ProcessedAvatar(CONTENT_TYPE_PNG, pngBytes, target[0], target[1]);
                }
                // High-entropy noisy PNG exceeding 512 KB falls back to clean opaque JPEG
                BufferedImage opaque = redrawCleanImage(resized, target[0], target[1], false);
                try {
                    byte[] jpegBytes = encodeJpegWithinLimit(opaque);
                    return new ProcessedAvatar(CONTENT_TYPE_JPEG, jpegBytes, target[0], target[1]);
                } finally {
                    opaque.flush();
                }
            }

            byte[] jpegBytes = encodeJpegWithinLimit(resized);
            return new ProcessedAvatar(CONTENT_TYPE_JPEG, jpegBytes, target[0], target[1]);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new BadRequestException("Uploaded image is invalid or corrupted.");
        } finally {
            if (reader != null) {
                reader.dispose();
            }
            if (decoded != null) {
                decoded.flush();
            }
            if (resized != null) {
                resized.flush();
            }
        }
    }

    private static void validateDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new BadRequestException("Uploaded image has invalid dimensions.");
        }
        if (width > MAX_INPUT_DIMENSION || height > MAX_INPUT_DIMENSION) {
            throw new BadRequestException("Avatar image dimensions must not exceed 4096 × 4096 pixels.");
        }
        long pixels = (long) width * (long) height;
        if (pixels > MAX_INPUT_PIXELS) {
            throw new BadRequestException("Avatar image resolution must not exceed 16 megapixels.");
        }
    }

    static int[] calculateTargetSize(int width, int height) {
        if (width <= MAX_OUTPUT_DIMENSION && height <= MAX_OUTPUT_DIMENSION) {
            return new int[]{width, height};
        }
        double scale = Math.min(
                (double) MAX_OUTPUT_DIMENSION / width,
                (double) MAX_OUTPUT_DIMENSION / height
        );
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));
        return new int[]{targetWidth, targetHeight};
    }

    private static BufferedImage redrawCleanImage(
            BufferedImage source,
            int targetWidth,
            int targetHeight,
            boolean preserveAlpha
    ) {
        int imageType = preserveAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage clean = new BufferedImage(targetWidth, targetHeight, imageType);
        Graphics2D g2d = clean.createGraphics();
        try {
            if (!preserveAlpha) {
                g2d.setColor(Color.WHITE);
                g2d.fillRect(0, 0, targetWidth, targetHeight);
            }
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            g2d.dispose();
        }
        return clean;
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(32 * 1024);
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("png");
        if (!writers.hasNext()) {
            throw new IllegalStateException("No PNG image writer available.");
        }
        ImageWriter writer = writers.next();
        try (ImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
            writer.setOutput(ios);
            // Null stream/image metadata ensures no text/EXIF/GPS chunks are written
            writer.write(null, new IIOImage(image, null, null), writer.getDefaultWriteParam());
            ios.flush();
        } finally {
            writer.dispose();
        }
        return baos.toByteArray();
    }

    private static byte[] encodeJpegWithinLimit(BufferedImage image) throws IOException {
        for (float quality : JPEG_QUALITIES) {
            byte[] encoded = encodeJpeg(image, quality);
            if (encoded.length > 0 && encoded.length <= MAX_STORED_BYTES) {
                return encoded;
            }
        }
        throw new BadRequestException("Processed avatar image exceeds the 512 KB storage limit.");
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(32 * 1024);
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IllegalStateException("No JPEG image writer available.");
        }
        ImageWriter writer = writers.next();
        try (ImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(quality);
            }
            // Null metadata strips all EXIF, GPS, comments, and APP markers
            writer.write(null, new IIOImage(image, null, null), param);
            ios.flush();
        } finally {
            writer.dispose();
        }
        return baos.toByteArray();
    }

    enum ImageFormat {
        JPEG("jpeg", CONTENT_TYPE_JPEG),
        PNG("png", CONTENT_TYPE_PNG);

        final String formatName;
        final String contentType;

        ImageFormat(String formatName, String contentType) {
            this.formatName = formatName;
            this.contentType = contentType;
        }
    }

    public record ProcessedAvatar(String contentType, byte[] data, int width, int height) {
    }
}
