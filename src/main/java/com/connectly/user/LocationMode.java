package com.connectly.user;

public enum LocationMode {
    /** Public position is the real one moved by a stored random 5-10 km offset. */
    SHIFTED,
    /** Only the region (and country) is visible. */
    REGION_ONLY,
    /** Nothing is visible; the user appears as a foreigner everywhere. */
    ANONYMOUS
}
