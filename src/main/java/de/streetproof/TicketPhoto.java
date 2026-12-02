package de.streetproof;

import static de.streetproof.Api.invalid;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Set;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.web.multipart.MultipartFile;

final class TicketPhoto {
    private static final long MAX_PIXELS = 20_000_000;
    private static final int MAX_UPLOAD = 2 * 1024 * 1024;
    // The store caps serialized records at 200,000 characters, including the base64 overhead.
    private static final int MAX_JPEG = 140_000;

    private TicketPhoto() {}

    static String normalize(MultipartFile photo) {
        if (photo == null || photo.isEmpty() || photo.getSize() > MAX_UPLOAD) throw invalid("photo");
        try (var raw = photo.getInputStream(); var input = new MemoryCacheImageInputStream(raw)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid("photo");
            var reader = readers.next();
            try {
                if (!Set.of("JPEG", "png").contains(reader.getFormatName())) throw invalid("photo");
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                int longestSide = Math.max(width, height);
                if (width < 1 || height < 1 || longestSide > 8192 || (long) width * height > MAX_PIXELS) {
                    throw invalid("photo");
                }
                var parameters = reader.getDefaultReadParam();
                int sample = Math.max(1, longestSide / 1280);
                parameters.setSourceSubsampling(sample, sample, 0, 0);
                var image = reader.read(0, parameters);
                for (int size : new int[]{960, 720, 480}) {
                    byte[] jpeg = encode(image, size);
                    if (jpeg.length <= MAX_JPEG) return Base64.getEncoder().encodeToString(jpeg);
                }
                throw invalid("photo");
            } finally {
                reader.dispose();
            }
        } catch (IOException error) {
            throw invalid("photo");
        }
    }

    private static byte[] encode(BufferedImage original, int size) throws IOException {
        double scale = Math.min(1, (double) size / Math.max(original.getWidth(), original.getHeight()));
        int width = Math.max(1, (int) Math.round(original.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(original.getHeight() * scale));
        var resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = resized.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(original, 0, 0, width, height, Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        var jpeg = ImageIO.getImageWritersByFormatName("JPEG").next();
        var bytes = new ByteArrayOutputStream();
        try (var output = new MemoryCacheImageOutputStream(bytes)) {
            jpeg.setOutput(output);
            var settings = jpeg.getDefaultWriteParam();
            settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            settings.setCompressionQuality(0.78f);
            jpeg.write(null, new IIOImage(resized, null, null), settings);
        } finally {
            jpeg.dispose();
        }
        return bytes.toByteArray();
    }
}
