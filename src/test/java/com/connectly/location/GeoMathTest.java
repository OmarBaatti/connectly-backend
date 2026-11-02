package com.connectly.location;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GeoMathTest {

    @Test
    void distanceBetweenRomeAndMilanIsAboutFourHundredEightyKilometres() {
        double km = GeoMath.distanceKm(new GeoPoint(41.9028, 12.4964), new GeoPoint(45.4642, 9.1900));

        assertThat(km).isCloseTo(477, within(5.0));
    }

    @Test
    void distanceToTheSamePointIsZero() {
        GeoPoint p = new GeoPoint(10, 20);

        assertThat(GeoMath.distanceKm(p, p)).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            "41.9028, 12.4964",
            "0, 0",
            "-33.8688, 151.2093",
            "89.9, 10",
            "-89.9, -120",
            "10, 179.99",
            "10, -179.99"
    })
    void destinationIsExactlyTheRequestedDistanceAway(double lat, double lon) {
        GeoPoint start = new GeoPoint(lat, lon);
        Random random = new Random(7);

        for (int i = 0; i < 50; i++) {
            double distance = 1 + random.nextDouble() * 20;
            GeoPoint end = GeoMath.destination(start, distance, random.nextDouble() * 2 * Math.PI);

            assertThat(GeoMath.distanceKm(start, end)).isCloseTo(distance, within(0.01));
            assertThat(end.latitude()).isBetween(-90.0, 90.0);
            assertThat(end.longitude()).isBetween(-180.0, 180.0);
        }
    }
}
