package com.connectly.chat;

/** The tag shown next to an author. {@code type} is for clients, {@code label} for display. */
public record Badge(BadgeType type, String label) {

    static final Badge ANONYMOUS = new Badge(BadgeType.ANONYMOUS, "Anonymous");
    static final Badge FOREIGNER = new Badge(BadgeType.FOREIGNER, "Foreigner");
    static final Badge CONNATIONAL = new Badge(BadgeType.CONNATIONAL, "Connational");
    static final Badge LOCAL = new Badge(BadgeType.LOCAL, "Local");

    static Badge demonym(String demonym) {
        return new Badge(BadgeType.DEMONYM, demonym);
    }
}
