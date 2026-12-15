package org.dides.studentmanagement.service;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

final class RegistrationPortrait {
    private static final int MAX_BYTES = 12 * 1024 * 1024;
    private static final long MAX_PIXELS = 48_000_000;
    private static final int WIDTH = 400;
    private static final int HEIGHT = 500;
    private static final Semaphore CONVERSIONS = new Semaphore(2);
    private static final Pattern DIMENSIONS = Pattern.compile(": (\\d+)x(\\d+) ");
    private static final Set<String> HEIF_BRANDS = Set.of("heic", "heix", "hevc", "hevx", "mif1", "msf1", "avif", "avis");

    private RegistrationPortrait() {}

    static byte[] normalize(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) throw invalid("Choose a photo up to 12 MB.");
        if (!CONVERSIONS.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Photo processing is busy. Try again in a moment.");
        }
        try {
            byte[] data = file.getBytes();
            String format = format(data);
            if (format == null) throw invalid("Choose a valid JPEG, PNG, HEIC, HEIF, WebP, AVIF, GIF, BMP or TIFF photo.");
            BufferedImage image = "bmp".equals(format) ? readWithJava(data) : readWithVips(data, format);
            return encodePortrait(image == null ? readWithJava(data) : image);
        } catch (IOException exception) {
            throw invalid("The photo could not be read. Choose another photo or export it as JPEG.");
        } finally {
            CONVERSIONS.release();
        }
    }

    private static BufferedImage readWithVips(byte[] data, String format) throws IOException {
        Path directory = Files.createTempDirectory("dides-portrait-");
        Path input = directory.resolve("source." + format);
        Path output = directory.resolve("portrait.png");
        try {
            Files.write(input, data);
            Process header;
            try {
                header = start("vipsheader", input.toString());
            } catch (IOException unavailable) {
                // Local development without libvips can still use the standard Java readers.
                return null;
            }
            await(header);
            var dimensions = DIMENSIONS.matcher(new String(header.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
            if (!dimensions.find()) throw invalid("The photo dimensions could not be read.");
            validateSize(Integer.parseInt(dimensions.group(1)), Integer.parseInt(dimensions.group(2)));
            // libvips applies camera orientation while scaling, and takes the first image in a sequence.
            await(start("vipsthumbnail", "--size", "1600x1600>", "-o", output.toString(), input.toString()));
            var image = ImageIO.read(output.toFile());
            if (image == null) throw invalid("The converted photo could not be read.");
            return image;
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(input);
            Files.deleteIfExists(directory);
        }
    }

    private static Process start(String... command) throws IOException {
        var builder = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().put("VIPS_CONCURRENCY", "1");
        builder.environment().put("VIPS_BLOCK_UNTRUSTED", "1");
        if (!"vipsheader".equals(command[0])) builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        return builder.start();
    }

    private static void await(Process process) throws IOException {
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw invalid("The photo could not be decoded. Check that it opens on your device or try another photo.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Photo processing interrupted", exception);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private static BufferedImage readWithJava(byte[] data) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid("This photo could not be decoded. Try exporting it as JPEG or PNG.");
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                validateSize(reader.getWidth(0), reader.getHeight(0));
                var settings = reader.getDefaultReadParam();
                int sample = Math.max(1, Math.max(reader.getWidth(0), reader.getHeight(0)) / 1600);
                settings.setSourceSubsampling(sample, sample, 0, 0);
                return reader.read(0, settings);
            } finally {
                reader.dispose();
            }
        }
    }

    private static void validateSize(int width, int height) {
        if (width < 160 || height < 160 || (long) width * height > MAX_PIXELS) {
            throw invalid("Choose a photo with enough detail for a passport portrait, up to 48 megapixels.");
        }
    }

    private static byte[] encodePortrait(BufferedImage source) throws IOException {
        int width = source.getWidth();
        int height = source.getHeight();
        int cropWidth = Math.min(width, height * WIDTH / HEIGHT);
        int cropHeight = Math.min(height, width * HEIGHT / WIDTH);
        if (cropWidth < 160 || cropHeight < 200) {
            throw invalid("Choose a photo that can be cropped to at least 160 × 200 pixels.");
        }
        int left = (width - cropWidth) / 2;
        int top = (height - cropHeight) / 2;
        var portrait = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        var graphics = portrait.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, WIDTH, HEIGHT);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(source, 0, 0, WIDTH, HEIGHT, left, top, left + cropWidth, top + cropHeight, null);
        } finally {
            graphics.dispose();
        }
        var output = new ByteArrayOutputStream();
        if (!ImageIO.write(portrait, "jpeg", output)) throw new IOException("JPEG encoder unavailable");
        return output.toByteArray();
    }

    private static String format(byte[] data) {
        if (data.length < 12) return null;
        if ((data[0] & 255) == 255 && (data[1] & 255) == 216 && (data[2] & 255) == 255) return "jpg";
        if (data[0] == (byte) 137 && matches(data, 1, "PNG\r\n\u001a\n")) return "png";
        if (matches(data, 0, "GIF87a") || matches(data, 0, "GIF89a")) return "gif";
        if (matches(data, 0, "BM")) return "bmp";
        if (matches(data, 0, "II*\u0000") || matches(data, 0, "MM\u0000*")
                || matches(data, 0, "II+\u0000") || matches(data, 0, "MM\u0000+")) return "tiff";
        if (matches(data, 0, "RIFF") && matches(data, 8, "WEBP")) return "webp";
        if (matches(data, 4, "ftyp")) {
            long boxSize = Integer.toUnsignedLong(java.nio.ByteBuffer.wrap(data).getInt());
            for (int offset = 8; offset + 4 <= Math.min(Math.min(boxSize, data.length), 128); offset += offset == 8 ? 8 : 4) {
                String brand = new String(data, offset, 4, StandardCharsets.US_ASCII);
                if (HEIF_BRANDS.contains(brand)) return "avif".equals(brand) || "avis".equals(brand) ? "avif" : "heic";
            }
        }
        return null;
    }

    private static boolean matches(byte[] data, int offset, String signature) {
        for (int index = 0; index < signature.length(); index++) {
            if ((data[offset + index] & 255) != signature.charAt(index)) return false;
        }
        return true;
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
