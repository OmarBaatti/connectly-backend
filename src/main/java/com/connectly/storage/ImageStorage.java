package com.connectly.storage;

/** Where images live (profile pictures, subject icons). Chosen with {@code app.storage.provider}. */
public interface ImageStorage {

    /**
     * Saves the image and returns the public URL to store on its owner. The implementation also
     * cleans up {@code previousUrl} (the image being replaced, may be null) in whatever way
     * suits it.
     */
    String store(ImageKind kind, Long ownerId, ValidatedImage image, String previousUrl);

    /** Removes a previously stored image; never fails the caller. */
    void delete(ImageKind kind, Long ownerId, String imageUrl);
}
