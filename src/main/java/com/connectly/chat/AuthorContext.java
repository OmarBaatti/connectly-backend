package com.connectly.chat;

import com.connectly.user.LocationMode;
import com.connectly.user.UserLocation;

/** The parts of an author's location the badge rules use. */
public record AuthorContext(LocationMode mode, Long countryId, Long regionId, String demonym) {

    /** For authors that have no stored location at all. */
    public static final AuthorContext UNKNOWN = new AuthorContext(LocationMode.ANONYMOUS, null, null, null);

    public static AuthorContext of(UserLocation location) {
        if (location == null || location.getCountry() == null) {
            return UNKNOWN;
        }
        return new AuthorContext(
                location.getMode(),
                location.getCountry().getId(),
                location.getRegion() == null ? null : location.getRegion().getId(),
                location.getCountry().getDemonym());
    }

    public boolean hidesLocation() {
        return mode == LocationMode.ANONYMOUS || countryId == null;
    }
}
