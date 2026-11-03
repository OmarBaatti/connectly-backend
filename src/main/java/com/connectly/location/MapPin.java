package com.connectly.location;

/**
 * One thing to draw on the map: either a single person ({@code user} is set, {@code count} is 1) or a group of
 * people close together ({@code count} above 1, no user). The position is always a stored shifted point or the
 * average of several, never a real position.
 */
public record MapPin(double latitude, double longitude, long count, PinUser user) {

    /** Who a single pin is: only what a stranger on the map may see. */
    public record PinUser(Long id, String username, String profileImageUrl) {
    }
}
