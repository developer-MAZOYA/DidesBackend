package org.dides.studentmanagement.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class RegistrationPortraitTest {
    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png", "gif", "bmp", "tiff"})
    void savesCommonFormatsAsTheSamePassportJpeg(String format) throws Exception {
        var input = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        var encoded = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(input, format, encoded));

        // Some phone file pickers provide a generic MIME type.
        var multipart = new MockMultipartFile("photo", "upload", "application/octet-stream", encoded.toByteArray());
        byte[] result = RegistrationPortrait.normalize(multipart);
        var portrait = ImageIO.read(new ByteArrayInputStream(result));

        assertEquals(400, portrait.getWidth());
        assertEquals(500, portrait.getHeight());
        assertEquals(0xff, result[0] & 255);
        assertEquals(0xd8, result[1] & 255);
    }

    @Test
    void rejectsNonImagesEvenWithAnImageMimeType() {
        var file = new MockMultipartFile("photo", "portrait.png", "image/png", "<svg>Not a portrait</svg>".getBytes());
        assertThrows(ResponseStatusException.class, () -> RegistrationPortrait.normalize(file));
    }
}
