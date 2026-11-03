package com.connectly.storage;

import com.connectly.common.ServiceUnavailableException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Default storage: files go to a folder on disk and are served from {@code /files/**}.
 * Needs no external account, so the project runs anywhere.
 */
@Service
@ConditionalOnProperty(prefix = "app.storage", name = "provider", havingValue = "local", matchIfMissing = true)
@Slf4j
public class LocalImageStorage implements ImageStorage {

    private final Path root;
    private final String urlBase;

    public LocalImageStorage(StorageProperties properties) {
        this.root = Path.of(properties.localDir()).toAbsolutePath().normalize();
        this.urlBase = trimTrailingSlash(properties.publicBaseUrl()) + "/files/";
    }

    @PostConstruct
    void createDirectories() throws IOException {
        for (ImageKind kind : ImageKind.values()) {
            Files.createDirectories(root.resolve(kind.folder()));
        }
    }

    /** The folder served at {@code /files/**}. */
    public Path rootDirectory() {
        return root;
    }

    @Override
    public String store(ImageKind kind, Long ownerId, ValidatedImage image, String previousUrl) {
        // The name is built here from trusted parts only: nothing from the client is used.
        String filename = kind.name(ownerId) + "-" + UUID.randomUUID() + "." + image.extension();
        try {
            Files.write(root.resolve(kind.folder()).resolve(filename), image.bytes());
        } catch (IOException e) {
            log.error("Cannot save {} image for {}", kind, ownerId, e);
            throw new ServiceUnavailableException("The image could not be saved");
        }
        delete(kind, ownerId, previousUrl);
        return urlBase + kind.folder() + "/" + filename;
    }

    @Override
    public void delete(ImageKind kind, Long ownerId, String imageUrl) {
        String prefix = urlBase + kind.folder() + "/";
        if (imageUrl == null || !imageUrl.startsWith(prefix)) {
            return;
        }
        String filename = Path.of(imageUrl.substring(prefix.length())).getFileName().toString();
        try {
            Files.deleteIfExists(root.resolve(kind.folder()).resolve(filename));
        } catch (IOException e) {
            log.warn("Could not delete old image {}", filename, e);
        }
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
