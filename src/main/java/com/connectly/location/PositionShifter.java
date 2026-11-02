package com.connectly.location;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

/**
 * Moves a real position by a random 5-10 km in a random direction. The result is meant to be
 * generated once and stored (see {@link LocationService}); calling this again for the same
 * user would hand out fresh samples that could be averaged back to the real position.
 */
@Component
public class PositionShifter {

    public static final double MIN_SHIFT_KM = 5.0;
    public static final double MAX_SHIFT_KM = 10.0;

    private final RandomGenerator random;

    @Autowired
    public PositionShifter() {
        this(new SecureRandom());
    }

    PositionShifter(RandomGenerator random) {
        this.random = random;
    }

    public GeoPoint shift(GeoPoint real) {
        double distance = MIN_SHIFT_KM + random.nextDouble() * (MAX_SHIFT_KM - MIN_SHIFT_KM);
        double bearing = random.nextDouble() * 2 * Math.PI;
        return GeoMath.destination(real, distance, bearing);
    }
}
