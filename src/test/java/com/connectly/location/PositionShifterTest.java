package com.connectly.location;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.assertj.core.api.Assertions.assertThat;

class PositionShifterTest {

    @Test
    void shiftedPointIsBetweenFiveAndTenKilometresAway() {
        PositionShifter shifter = new PositionShifter(new SecureRandom());
        GeoPoint rome = new GeoPoint(41.9028, 12.4964);

        for (int i = 0; i < 500; i++) {
            double km = GeoMath.distanceKm(rome, shifter.shift(rome));

            assertThat(km).isBetween(PositionShifter.MIN_SHIFT_KM - 0.01, PositionShifter.MAX_SHIFT_KM + 0.01);
        }
    }

    @Test
    void shiftedPointsSpreadInAllDirections() {
        PositionShifter shifter = new PositionShifter(new SecureRandom());
        GeoPoint origin = new GeoPoint(0, 0);
        boolean north = false, south = false, east = false, west = false;

        for (int i = 0; i < 200; i++) {
            GeoPoint p = shifter.shift(origin);
            north |= p.latitude() > 0;
            south |= p.latitude() < 0;
            east |= p.longitude() > 0;
            west |= p.longitude() < 0;
        }

        assertThat(north && south && east && west).isTrue();
    }
}
