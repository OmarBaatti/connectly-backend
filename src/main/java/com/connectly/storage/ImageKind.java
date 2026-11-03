package com.connectly.storage;

/**
 * What an image belongs to. Each kind has its own folder and name prefix, so the image of subject 7 can never be
 * mistaken for (or overwrite) the profile picture of user 7.
 */
public enum ImageKind {
    PROFILE("profile", "user"),
    CATEGORY("category", "category");

    private final String folder;
    private final String prefix;

    ImageKind(String folder, String prefix) {
        this.folder = folder;
        this.prefix = prefix;
    }

    public String folder() {
        return folder;
    }

    /** The start of a stored name: {@code user-12} or {@code category-3}. */
    public String name(Long ownerId) {
        return prefix + "-" + ownerId;
    }
}
