package com.connectly.storage;

import com.connectly.common.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageValidatorTest {

    private final ImageValidator validator = new ImageValidator();

    @Test
    void recognisesImagesByTheirBytesNotTheirName() {
        assertThat(validator.validate(file("a.txt", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00})).extension())
                .isEqualTo("jpg");
        assertThat(validator.validate(file("b.bin", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0})).contentType())
                .isEqualTo("image/png");
        assertThat(validator.validate(file("c", "GIF89a....".getBytes(StandardCharsets.US_ASCII))).extension())
                .isEqualTo("gif");
        assertThat(validator.validate(file("d", "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1))).extension())
                .isEqualTo("webp");
    }

    @Test
    void rejectsEverythingElse() {
        assertThatThrownBy(() -> validator.validate(file("evil.png", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validate(file("logo.svg", "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validate(file("empty.png", new byte[0])))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validate(null)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsFilesOverFiveMegabytes() {
        byte[] big = new byte[(int) ImageValidator.MAX_BYTES + 1];
        big[0] = (byte) 0xFF;
        big[1] = (byte) 0xD8;
        big[2] = (byte) 0xFF;

        assertThatThrownBy(() -> validator.validate(file("big.jpg", big)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("5 MB");
    }

    private MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, "image/png", content);
    }
}
