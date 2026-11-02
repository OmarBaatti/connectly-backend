package com.connectly.chat;

public enum BadgeType {
    /** Hides the author's location in a room with no country context. */
    ANONYMOUS,
    /** From another country than the room's. */
    FOREIGNER,
    /** From the room's country. */
    CONNATIONAL,
    /** From the room's own region. */
    LOCAL,
    /** Shown with the author's nationality, e.g. "Italian". */
    DEMONYM
}
