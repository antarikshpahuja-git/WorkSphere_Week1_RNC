package com.worksphere.service;

import com.worksphere.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AvatarImageServiceTest {

    private final AvatarImageService service = new AvatarImageService();

    @Test
    void processesValidJpegWithinLimits() throws Exception {
        byte[] jpeg = createTestImage(300, 300, "jpeg", false);

        AvatarImageService.ProcessedAvatar result = service.process(jpeg);

        assertThat(result.contentType()).isEqualTo(AvatarImageService.CONTENT_TYPE_JPEG);
        assertThat(result.width()).isEqualTo(256);
        assertThat(result.height()).isEqualTo(256);
        assertThat(result.data().length).isGreaterThan(0).isLessThanOrEqualTo(AvatarImageService.MAX_STORED_BYTES);
        assertThat(AvatarImageService.detectFormatBySignature(result.data()))
                .isEqualTo(AvatarImageService.ImageFormat.JPEG);

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.data()));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isEqualTo(256);
        assertThat(decoded.getHeight()).isEqualTo(256);
    }

    @Test
    void processesValidPngAndPreservesTransparency() throws Exception {
        byte[] png = createTestImage(180, 180, "png", true);

        AvatarImageService.ProcessedAvatar result = service.process(png);

        assertThat(result.contentType()).isEqualTo(AvatarImageService.CONTENT_TYPE_PNG);
        assertThat(result.width()).isEqualTo(180);
        assertThat(result.height()).isEqualTo(180);
        assertThat(result.data().length).isGreaterThan(0).isLessThanOrEqualTo(AvatarImageService.MAX_STORED_BYTES);
        assertThat(AvatarImageService.detectFormatBySignature(result.data()))
                .isEqualTo(AvatarImageService.ImageFormat.PNG);

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result.data()));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getColorModel().hasAlpha()).isTrue();
    }

    @Test
    void resizesLargeRectangularImagePreservingAspectRatio() throws Exception {
        byte[] png = createTestImage(1024, 512, "png", false);

        AvatarImageService.ProcessedAvatar result = service.process(png);

        assertThat(result.width()).isEqualTo(256);
        assertThat(result.height()).isEqualTo(128);
        assertThat(result.data().length).isLessThanOrEqualTo(AvatarImageService.MAX_STORED_BYTES);
    }

    @Test
    void doesNotUpscaleSmallImages() throws Exception {
        byte[] png = createTestImage(120, 80, "png", false);

        AvatarImageService.ProcessedAvatar result = service.process(png);

        assertThat(result.width()).isEqualTo(120);
        assertThat(result.height()).isEqualTo(80);
    }

    @Test
    void rejectsNullEmptyAndOversizedUploads() {
        assertThatThrownBy(() -> service.process(null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.process(new byte[0]))
                .isInstanceOf(BadRequestException.class);

        byte[] tooLarge = new byte[AvatarImageService.MAX_UPLOAD_BYTES + 1];
        tooLarge[0] = (byte) 0xFF;
        tooLarge[1] = (byte) 0xD8;
        tooLarge[2] = (byte) 0xFF;

        assertThatThrownBy(() -> service.process(tooLarge))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("2 MB");
    }

    @Test
    void rejectsSvgGifHtmlPdfAndSpoofedContent() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] xmlSvg = "<?xml version=\"1.0\"?><svg xmlns=\"http://www.w3.org/2000/svg\"></svg>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] gif = "GIF89a\u0001\u0000\u0001\u0000".getBytes(StandardCharsets.ISO_8859_1);
        byte[] html = "<!DOCTYPE html><html><body>not an image</body></html>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] pdf = "%PDF-1.7\n1 0 obj\n<<>>\nendobj".getBytes(StandardCharsets.US_ASCII);
        byte[] spoofedText = "totally not a png file".getBytes(StandardCharsets.UTF_8);

        for (byte[] sample : new byte[][]{svg, xmlSvg, gif, html, pdf, spoofedText}) {
            assertThatThrownBy(() -> service.process(sample))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("JPEG and PNG");
        }
    }

    @Test
    void rejectsCorruptedAndTruncatedImages() throws Exception {
        byte[] fakePng = {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 'I', 'H', 'D', 'R', 0x11, 0x22, 0x33
        };
        byte[] validJpeg = createTestImage(100, 100, "jpeg", false);
        byte[] truncatedJpeg = Arrays.copyOf(validJpeg, validJpeg.length / 3);

        assertThatThrownBy(() -> service.process(fakePng))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.process(truncatedJpeg))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsExcessiveDimensionsBeforeDecodingPixels() throws Exception {
        byte[] wideBombHeader = buildPngWithHeaderOnly(4097, 64);
        byte[] tallBombHeader = buildPngWithHeaderOnly(64, 4097);

        assertThatThrownBy(() -> service.process(wideBombHeader))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("4096");
        assertThatThrownBy(() -> service.process(tallBombHeader))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("4096");
    }

    @Test
    void stripsPngTextMetadataAndJpegCommentMarkers() throws Exception {
        String marker = "SECRET_EXIF_GPS_MARKER_12345";

        byte[] pngWithText = injectPngTextChunk(
                createTestImage(128, 128, "png", false),
                "Description",
                marker
        );
        assertThat(containsAscii(pngWithText, marker)).isTrue();

        AvatarImageService.ProcessedAvatar processedPng = service.process(pngWithText);
        assertThat(containsAscii(processedPng.data(), marker)).isFalse();
        assertThat(ImageIO.read(new ByteArrayInputStream(processedPng.data()))).isNotNull();

        byte[] jpegWithComment = injectJpegComment(
                createTestImage(128, 128, "jpeg", false),
                marker
        );
        assertThat(containsAscii(jpegWithComment, marker)).isTrue();

        AvatarImageService.ProcessedAvatar processedJpeg = service.process(jpegWithComment);
        assertThat(containsAscii(processedJpeg.data(), marker)).isFalse();
        assertThat(ImageIO.read(new ByteArrayInputStream(processedJpeg.data()))).isNotNull();
    }

    @Test
    void keepsHighEntropyImageBelowStoredByteLimit() throws Exception {
        BufferedImage noisy = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
        Random random = new Random(42L);
        for (int y = 0; y < 512; y++) {
            for (int x = 0; x < 512; x++) {
                noisy.setRGB(x, y, random.nextInt());
            }
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(noisy, "png", baos);
        byte[] raw = baos.toByteArray();
        assertThat(raw.length).isLessThanOrEqualTo(AvatarImageService.MAX_UPLOAD_BYTES);

        AvatarImageService.ProcessedAvatar result = service.process(raw);

        assertThat(result.width()).isEqualTo(256);
        assertThat(result.height()).isEqualTo(256);
        assertThat(result.data().length).isGreaterThan(0).isLessThanOrEqualTo(AvatarImageService.MAX_STORED_BYTES);
        assertThat(result.contentType()).isIn(
                AvatarImageService.CONTENT_TYPE_PNG,
                AvatarImageService.CONTENT_TYPE_JPEG
        );
        assertThat(ImageIO.read(new ByteArrayInputStream(result.data()))).isNotNull();
    }

    private static byte[] createTestImage(int width, int height, String format, boolean alpha) throws IOException {
        int type = alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage img = new BufferedImage(width, height, type);
        Graphics2D g = img.createGraphics();
        try {
            if (!alpha) {
                g.setColor(new Color(79, 70, 229));
                g.fillRect(0, 0, width, height);
            }
            g.setColor(new Color(16, 185, 129));
            g.fillOval(width / 4, height / 4, width / 2, height / 2);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        assertThat(ImageIO.write(img, format, baos)).isTrue();
        return baos.toByteArray();
    }

    private static byte[] buildPngWithHeaderOnly(int width, int height) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        baos.write(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});

        ByteArrayOutputStream ihdrData = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(ihdrData);
        dos.writeInt(width);
        dos.writeInt(height);
        dos.writeByte(8); // bit depth
        dos.writeByte(2); // RGB
        dos.writeByte(0); // compression
        dos.writeByte(0); // filter
        dos.writeByte(0); // interlace
        dos.flush();

        writePngChunk(baos, "IHDR", ihdrData.toByteArray());
        writePngChunk(baos, "IEND", new byte[0]);
        return baos.toByteArray();
    }

    private static byte[] injectPngTextChunk(byte[] png, String keyword, String text) throws IOException {
        // Insert tEXt chunk immediately after the 8-byte signature + 25-byte IHDR chunk
        int insertAt = 8 + 25;
        ByteArrayOutputStream chunkData = new ByteArrayOutputStream();
        chunkData.write(keyword.getBytes(StandardCharsets.ISO_8859_1));
        chunkData.write(0);
        chunkData.write(text.getBytes(StandardCharsets.ISO_8859_1));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(png, 0, insertAt);
        writePngChunk(out, "tEXt", chunkData.toByteArray());
        out.write(png, insertAt, png.length - insertAt);
        return out.toByteArray();
    }

    private static void writePngChunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        DataOutputStream dos = new DataOutputStream(out);
        dos.writeInt(data.length);
        dos.write(typeBytes);
        dos.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        dos.writeInt((int) crc.getValue());
        dos.flush();
    }

    private static byte[] injectJpegComment(byte[] jpeg, String comment) throws IOException {
        // Insert COM segment (0xFF 0xFE) right after the 2-byte SOI marker (0xFF 0xD8)
        byte[] commentBytes = comment.getBytes(StandardCharsets.ISO_8859_1);
        int segmentLength = commentBytes.length + 2;

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        out.write(0xFF);
        out.write(0xFE);
        out.write((segmentLength >> 8) & 0xFF);
        out.write(segmentLength & 0xFF);
        out.write(commentBytes);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    private static boolean containsAscii(byte[] haystack, String needle) {
        byte[] target = needle.getBytes(StandardCharsets.ISO_8859_1);
        outer:
        for (int i = 0; i <= haystack.length - target.length; i++) {
            for (int j = 0; j < target.length; j++) {
                if (haystack[i + j] != target[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
