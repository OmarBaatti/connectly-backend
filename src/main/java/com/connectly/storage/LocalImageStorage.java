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

    static final String URL_PREFIX = "/files/profile/";

    private final Path directory;
    private final String urlBase;

    public LocalImageStorage(StorageProperties properties) {
        this.directory = Path.of(properties.localDir()).toAbsolutePath().normalize().resolve("profile");
        this.urlBase = trimTrailingSlash(properties.publicBaseUrl()) + URL_PREFIX;
    }

    @PostConstruct
    void createDirectory() throws IOException {
        Files.createDirectories(directory);
    }

    public Path rootDirectory() {
        return directory.getParent();
    }

    @Override
    public String store(Long userId, ValidatedImage image, String previousUrl) {
        // The name is built here from trusted parts only: nothing from the client is used.
        String filename = "user-" + userId + "-" + UUID.randomUUID() + "." + image.extension();
        try {
            Files.write(directory.resolve(filename), image.bytes());
        } catch (IOException e) {
            log.error("Cannot save image for user {}", userId, e);
            throw new ServiceUnavailableException("The image could not be saved");
        }
        delete(userId, previousUrl);
        return urlBase + filename;
    }

    @Override
    public void delete(Long userId, String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(urlBase)) {
            return;
        }
        String filename = Path.of(imageUrl.substring(urlBase.length())).getFileName().toString();
        try {
            Files.deleteIfExists(directory.resolve(filename));
        } catch (IOException e) {
            log.warn("Could not delete old image {}", filename, e);
        }
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
