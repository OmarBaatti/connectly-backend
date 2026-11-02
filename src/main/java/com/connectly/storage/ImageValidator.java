package com.connectly.storage;

import com.connectly.common.BadRequestException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Accepts JPEG, PNG, GIF and WebP only, judged by the file's first bytes. The client's
 * filename and Content-Type are ignored because they can be faked. SVG is refused on purpose
 * since it can carry scripts.
 */
@Component
public class ImageValidator {

    public static final long MAX_BYTES = 5L * 1024 * 1024;

    public ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("No image was uploaded");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("Image is larger than 5 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("The uploaded file could not be read");
        }
        if (startsWith(bytes, 0xFF, 0xD8, 0xFF)) {
            return new ValidatedImage(bytes, "jpg", "image/jpeg");
        }
        if (startsWith(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return new ValidatedImage(bytes, "png", "image/png");
        }
        if (startsWithAscii(bytes, 0, "GIF87a") || startsWithAscii(bytes, 0, "GIF89a")) {
            return new ValidatedImage(bytes, "gif", "image/gif");
        }
        if (startsWithAscii(bytes, 0, "RIFF") && startsWithAscii(bytes, 8, "WEBP")) {
            return new ValidatedImage(bytes, "webp", "image/webp");
        }
        throw new BadRequestException("Only JPEG, PNG, GIF or WebP images are accepted");
    }

    private boolean startsWith(byte[] bytes, int... expected) {
        if (bytes.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((bytes[i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private boolean startsWithAscii(byte[] bytes, int offset, String text) {
        byte[] expected = text.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (bytes[offset + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }
}
