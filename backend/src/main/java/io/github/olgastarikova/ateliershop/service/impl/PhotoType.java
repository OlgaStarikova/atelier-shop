package io.github.olgastarikova.ateliershop.service.impl;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;

/** Allowed photo formats, told by the first bytes: the name and type sent may be wrong. */
enum PhotoType {

    JPEG("jpg", "image/jpeg") {
        @Override
        boolean matches(byte[] file) {
            return startsWith(file, 0, HexFormat.of().parseHex("ffd8ff"));
        }
    },
    PNG("png", "image/png") {
        @Override
        boolean matches(byte[] file) {
            return startsWith(file, 0, HexFormat.of().parseHex("89504e470d0a1a0a"));
        }
    },
    WEBP("webp", "image/webp") {
        @Override
        boolean matches(byte[] file) {
            // "RIFF", four bytes of size, "WEBP"
            return startsWith(file, 0, "RIFF".getBytes(StandardCharsets.US_ASCII))
                    && startsWith(file, 8, "WEBP".getBytes(StandardCharsets.US_ASCII));
        }
    };

    private final String extension;
    private final String contentType;

    PhotoType(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    static Optional<PhotoType> of(byte[] file) {
        return Arrays.stream(values()).filter(type -> type.matches(file)).findFirst();
    }

    abstract boolean matches(byte[] file);

    String extension() {
        return extension;
    }

    String contentType() {
        return contentType;
    }

    private static boolean startsWith(byte[] file, int from, byte[] signature) {
        int to = from + signature.length;
        return file.length >= to
                && Arrays.equals(file, from, to, signature, 0, signature.length);
    }
}
