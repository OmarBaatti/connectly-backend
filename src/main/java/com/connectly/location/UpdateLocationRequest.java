package com.connectly.location;

import com.connectly.user.LocationMode;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Sets the privacy mode and, optionally, a new position. Coordinates must come together. They
 * are required the first time a user picks {@code SHIFTED} or {@code REGION_ONLY}.
 */
public record UpdateLocationRequest(
        @NotNull LocationMode mode,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {
}
