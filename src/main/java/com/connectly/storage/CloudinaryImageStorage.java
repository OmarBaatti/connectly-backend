package com.connectly.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.connectly.common.ServiceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Third-party API: Cloudinary stores and serves the images. Active when
 * {@code app.storage.provider=cloudinary}. Each user has one image (public id
 * {@code connectly/profile/user-<id>}); uploading again overwrites it.
 */
@Service
@ConditionalOnProperty(prefix = "app.storage", name = "provider", havingValue = "cloudinary")
@Slf4j
public class CloudinaryImageStorage implements ImageStorage {

    private final Cloudinary cloudinary;

    public CloudinaryImageStorage(CloudinaryProperties properties) {
        if (isBlank(properties.cloudName()) || isBlank(properties.apiKey()) || isBlank(properties.apiSecret())) {
            throw new IllegalStateException(
                    "STORAGE_PROVIDER=cloudinary needs CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY and CLOUDINARY_API_SECRET");
        }
        this.cloudinary = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", properties.cloudName(),
                "api_key", properties.apiKey(),
                "api_secret", properties.apiSecret(),
                "secure", true));
    }

    @Override
    public String store(Long userId, ValidatedImage image, String previousUrl) {
        // previousUrl needs no cleanup: the upload below overwrites the same public id.
        try {
            Map<?, ?> result = cloudinary.uploader().upload(image.bytes(), ObjectUtils.asMap(
                    "public_id", publicId(userId),
                    "overwrite", true,
                    "invalidate", true,
                    "resource_type", "image"));
            return (String) result.get("secure_url");
        } catch (Exception e) {
            log.error("Cloudinary upload failed for user {}", userId, e);
            throw new ServiceUnavailableException("The image service is not available right now");
        }
    }

    @Override
    public void delete(Long userId, String imageUrl) {
        try {
            cloudinary.uploader().destroy(publicId(userId), ObjectUtils.asMap("invalidate", true));
        } catch (Exception e) {
            log.warn("Cloudinary delete failed for user {}", userId, e);
        }
    }

    private static String publicId(Long userId) {
        return "connectly/profile/user-" + userId;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
