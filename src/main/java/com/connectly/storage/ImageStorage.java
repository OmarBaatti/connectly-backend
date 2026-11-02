package com.connectly.storage;

/** Where profile images live. Chosen with {@code app.storage.provider}. */
public interface ImageStorage {

    /**
     * Saves the image and returns the public URL to store on the user. The implementation also
     * cleans up {@code previousUrl} (the image being replaced, may be null) in whatever way
     * suits it.
     */
    String store(Long userId, ValidatedImage image, String previousUrl);

    /** Removes a previously stored image; never fails the caller. */
    void delete(Long userId, String imageUrl);
}
