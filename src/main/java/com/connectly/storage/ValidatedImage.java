package com.connectly.storage;

/** An uploaded image whose real type was checked from its bytes. */
public record ValidatedImage(byte[] bytes, String extension, String contentType) {
}
