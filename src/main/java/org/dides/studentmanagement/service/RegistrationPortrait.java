package org.dides.studentmanagement.service;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

final class RegistrationPortrait {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final long MAX_PIXELS = 16_000_000;
    private static final int WIDTH = 400;
    private static final int HEIGHT = 500;

    private RegistrationPortrait() {}

    static byte[] normalize(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) throw invalid("Upload a JPEG or PNG photo up to 2 MB");
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid("Upload a valid JPEG or PNG photo");
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!"jpeg".equals(format) && !"png".equals(format)) throw invalid("Only JPEG and PNG photos are supported");
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                double ratio = (double) width / height;
                if (width < 160 || height < 200 || (long) width * height > MAX_PIXELS || ratio < .65 || ratio > .95) {
                    throw invalid("Use an upright passport portrait of at least 160 × 200 pixels with a similar shape to 4:5");
                }
                BufferedImage source = reader.read(0);
                var portrait = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
                int cropWidth = Math.min(width, height * WIDTH / HEIGHT);
                int cropHeight = Math.min(height, width * HEIGHT / WIDTH);
                int left = (width - cropWidth) / 2;
                int top = (height - cropHeight) / 2;
                var graphics = portrait.createGraphics();
                try {
                    graphics.setColor(java.awt.Color.WHITE);
                    graphics.fillRect(0, 0, WIDTH, HEIGHT);
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(source, 0, 0, WIDTH, HEIGHT, left, top, left + cropWidth, top + cropHeight, null);
                } finally {
                    graphics.dispose();
                }
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(portrait, "jpeg", output)) throw new IllegalStateException("JPEG encoder unavailable");
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw invalid("The photo could not be read. Choose a valid JPEG or PNG");
        }
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
